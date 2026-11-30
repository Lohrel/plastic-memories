package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import java.util.List;
import java.util.Optional;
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
 * <p>She changes first and after (ADR 034 §1): at home, in her bedroom, beside a chest there, else a bed,
 * else in the middle of the room, walking to the water and back in her bathwear; with no bedroom, or
 * away from home, at the water's edge.
 *
 * <p>Sitting is what makes it a bath rather than a swim: seated, the villager is carried rather
 * than standing, so its own urge to keep its head above water has nothing to act on and it does
 * not bob up and down the whole time (see {@link NpcSeat}).
 */
final class BathTask implements NpcTask {
    private static final int BATH_TICKS = 20 * 60;
    /** Half a bath (ADR 034 §3). */
    private static final int SHOWER_TICKS = 20 * 30;
    /** On the spot, or near enough to it to stand under the water. */
    private static final double UNDER_THE_SHOWER_SQUARED = 0.7 * 0.7;
    private static final int APPROACH_TIMEOUT_TICKS = 30 * 20;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;
    /** Pathfinding stops a block short and will not walk into water it could go round. */
    private static final double STEP_IN_FROM_SQUARED = 2.5 * 2.5;
    private static final double IN_THE_WATER_SQUARED = 0.5 * 0.5;
    /** Near enough to where she changes: beside the chest or the bed. */
    private static final double CHANGE_AT_SQUARED = 2.5 * 2.5;
    /** After this long trying to step in over a rim, they climb in. */
    private static final int STEP_IN_TICKS = 60;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    /** The water she bathes in, or for a shower the block she stands in. */
    private final BlockPos water;
    /** A shower (ADR 034 §3): she stands on the spot under falling water, rather than sitting in it. */
    private final boolean shower;
    private final Vec3 centre;
    /** Until when the walk she is on may take: to the bedroom, to the water, or back. */
    private long phaseDeadline;
    /** Where she changes, at home with a bedroom: beside a chest there, else a bed, else its middle. */
    private BlockPos dressing;
    /** Where she stood before stepping into the water: dry ground to change on after, with no bedroom. */
    private BlockPos edge;
    private Phase phase;

    private enum Phase {
        TO_DRESSING,
        CHANGING_IN,
        TO_WATER,
        CHANGING_AT_WATER,
        BATHING,
        TO_UNDRESSING,
        CHANGING_OUT
    }
    private final NpcNavigator navigator;
    private final NpcSeat seat;
    private long steppingSince = -1;
    private long bathUntil = -1;
    private boolean finished;
    /** How it ended, for the game tests. */
    private SkillResultCode result;

    private BathTask(ServerPlayer player, NpcHandle npc, BlockPos water, long requestId) {
        this(player, npc, water, requestId, false);
    }

    private BathTask(ServerPlayer player, NpcHandle npc, BlockPos water, long requestId, boolean shower) {
        this.shower = shower;
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.water = water;
        this.centre = water.getBottomCenter();
        this.phaseDeadline = originLevel.getGameTime() + APPROACH_TIMEOUT_TICKS;
        this.dressing = BathDressing.spot(originLevel, npc.entity()).orElse(null);
        // Already in her bathwear (asked again): straight to the water.
        this.phase = dressing != null && !npc.inBathwear() ? Phase.TO_DRESSING : Phase.TO_WATER;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.seat = new NpcSeat(npc.entity());
    }

    /**
     * Beside the water is enough: over a fountain's rim she climbs in from two blocks away. Counted block
     * by block, a path ending on a rim slab diagonally beside the water is three (one across, one along,
     * one up), and was a false NO_PATH (game tests, 2026-11-30); whether a rim can be climbed is checked
     * when she gets there (canReachOver).
     */
    private static final ReachableTargets.Arrival STEPPING_IN = ReachableTargets.Arrival.within(3);
    private static final ReachableTargets.Arrival AT_THE_SHOWER = ReachableTargets.Arrival.within(1);

    /** A shower, for the game tests. */
    boolean shower() {
        return shower;
    }

    /**
     * At home (inside its outline as she sets off), only water in her bathroom (ADR 034 §2): none there is
     * said, and so is a bathroom not marked. Away from home, any shallow water near her.
     */
    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        ServerLevel level = player.serverLevel();
        Optional<Home> home = BathDressing.atHome(level, npc.entity());
        List<BlockPos> candidates;
        if (home.isPresent()) {
            List<HomeBox> bathroom = home.get().boxes(HomeArea.BATHROOM);
            if (bathroom.isEmpty()) {
                return TaskStartResult.failed(SkillResultCode.BATHROOM_NOT_MARKED);
            }
            candidates = NearbyBathLocator.within(level, bathroom, npc.entity());
            if (candidates.isEmpty()) {
                // No water in the bathroom: the shower, if one is marked (ADR 034 §2.2).
                return home.get().shower()
                        .map(spot -> ReachableTargets.startAtReachable(npc.entity(), List.of(spot), AT_THE_SHOWER,
                                at -> new BathTask(player, npc, at, requestId, true)))
                        .orElse(TaskStartResult.failed(SkillResultCode.NO_BATH));
            }
        } else {
            candidates = NearbyBathLocator.candidates(level, npc.entity().blockPosition());
        }
        return ReachableTargets.startAtReachable(npc.entity(), candidates, STEPPING_IN,
                water -> new BathTask(player, npc, water, requestId));
    }

    /** The water she bathes in, for the game tests. */
    BlockPos water() {
        return water;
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
        boolean atTheWater = phase == Phase.TO_WATER || phase == Phase.CHANGING_AT_WATER || phase == Phase.BATHING;
        if (atTheWater && !shower && !NearbyBathLocator.isBath(originLevel, water)) {
            // Drained, filled in, or frozen over while they were on their way or sitting in it.
            finish(SkillResultCode.NO_TARGET);
            return true;
        }
        long gameTime = originLevel.getGameTime();
        switch (phase) {
            case TO_DRESSING -> {
                if (walk(dressing, gameTime)) {
                    npc.beginChange(true);
                    phase = Phase.CHANGING_IN;
                }
            }
            case CHANGING_IN -> {
                if (!npc.changing()) {
                    toTheWater(gameTime);
                }
            }
            case TO_WATER -> approach(gameTime);
            case CHANGING_AT_WATER -> {
                if (!npc.changing()) {
                    steppingSince = -1;
                    phase = Phase.TO_WATER;
                }
            }
            case BATHING -> {
                bathe(gameTime);
                if (gameTime >= bathUntil) {
                    getOut(gameTime);
                }
            }
            case TO_UNDRESSING -> {
                BlockPos target = dressing != null ? dressing : edge;
                if (target == null || walk(target, gameTime)) {
                    npc.beginChange(false);
                    phase = Phase.CHANGING_OUT;
                }
            }
            case CHANGING_OUT -> {
                if (!npc.changing()) {
                    finish(SkillResultCode.SUCCESS);
                }
            }
        }
        return finished;
    }

    /**
     * Walks to a place she changes at; true once there. A walk that cannot be made ends where she is:
     * she changes there rather than not at all.
     */
    private boolean walk(BlockPos target, long gameTime) {
        if (npc.entity().blockPosition().distSqr(target) <= CHANGE_AT_SQUARED) {
            navigator.stop();
            return true;
        }
        navigator.walkTo(target, gameTime);
        if (gameTime > phaseDeadline || navigator.cannotReach() || navigator.stuck(gameTime)) {
            navigator.stop();
            return true;
        }
        return false;
    }

    private void toTheWater(long gameTime) {
        phase = Phase.TO_WATER;
        phaseDeadline = gameTime + APPROACH_TIMEOUT_TICKS;
        navigator.resetProgress(gameTime);
    }

    /** Water falling on her from above her head, and the sound of it, like rain. */
    private void showering(long gameTime) {
        navigator.stop();
        double head = npc.entity().getY() + npc.entity().getBbHeight() + 0.4;
        if (gameTime % 2 == 0) {
            originLevel.sendParticles(ParticleTypes.FALLING_WATER, npc.entity().getX(), head, npc.entity().getZ(),
                    6, 0.25, 0.05, 0.25, 0.0);
        }
        if (gameTime % 10 == 0) {
            originLevel.sendParticles(ParticleTypes.SPLASH, npc.entity().getX(), npc.entity().getY() + 0.05,
                    npc.entity().getZ(), 8, 0.3, 0.02, 0.3, 0.05);
        }
        if (gameTime % 30 == 0) {
            originLevel.playSound(null, npc.entity().blockPosition(), SoundEvents.WEATHER_RAIN, SoundSource.NEUTRAL,
                    0.35f, 1.2f);
        }
    }

    /** Out of the water, and back to change: to the bedroom, or the water's edge. */
    private void getOut(long gameTime) {
        if (shower) {
            npc.endGesture();
        }
        npc.setBathing(false);
        seat.stand();
        phase = Phase.TO_UNDRESSING;
        phaseDeadline = gameTime + APPROACH_TIMEOUT_TICKS;
        navigator.resetProgress(gameTime);
    }

    private void approach(long gameTime) {
        if (gameTime > phaseDeadline) {
            finish(SkillResultCode.NO_PATH);
            return;
        }
        double distance = npc.entity().position().distanceToSqr(centre);
        if (distance <= STEP_IN_FROM_SQUARED && !npc.inBathwear()) {
            // No bedroom on the way, or away from home: she changes at the water's edge, and back there after.
            edge = npc.entity().blockPosition();
            navigator.stop();
            npc.beginChange(true);
            phase = Phase.CHANGING_AT_WATER;
            return;
        }
        if (distance <= STEP_IN_FROM_SQUARED && edge == null) {
            edge = npc.entity().blockPosition();
        }
        if (shower) {
            // Onto the spot, or as near it as she gets in a few seconds: under the water either way.
            if (distance <= UNDER_THE_SHOWER_SQUARED) {
                getIn(gameTime);
            } else if (distance <= STEP_IN_FROM_SQUARED) {
                steppingSince = steppingSince < 0 ? gameTime : steppingSince;
                if (gameTime - steppingSince > STEP_IN_TICKS) {
                    getIn(gameTime);
                } else {
                    navigator.stepTowards(centre, gameTime);
                }
            } else {
                navigator.walkTo(water, gameTime);
                if (navigator.cannotReach() || navigator.stuck(gameTime)) {
                    finish(SkillResultCode.NO_PATH);
                }
            }
            return;
        }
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
        if (shower) {
            // Standing under it, eyes shut, as in the bath (ADR 034 §3).
            bathUntil = gameTime + SHOWER_TICKS;
            phase = Phase.BATHING;
            npc.setBathing(true);
            npc.gesture(dev.lohrel.plasticmemories.npc.NpcGesture.SHOWER);
            return;
        }
        // Seated on the floor of the pool: the water comes up to their chest.
        // On a seat in the water if there is one, else the floor of the pool.
        if (!seat.sit(originLevel, centre.x, water.getY() + NearbyBathLocator.seatHeight(originLevel, water), centre.z)) {
            finish(SkillResultCode.NO_PATH);
            return;
        }
        bathUntil = gameTime + BATH_TICKS;
        phase = Phase.BATHING;
        npc.setBathing(true);
        originLevel.playSound(null, water, SoundEvents.PLAYER_SPLASH, SoundSource.NEUTRAL, 0.5f, 1.0f);
    }

    private void bathe(long gameTime) {
        if (shower) {
            showering(gameTime);
            return;
        }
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
            if (shower) {
                npc.endGesture();
            }
            npc.setBathing(false);
            seat.stand();
            navigator.stop();
            finished = true;
        }
    }

    SkillResultCode result() {
        return result;
    }

    private void finish(SkillResultCode result) {
        this.result = result;
        if (shower && phase == Phase.BATHING) {
            npc.endGesture();
        }
        npc.setBathing(false);
        seat.stand();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.BATH, result));
    }
}
