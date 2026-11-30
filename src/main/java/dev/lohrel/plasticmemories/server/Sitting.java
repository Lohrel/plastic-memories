package dev.lohrel.plasticmemories.server;

import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Sitting down near the player (ADR 035): on a seat if there is one within eight blocks of them, walked to
 * and sat on facing its way; with none, she looks around for two seconds and sits on the ground. Seated,
 * her body keeps the seat's facing and her head follows the player up to 90 degrees either side; with
 * them further round she looks straight ahead.
 */
final class Sitting {
    /** Two seconds looking around for somewhere to sit, then the ground. */
    static final int LOOK_AROUND_TICKS = 40;
    /**
     * Close enough to sit, across: beside the seat. Stairs and beds are solid, so the path ends next to them,
     * and she sits down onto it from there, as anyone does.
     */
    private static final double BESIDE_THE_SEAT_SQUARED = 1.6 * 1.6;
    /** The walk to a seat may take this long before she gives it up for the ground. */
    private static final int TO_SEAT_TICKS = 20 * 20;
    private static final float HEAD_TURNS = 90.0f;

    private enum State {
        CHOOSING,
        TO_SEAT,
        TO_PLAYER,
        LOOKING_AROUND,
        SEATED
    }

    private final Mob npc;
    private final NpcNavigator navigator;
    private final NpcSeat seat;
    private final ServerLevel level;
    private final boolean underTheSky;
    /** How near the player she comes when there is no seat. */
    private final double nearSquared;
    private State state = State.CHOOSING;
    private Optional<SeatFinder.Seat> chosen = Optional.empty();
    private long since;
    private float facing;

    /**
     * @param underTheSky watching the sky: only a seat that sees it (ADR 035 §2.3)
     * @param nearSquared with no seat, how near the player she comes before looking around
     */
    Sitting(Mob npc, NpcNavigator navigator, NpcSeat seat, ServerLevel level, boolean underTheSky, double nearSquared) {
        this.npc = npc;
        this.navigator = navigator;
        this.seat = seat;
        this.level = level;
        this.underTheSky = underTheSky;
        this.nearSquared = nearSquared;
    }

    /** One tick of finding a place and getting there; true once she is seated. */
    boolean sitDown(ServerPlayer player, long gameTime) {
        switch (state) {
            case CHOOSING -> {
                List<SeatFinder.Seat> seats = SeatFinder.near(level, player, npc, underTheSky);
                chosen = ReachableTargets.first(seats, ReachableTargets.MAX_CHECKS,
                        candidate -> ReachableTargets.reachable(npc, candidate.block(), ReachableTargets.Arrival.within(1)));
                state = chosen.isPresent() ? State.TO_SEAT : State.TO_PLAYER;
                since = gameTime;
            }
            case TO_SEAT -> {
                SeatFinder.Seat target = chosen.orElseThrow();
                double dx = npc.getX() - target.sitAt().x;
                double dz = npc.getZ() - target.sitAt().z;
                if (dx * dx + dz * dz <= BESIDE_THE_SEAT_SQUARED && Math.abs(npc.getY() - target.sitAt().y) <= 1.5) {
                    navigator.stop();
                    // Facing the player from the seat itself, not from where she stood beside it.
                    return sit(target.sitAt(), target.facing().orElseGet(() -> yaw(target.sitAt(), player)));
                }
                navigator.walkTo(target.block(), gameTime);
                if (gameTime - since > TO_SEAT_TICKS || navigator.cannotReach() || navigator.stuck(gameTime)) {
                    // Somewhere she cannot get to after all: the ground near the player.
                    chosen = Optional.empty();
                    state = State.TO_PLAYER;
                    navigator.resetProgress(gameTime);
                }
            }
            case TO_PLAYER -> {
                if (npc.distanceToSqr(player) <= nearSquared) {
                    navigator.stop();
                    state = State.LOOKING_AROUND;
                    since = gameTime;
                    return false;
                }
                navigator.walkTo(player, gameTime);
            }
            case LOOKING_AROUND -> {
                navigator.stop();
                // Head left and right, a full sweep in the two seconds.
                float yaw = npc.getYRot() + 60.0f * Mth.sin((gameTime - since) * Mth.TWO_PI / LOOK_AROUND_TICKS);
                Vec3 eyes = npc.getEyePosition();
                npc.getLookControl().setLookAt(eyes.add(Vec3.directionFromRotation(0, yaw).scale(4)));
                if (gameTime - since >= LOOK_AROUND_TICKS) {
                    return sit(npc.position(), yaw(npc.position(), player));
                }
            }
            case SEATED -> {
                return true;
            }
        }
        return false;
    }

    private boolean sit(Vec3 at, float yaw) {
        if (!seat.sit(level, at.x, at.y, at.z)) {
            return false;
        }
        facing = yaw;
        state = State.SEATED;
        // Every player's game keeps her body this way; only her head turns (ADR 035 §1.6).
        if (npc instanceof dev.lohrel.plasticmemories.entity.PlasticNpc ours) {
            ours.seatFacing(yaw);
        }
        return true;
    }

    /**
     * Seated: her body keeps the seat's facing; her head follows the player up to 90 degrees either side,
     * and further round, she looks straight ahead (ADR 035 §1.6).
     */
    void hold(ServerPlayer player) {
        npc.setYRot(facing);
        npc.setYBodyRot(facing);
        npc.yBodyRotO = facing;
        float off = Mth.wrapDegrees(yaw(npc.position(), player) - facing);
        if (Math.abs(off) <= HEAD_TURNS) {
            npc.getLookControl().setLookAt(player, HEAD_TURNS, 30);
        } else {
            npc.getLookControl().setLookAt(npc.getEyePosition().add(Vec3.directionFromRotation(0, facing).scale(4)));
        }
    }

    boolean seated() {
        return state == State.SEATED;
    }

    /** On a seat, as against the ground: for the game tests. */
    Optional<SeatFinder.Seat> chosen() {
        return chosen;
    }

    /** Which way her body faces, seated. */
    float facing() {
        return facing;
    }

    /** The yaw from a place toward the player. */
    private static float yaw(Vec3 from, ServerPlayer player) {
        double dx = player.getX() - from.x;
        double dz = player.getZ() - from.z;
        return (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
    }
}
