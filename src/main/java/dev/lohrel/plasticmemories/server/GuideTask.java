package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.Place;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The NPC shows the player the way to a place in the village, walking ahead and stopping to wait,
 * looking back, whenever the player falls behind. On arrival they turn to the place and point.
 */
final class GuideTask implements NpcTask {
    private static final int MAX_DURATION_TICKS = 20 * 60 * 3;
    private static final double ARRIVED_SQUARED = 3.0 * 3.0;
    /** Stop and wait once the player is this far behind, and set off again once they are close. */
    private static final double LEFT_BEHIND_SQUARED = 10.0 * 10.0;
    private static final double CAUGHT_UP_SQUARED = 5.0 * 5.0;
    private static final double LOST_SQUARED = 48.0 * 48.0;
    /** How long to stand at the place, turned to it, before the task is done. */
    private static final int PRESENTING_TICKS = 60;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final BlockPos destination;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private boolean waitingForPlayer;
    private long presentingUntil = -1;
    private boolean finished;

    private GuideTask(ServerPlayer player, NpcHandle npc, BlockPos destination, long requestId) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.destination = destination;
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), FollowPolicy.WALKING);
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, Place place, long requestId) {
        Optional<BlockPos> destination = PlaceLocator.find(player.serverLevel(), npc.entity(), place);
        if (destination.isEmpty()) {
            return TaskStartResult.failed(SkillResultCode.NO_TARGET);
        }
        return TaskStartResult.started(new GuideTask(player, npc, destination.orElseThrow(), requestId));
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
                || npc.entity().distanceToSqr(player) > LOST_SQUARED) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        long gameTime = originLevel.getGameTime();
        if (gameTime > deadline) {
            finish(SkillResultCode.NO_PATH);
            return true;
        }
        if (presentingUntil >= 0) {
            navigator.waitAt(destination, gameTime);
            if (gameTime >= presentingUntil) {
                finish(SkillResultCode.SUCCESS);
            }
            return finished;
        }
        if (npc.entity().distanceToSqr(destination.getCenter()) <= ARRIVED_SQUARED) {
            presentingUntil = gameTime + PRESENTING_TICKS;
            navigator.stop();
            // "Here it is": the one arm movement the game shows everyone without an animation.
            npc.entity().swing(InteractionHand.MAIN_HAND);
            return false;
        }
        double behind = npc.entity().distanceToSqr(player);
        waitingForPlayer = waitingForPlayer ? behind > CAUGHT_UP_SQUARED : behind > LEFT_BEHIND_SQUARED;
        if (waitingForPlayer) {
            navigator.waitAt(player, gameTime);
            return false;
        }
        navigator.walkTo(destination, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            finish(SkillResultCode.NO_PATH);
        }
        return finished;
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
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.SHOW_ME, result));
    }
}
