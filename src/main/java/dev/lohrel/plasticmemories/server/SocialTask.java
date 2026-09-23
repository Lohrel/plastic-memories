package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The small things an NPC does with a person rather than to the world: waving, a hug, a shove.
 *
 * <p>Each one walks close enough if it needs to be close, turns to the player, and plays out for a
 * second or two. Nothing here changes the world or the relationship: these are the moments between
 * the work, and the dialogue around them is what gives them weight.
 *
 * <p>Movement is the villager's arms and the game's own particles. A pose held for the length of a
 * gesture would mean reaching into someone else's model at render time, which is not this mod's
 * code to touch (see {@link NpcGestures}).
 */
final class SocialTask implements NpcTask {
    static final String SEAT_TAG = "plastic_memories_seat";
    private static final double MOVEMENT_SPEED = 0.6;
    /** Long enough to read as deliberate, short enough that nobody stands waiting for it. */
    private static final int APPROACH_TIMEOUT_TICKS = 20 * 20;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final SkillId skill;
    private final Gesture gesture;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private long performUntil;
    /** The invisible thing the NPC sits on; the game poses any passenger sitting. */
    private ArmorStand seat;
    private boolean performing;
    private boolean finished;

    /**
     * @param closeEnoughSquared how near the NPC gets first; a hug from four blocks away is a wave
     * @param ticks              how long the gesture plays out for
     */
    private record Gesture(double closeEnoughSquared, int ticks, ParticleOptions particle, int particleCount,
                           boolean nudges, boolean settles) {
    }

    private static Gesture gestureFor(SkillId skill) {
        return switch (skill) {
            case HUG -> new Gesture(2.2 * 2.2, 40, ParticleTypes.HEART, 7, false, false);
            case KISS -> new Gesture(1.8 * 1.8, 40, ParticleTypes.HEART, 12, false, false);
            case PUNCH_PLAYER -> new Gesture(2.5 * 2.5, 20, ParticleTypes.CRIT, 8, true, false);
            case WAVE -> new Gesture(6.0 * 6.0, 30, ParticleTypes.HAPPY_VILLAGER, 5, false, false);
            case DANCE -> new Gesture(5.0 * 5.0, 70, ParticleTypes.NOTE, 4, false, false);
            case SIT -> new Gesture(6.0 * 6.0, 20 * 30, null, 0, false, true);
            case SHOW_MOOD -> new Gesture(8.0 * 8.0, 20, null, 0, false, false);
            default -> null;
        };
    }

    private SocialTask(ServerPlayer player, NpcHandle npc, SkillId skill, Gesture gesture, long requestId) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.skill = skill;
        this.gesture = gesture;
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + APPROACH_TIMEOUT_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, SkillId skill, long requestId) {
        Gesture gesture = gestureFor(skill);
        if (gesture == null) {
            return TaskStartResult.failed(SkillResultCode.UNSUPPORTED_SKILL);
        }
        return TaskStartResult.started(new SocialTask(player, npc, skill, gesture, requestId));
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
        long gameTime = originLevel.getGameTime();
        if (!performing && gameTime > deadline) {
            finish(SkillResultCode.NO_PATH);
            return true;
        }
        if (!performing) {
            if (npc.entity().distanceToSqr(player) > gesture.closeEnoughSquared()) {
                navigator.walkTo(player, gameTime);
                if (navigator.cannotReach() || navigator.stuck(gameTime)) {
                    finish(SkillResultCode.NO_PATH);
                }
                return finished;
            }
            begin(gameTime);
        }
        perform(gameTime);
        if (gameTime >= performUntil) {
            finish(SkillResultCode.SUCCESS);
        }
        return finished;
    }

    private void begin(long gameTime) {
        performing = true;
        performUntil = gameTime + gesture.ticks();
        navigator.stop();
        if (gesture.settles()) {
            sitDown();
        }
        if (gesture.nudges()) {
            shove();
        }
    }

    private void perform(long gameTime) {
        navigator.waitAt(player.blockPosition(), gameTime);
        if (!gesture.settles()) {
            NpcGestures.working(npc.entity(), gameTime);
        }
        if (gesture.particle() != null && gameTime % 5 == 0) {
            originLevel.sendParticles(gesture.particle(),
                    npc.entity().getX(), npc.entity().getEyeY(), npc.entity().getZ(),
                    gesture.particleCount(), 0.4, 0.3, 0.4, 0.02);
        }
    }

    /** A shove, not a hit: no damage, and the player is only moved enough to feel it. */
    private void shove() {
        double dx = player.getX() - npc.entity().getX();
        double dz = player.getZ() - npc.entity().getZ();
        double length = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
        player.push(dx / length * 0.35, 0.15, dz / length * 0.35);
        // Without this the server keeps the push to itself and the player never moves.
        player.hurtMarked = true;
        originLevel.playSound(null, npc.entity().blockPosition(), SoundEvents.PLAYER_ATTACK_WEAK,
                SoundSource.NEUTRAL, 0.8f, 1.0f);
    }

    private boolean isStillValid() {
        return player.isAlive()
                && !player.hasDisconnected()
                && !player.isSpectator()
                && npc.canAssignSkill(player)
                && npc.entity().isAlive()
                && !npc.entity().isRemoved()
                && TaskLevelPolicy.remainsInOrigin(originLevel, player.serverLevel(), npc.entity().level())
                && TaskDistancePolicy.withinTaskRange(npc.entity().distanceToSqr(player));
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
            stand();
            navigator.stop();
            finished = true;
        }
    }

    /**
     * Sitting is riding: the game already poses a passenger sitting, so the NPC sits on something
     * invisible rather than this mod inventing a pose for someone else's model.
     */
    private void sitDown() {
        ArmorStand stool = new ArmorStand(originLevel,
                npc.entity().getX(), npc.entity().getY() - 0.4, npc.entity().getZ());
        stool.setInvisible(true);
        stool.setNoGravity(true);
        stool.setInvulnerable(true);
        stool.setSilent(true);
        stool.setNoBasePlate(true);
        // Tagged so a seat that outlives a crash can be found and swept up, by us or by a command.
        stool.addTag(SEAT_TAG);
        originLevel.addFreshEntity(stool);
        if (npc.entity().startRiding(stool, true)) {
            seat = stool;
        } else {
            stool.discard();
        }
    }

    /**
     * Whatever else happens, the seat goes away with the NPC on it. An invisible entity left behind
     * in someone's world is the kind of litter nobody can find to remove.
     */
    private void stand() {
        if (seat == null) {
            return;
        }
        npc.entity().stopRiding();
        seat.discard();
        seat = null;
    }

    private void finish(SkillResultCode result) {
        stand();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, skill, result));
    }
}
