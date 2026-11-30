package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The NPC finds shallow water nearby, steps in, and sits in it for a minute, washing.
 *
 * <p>Sitting is what makes it a bath rather than a swim: seated, the villager is carried rather
 * than standing, so its own urge to keep its head above water has nothing to act on and it does
 * not bob up and down the whole time (see {@link NpcSeat}).
 */
final class BathTask implements NpcTask {
    private static final int BATH_TICKS = 20 * 60;
    private static final int APPROACH_TIMEOUT_TICKS = 30 * 20;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;
    /** Pathfinding stops a block short and will not walk into water it could go round. */
    private static final double STEP_IN_FROM_SQUARED = 2.5 * 2.5;
    private static final double IN_THE_WATER_SQUARED = 0.5 * 0.5;
    /** After this long trying to step in over a rim, they climb in. */
    private static final int STEP_IN_TICKS = 60;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final BlockPos water;
    private final Vec3 centre;
    private final long approachDeadline;
    private final NpcNavigator navigator;
    private final NpcSeat seat;
    private long steppingSince = -1;
    private long bathUntil = -1;
    private boolean finished;

    private BathTask(ServerPlayer player, NpcHandle npc, BlockPos water, long requestId) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.water = water;
        this.centre = water.getBottomCenter();
        this.approachDeadline = originLevel.getGameTime() + APPROACH_TIMEOUT_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.seat = new NpcSeat(npc.entity());
    }

    /** Beside the water is enough: over a fountain's rim she climbs in from two blocks away. */
    private static final ReachableTargets.Arrival STEPPING_IN = ReachableTargets.Arrival.within(2);

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        return ReachableTargets.startAtReachable(npc.entity(),
                NearbyBathLocator.candidates(player.serverLevel(), npc.entity().blockPosition()),
                STEPPING_IN, water -> new BathTask(player, npc, water, requestId));
    }

    @Override
    public boolean tick() {
        if (finished) {
            return true;
        }
        if (!isStillValid()) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        if (navigator.threatened()) {
            // Out of the water and away: nobody stays sitting in a pond with a zombie coming.
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        if (!NearbyBathLocator.isBath(originLevel, water)) {
            // Drained, filled in, or frozen over while they were on their way or sitting in it.
            finish(SkillResultCode.NO_TARGET);
            return true;
        }
        long gameTime = originLevel.getGameTime();
        if (bathUntil < 0) {
            approach(gameTime);
            return finished;
        }
        bathe(gameTime);
        if (gameTime >= bathUntil) {
            finish(SkillResultCode.SUCCESS);
        }
        return finished;
    }

    private void approach(long gameTime) {
        if (gameTime > approachDeadline) {
            finish(SkillResultCode.NO_PATH);
            return;
        }
        double distance = npc.entity().position().distanceToSqr(centre);
        if (distance <= IN_THE_WATER_SQUARED) {
            getIn(gameTime);
            return;
        }
        if (distance <= STEP_IN_FROM_SQUARED) {
            if (steppingSince < 0) {
                steppingSince = gameTime;
            }
            if (gameTime - steppingSince > STEP_IN_TICKS) {
                // A fountain rim they cannot step over: close enough to climb in, as long as it is
                // a rim and not a wall or a fence between them and the water.
                if (canReachOver()) {
                    getIn(gameTime);
                } else {
                    finish(SkillResultCode.NO_PATH);
                }
                return;
            }
            navigator.stepTowards(centre, gameTime);
            return;
        }
        steppingSince = -1;
        navigator.walkTo(water, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            finish(SkillResultCode.NO_PATH);
        }
    }

    /** Nothing solid between the NPC's eyes and the water: climbing in is a step, not a wall. */
    private boolean canReachOver() {
        Vec3 surface = new Vec3(centre.x, water.getY() + 0.9, centre.z);
        BlockHitResult hit = originLevel.clip(new ClipContext(npc.entity().getEyePosition(), surface,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc.entity()));
        return hit.getType() == HitResult.Type.MISS;
    }

    /**
     * The player need not stay to watch, but has to stay near enough that the NPC's chunk stays
     * loaded: an NPC saved to disk mid-bath would come back sitting in it.
     */
    private boolean isStillValid() {
        return player.isAlive()
                && !player.hasDisconnected()
                && !player.isSpectator()
                && npc.canAssignSkill(player)
                && npc.availableForSkill()
                && npc.entity().isAlive()
                && !npc.entity().isRemoved()
                && TaskLevelPolicy.remainsInOrigin(originLevel, player.serverLevel(), npc.entity().level())
                && TaskDistancePolicy.withinTaskRange(npc.entity().distanceToSqr(player));
    }

    private void getIn(long gameTime) {
        navigator.stop();
        // Seated on the floor of the pool: the water comes up to their chest.
        if (!seat.sit(originLevel, centre.x, water.getY(), centre.z)) {
            finish(SkillResultCode.NO_PATH);
            return;
        }
        bathUntil = gameTime + BATH_TICKS;
        npc.setBathing(true);
        originLevel.playSound(null, water, SoundEvents.PLAYER_SPLASH, SoundSource.NEUTRAL, 0.5f, 1.0f);
    }

    private void bathe(long gameTime) {
        if (player.level() == originLevel && npc.entity().distanceToSqr(player) < 16.0 * 16.0) {
            navigator.waitAt(player, gameTime);
        }
        NpcGestures.washing(npc.entity(), gameTime);
        if (gameTime % 10 == 0) {
            double surface = water.getY() + 0.85;
            originLevel.sendParticles(ParticleTypes.BUBBLE, centre.x, water.getY() + 0.5, centre.z,
                    4, 0.35, 0.2, 0.35, 0.02);
            originLevel.sendParticles(ParticleTypes.BUBBLE_POP, centre.x, surface, centre.z,
                    3, 0.4, 0.0, 0.4, 0.01);
        }
        if (gameTime % 50 == 0) {
            // In step with the arms (NpcGestures.washing): a splash each time one comes up.
            originLevel.sendParticles(ParticleTypes.SPLASH, centre.x, water.getY() + 0.95, centre.z,
                    6, 0.3, 0.05, 0.3, 0.1);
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
            npc.setBathing(false);
            seat.stand();
            navigator.stop();
            finished = true;
        }
    }

    private void finish(SkillResultCode result) {
        npc.setBathing(false);
        seat.stand();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.BATH, result));
    }
}
