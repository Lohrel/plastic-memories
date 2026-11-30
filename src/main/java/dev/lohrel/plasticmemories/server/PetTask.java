package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The NPC goes to an animal and pets it for a few seconds: the one the player is looking at, or
 * else the player's own pet, or else whichever animal is nearest. The animal holds still and looks
 * back; nothing about it changes.
 */
final class PetTask implements NpcTask {
    private static final double SEARCH_RADIUS = 16.0;
    private static final double REACH_SQUARED = 1.8 * 1.8;
    private static final int PETTING_TICKS = 20 * 6;
    private static final int APPROACH_TIMEOUT_TICKS = 20 * 20;
    /** A stroke every three-quarters of a second: slower than working, it is not a chore. */
    private static final int STROKE_INTERVAL_TICKS = 15;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final Animal animal;
    private final long requestId;
    private final long approachDeadline;
    private final NpcNavigator navigator;
    private long pettingUntil = -1;
    private boolean finished;

    private PetTask(ServerPlayer player, NpcHandle npc, Animal animal, long requestId) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.animal = animal;
        this.requestId = requestId;
        this.approachDeadline = originLevel.getGameTime() + APPROACH_TIMEOUT_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        Animal animal = choose(player, npc);
        if (animal == null) {
            return TaskStartResult.failed(SkillResultCode.NO_TARGET);
        }
        return TaskStartResult.started(new PetTask(player, npc, animal, requestId));
    }

    private static Animal choose(ServerPlayer player, NpcHandle npc) {
        if (PlayerSight.of(player, npc.entity()).entity() instanceof Animal pointed
                && pointed.distanceToSqr(npc.entity()) <= SEARCH_RADIUS * SEARCH_RADIUS) {
            return pointed;
        }
        AABB around = npc.entity().getBoundingBox().inflate(SEARCH_RADIUS);
        Comparator<Animal> nearest = Comparator.comparingDouble(candidate -> candidate.distanceToSqr(npc.entity()));
        return player.serverLevel().getEntitiesOfClass(Animal.class, around, Animal::isAlive).stream()
                // The player's own pet first: "say hi to my dog" means that dog, not the nearest cow.
                .min(Comparator.<Animal, Boolean>comparing(candidate ->
                                !(candidate instanceof TamableAnimal pet && pet.isOwnedBy(player)))
                        .thenComparing(nearest))
                .orElse(null);
    }

    @Override
    public boolean tick() {
        if (finished) {
            return true;
        }
        if (!player.isAlive() || player.hasDisconnected() || player.isSpectator()
                || npc.entity().isRemoved() || !npc.entity().isAlive() || !npc.availableForSkill()
                || !npc.canAssignSkill(player)
                || !TaskLevelPolicy.remainsInOrigin(originLevel, player.serverLevel(), npc.entity().level())
                || !TaskDistancePolicy.withinTaskRange(npc.entity().distanceToSqr(player))) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        if (!animal.isAlive() || animal.level() != originLevel) {
            finish(SkillResultCode.NO_TARGET);
            return true;
        }
        long gameTime = originLevel.getGameTime();
        if (pettingUntil < 0) {
            approach(gameTime);
            return finished;
        }
        pet(gameTime);
        if (gameTime >= pettingUntil) {
            finish(SkillResultCode.SUCCESS);
        }
        return finished;
    }

    private void approach(long gameTime) {
        if (gameTime > approachDeadline) {
            finish(SkillResultCode.NO_PATH);
            return;
        }
        if (npc.entity().distanceToSqr(animal) <= REACH_SQUARED) {
            navigator.stop();
            pettingUntil = gameTime + PETTING_TICKS;
            animal.playAmbientSound();
            return;
        }
        navigator.walkTo(animal, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            finish(SkillResultCode.NO_PATH);
        }
    }

    private void pet(long gameTime) {
        navigator.waitAt(animal, gameTime);
        // Held still for it, and looking back: an animal that wanders off mid-stroke reads as a bug.
        animal.getNavigation().stop();
        animal.getLookControl().setLookAt(npc.entity(), 30, 30);
        if (gameTime % STROKE_INTERVAL_TICKS == 0) {
            npc.entity().swing(InteractionHand.MAIN_HAND);
            // Smiling for as long as the petting goes on: each stroke renews it.
            npc.express(NpcExpression.HAPPY, STROKE_INTERVAL_TICKS * 2);
        }
        if (gameTime % 20 == 0) {
            originLevel.sendParticles(ParticleTypes.HEART, animal.getX(), animal.getEyeY() + 0.3, animal.getZ(),
                    1, 0.2, 0.1, 0.2, 0.0);
        }
        if (gameTime == pettingUntil - PETTING_TICKS / 2) {
            animal.playAmbientSound();
        }
    }

    @Override
    public boolean yields() {
        return true;
    }

    @Override
    public boolean belongsTo(UUID playerId) {
        return player.getUUID().equals(playerId);
    }

    @Override
    public void cancel() {
        if (!finished) {
            finish(SkillResultCode.INTERRUPTED);
        }
    }

    @Override
    public void abortQuietly() {
        if (!finished) {
            navigator.stop();
            finished = true;
        }
    }

    private void finish(SkillResultCode result) {
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.PET_ANIMAL, result));
    }
}
