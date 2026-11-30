package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The NPC goes to a spot and stays there until the player says otherwise.
 *
 * <p>Staying is the task, so it holds the NPC's slot the whole time; without it the villager's own
 * day would have them wander off within seconds. Anything else the same player asks for ends it,
 * the way asking someone to come along ends their waiting.
 */
final class WaitTask implements NpcTask {
    /** Twenty minutes: long enough for any errand, short enough that a forgotten NPC gets their day back. */
    private static final int MAX_DURATION_TICKS = 20 * 60 * 20;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;
    /** Close enough to the spot to call it arrived. */
    private static final double ARRIVED_SQUARED = 0.6 * 0.6;
    /** Pathfinding gets within a block; the last stretch is a straight step. */
    private static final double STEP_IN_FROM_SQUARED = 1.5 * 1.5;
    private static final int STEP_IN_TICKS = 40;
    /** Nudged this far off the spot, by a player or a mob, and they walk back to it. */
    private static final double DRIFTED_SQUARED = 2.5 * 2.5;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private Vec3 spot;
    private boolean arrived;
    private long steppingSince = -1;
    private boolean finished;

    private WaitTask(ServerPlayer player, NpcHandle npc, BlockPos spot, long requestId) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.spot = spot.getBottomCenter();
    }

    static WaitTask start(ServerPlayer player, NpcHandle npc, long requestId) {
        BlockPos spot = WaitSpot.lookedAt(player, npc.entity()).orElse(npc.entity().blockPosition());
        return new WaitTask(player, npc, spot, requestId);
    }

    @Override
    public boolean tick() {
        if (finished) {
            return true;
        }
        if (!player.isAlive() || player.hasDisconnected() || player.isSpectator()
                || npc.entity().isRemoved() || !npc.entity().isAlive()
                || npc.entity().level() != originLevel) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        if (!npc.canAssignSkill(player)) {
            finish(SkillResultCode.PERMISSION_DENIED);
            return true;
        }
        if (!npc.availableForSkill()) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        long gameTime = originLevel.getGameTime();
        if (gameTime > deadline) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        if (navigator.threatened()) {
            // Running from something. Walking them back to the spot would walk them back to it.
            return false;
        }
        double fromSpot = npc.entity().position().distanceToSqr(spot);
        if (arrived && fromSpot > DRIFTED_SQUARED) {
            arrived = false;
            navigator.resetProgress(gameTime);
        }
        if (arrived) {
            // Waiting for someone means watching for them, when they are around to watch.
            if (player.level() == originLevel && npc.entity().distanceToSqr(player) < 32.0 * 32.0) {
                navigator.waitAt(player, gameTime);
            } else {
                navigator.waitAt(BlockPos.containing(spot), gameTime);
            }
            return false;
        }
        goToSpot(fromSpot, gameTime);
        return false;
    }

    private void goToSpot(double fromSpot, long gameTime) {
        if (fromSpot <= ARRIVED_SQUARED) {
            arrive();
            return;
        }
        if (fromSpot <= STEP_IN_FROM_SQUARED) {
            if (steppingSince < 0) {
                steppingSince = gameTime;
            }
            if (gameTime - steppingSince > STEP_IN_TICKS || !safeStep()) {
                // Something is in the way of the last step, or under it. Near enough is where
                // they wait.
                arrive();
                return;
            }
            navigator.stepTowards(spot, gameTime);
            return;
        }
        steppingSince = -1;
        navigator.walkTo(BlockPos.containing(spot), gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            // Cannot get there: they wait as close as they got rather than not at all. The player
            // asked for waiting, and the spot was only where.
            arrive();
        }
    }

    /**
     * The last step has no path to keep it off a drop, so it is only taken when the ground halfway
     * there is ground the NPC would walk on anyway. The spot itself was checked when it was chosen.
     */
    private boolean safeStep() {
        Vec3 halfway = npc.entity().position().add(spot).scale(0.5);
        return WaitSpot.safeToStand(npc.entity(), BlockPos.containing(halfway));
    }

    private void arrive() {
        arrived = true;
        spot = npc.entity().position();
        navigator.stop();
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
            finish(SkillResultCode.SUCCESS);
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
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.WAIT, result));
    }
}
