package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcGesture;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The small things an NPC does with a person rather than to the world: waving, a hug, a shove.
 *
 * <p>Each one walks close enough if it needs to be close, turns to the player, and plays out for a
 * few seconds. A hug or a kiss closes the last step too: pathfinding stops a block short, which is
 * a fine distance to open a chest from and a strange one to hug from.
 *
 * <p>Nothing here changes the world or the relationship: these are the moments between the work,
 * and the dialogue around them is what gives them weight.
 *
 * <p>Movement is the villager's arms and the game's own particles. A pose held for the length of a
 * gesture would mean reaching into someone else's model at render time, which is not this mod's
 * code to touch (see {@link NpcGestures}).
 */
final class SocialTask implements NpcTask {
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;
    /** Long enough to read as deliberate, short enough that nobody stands waiting for it. */
    private static final int APPROACH_TIMEOUT_TICKS = 20 * 20;
    /** Two seconds of stepping in; if the player keeps backing off, the gesture happens where they are. */
    private static final int STEP_IN_TICKS = 40;
    /** Walk the rest of the way on foot from here, then step in. */
    private static final double STEP_IN_FROM_SQUARED = 3.0 * 3.0;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final SkillId skill;
    private final Gesture gesture;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private final NpcSeat seat;
    /** For a seated gesture: finding somewhere to sit near the player, and sitting there (ADR 035). */
    private final Sitting sitting;
    private long steppingSince = -1;
    private long performUntil;
    private boolean performing;
    private boolean finished;

    /**
     * @param reachSquared how near the NPC gets before it starts; a hug from four blocks away is a wave
     * @param ticks        how long the gesture plays out for
     * @param arms         whether the arms move while it does; standing and looking at someone is still
     * @param skyward      whether the NPC looks up at the sky rather than at the player
     */
    private record Gesture(double reachSquared, int ticks, ParticleOptions particle, int particleCount,
                           boolean nudges, boolean settles, boolean arms, boolean skyward) {
        /**
         * Whether pathfinding's "a block away" is too far and the NPC steps the rest of the way in.
         * Never for a seated gesture: someone sitting does not shuffle after the player.
         */
        boolean close() {
            return reachSquared < STEP_IN_FROM_SQUARED && !settles;
        }
    }

    private static Gesture gestureFor(SkillId skill) {
        return switch (skill) {
            // As close as two people get without one standing inside the other.
            case HUG -> new Gesture(1.1 * 1.1, 100, ParticleTypes.HEART, 5, false, false, true, false);
            case KISS -> new Gesture(1.0 * 1.0, 100, ParticleTypes.HEART, 8, false, false, false, false);
            case PUNCH_PLAYER -> new Gesture(1.8 * 1.8, 20, ParticleTypes.CRIT, 4, true, false, true, false);
            // One block of air between them, and eyes on the player for ten seconds.
            case FACE_PLAYER -> new Gesture(2.0 * 2.0, 200, null, 0, false, false, false, false);
            case WAVE -> new Gesture(6.0 * 6.0, 30, ParticleTypes.HAPPY_VILLAGER, 5, false, false, true, false);
            case DANCE -> new Gesture(5.0 * 5.0, 70, ParticleTypes.NOTE, 4, false, false, true, false);
            // A minute seated (ADR 035 §3), on a seat near the player if there is one.
            case SIT -> new Gesture(6.0 * 6.0, 20 * 60, null, 0, false, true, false, false);
            case SHOW_MOOD -> new Gesture(8.0 * 8.0, 20, null, 0, false, false, false, false);
            // Sat beside the player, a minute of looking up together.
            case WATCH_SKY -> new Gesture(2.5 * 2.5, 20 * 60, null, 0, false, true, false, true);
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
        // A seated gesture may walk to a seat first, and fall back to the ground near the player (Sitting).
        this.deadline = originLevel.getGameTime() + APPROACH_TIMEOUT_TICKS + (gesture.settles() ? 20 * 20 : 0);
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.seat = new NpcSeat(npc.entity());
        this.sitting = gesture.settles() ? new Sitting(npc.entity(), navigator, seat, originLevel,
                skill == SkillId.WATCH_SKY, gesture.reachSquared()) : null;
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
            boolean ready = sitting != null ? sitting.sitDown(player, gameTime) : approach(gameTime);
            if (!ready) {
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

    /** Walks, then steps, until close enough. Returns true once the gesture can start. */
    private boolean approach(long gameTime) {
        double distanceSquared = npc.entity().distanceToSqr(player);
        if (distanceSquared <= gesture.reachSquared()) {
            return true;
        }
        if (gesture.close() && distanceSquared <= STEP_IN_FROM_SQUARED) {
            if (steppingSince < 0) {
                steppingSince = gameTime;
            }
            if (gameTime - steppingSince > STEP_IN_TICKS) {
                return true;
            }
            navigator.stepTowards(player.position(), gameTime);
            return false;
        }
        steppingSince = -1;
        navigator.walkTo(player, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            finish(SkillResultCode.NO_PATH);
        }
        return false;
    }

    private void begin(long gameTime) {
        performing = true;
        performUntil = gameTime + gesture.ticks();
        navigator.stop();
        animationFor(skill).ifPresent(npc::gesture);
        // Seated gestures are already sat down, on a seat or the ground (Sitting).
        if (gesture.nudges()) {
            shove();
        }
    }

    private void perform(long gameTime) {
        // Held close: if the player shuffles half a step back, the NPC follows it rather than
        // hugging the air where they were.
        if (gesture.close() && !gesture.nudges()
                && npc.entity().distanceToSqr(player) > gesture.reachSquared() + 0.5) {
            navigator.stepTowards(player.position(), gameTime);
        } else if (gesture.skyward()) {
            lookAtTheSky(gameTime);
        } else if (sitting != null) {
            sitting.hold(player);
        } else {
            navigator.waitAt(player, gameTime);
        }
        if (gesture.arms()) {
            NpcGestures.working(npc.entity(), gameTime);
        }
        if (gesture.particle() != null && gameTime % 5 == 0) {
            originLevel.sendParticles(gesture.particle(),
                    npc.entity().getX(), npc.entity().getEyeY(), npc.entity().getZ(),
                    gesture.particleCount(), 0.4, 0.3, 0.4, 0.02);
        }
    }

    /** The sun while it is up, the moon while it is not; the dialogue is told which (see the client). */
    private void lookAtTheSky(long gameTime) {
        Vec3 up = SkyDirection.toward(originLevel.getTimeOfDay(1.0f)).scale(32.0);
        Vec3 there = npc.entity().getEyePosition().add(up);
        navigator.waitAt(BlockPos.containing(there), gameTime);
        npc.entity().getLookControl().setLookAt(there.x, there.y, there.z);
    }

    /** A playful shove, not a hit: no damage, and the player is only moved enough to feel it. */
    private void shove() {
        double dx = player.getX() - npc.entity().getX();
        double dz = player.getZ() - npc.entity().getZ();
        double length = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
        player.push(dx / length * 0.25, 0.1, dz / length * 0.25);
        // Without this the server keeps the push to itself and the player never moves.
        player.hurtMarked = true;
        originLevel.playSound(null, npc.entity().blockPosition(), SoundEvents.PLAYER_ATTACK_WEAK,
                SoundSource.NEUTRAL, 0.6f, 1.2f);
    }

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

    /** Where she sat, for the game tests. */
    Sitting sitting() {
        return sitting;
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

    /** Only a held gesture is stopped; a wave is left to finish on its own. */
    private void endHeldGesture() {
        if (animationFor(skill).map(NpcGesture::held).orElse(false)) {
            npc.endGesture();
        }
    }

    /** For NPCs that have animations (ours); MCA's villagers ignore it and keep their arm swings. */
    private static Optional<NpcGesture> animationFor(SkillId skill) {
        return switch (skill) {
            case HUG -> Optional.of(NpcGesture.HUG);
            case KISS -> Optional.of(NpcGesture.KISS);
            case WAVE -> Optional.of(NpcGesture.WAVE);
            default -> Optional.empty();
        };
    }

    @Override
    public void abortQuietly() {
        if (!finished) {
            endHeldGesture();
            seat.stand();
            navigator.stop();
            finished = true;
        }
    }

    private void finish(SkillResultCode result) {
        endHeldGesture();
        seat.stand();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, skill, result));
    }
}
