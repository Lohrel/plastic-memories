package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The NPC walks after the player until told to stop, loses them, or gives up after a long while.
 * Nothing is mutated in the world, so the only things that can fail are distance and permission.
 */
final class FollowTask implements NpcTask {
    /** A following NPC that is never told to stop would hold its task slot forever. */
    private static final int MAX_DURATION_TICKS = 20 * 60 * 20;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private boolean moving;
    /** Keeping up with a sprinting player, or catching up with one left behind. */
    private boolean running;
    private boolean finished;

    private FollowTask(ServerPlayer player, NpcHandle npc, ServerLevel originLevel, long requestId, long deadline) {
        this.player = player;
        this.npc = npc;
        this.originLevel = originLevel;
        this.requestId = requestId;
        this.deadline = deadline;
        this.navigator = new NpcNavigator(npc.entity(), FollowPolicy.WALKING);
    }

    static FollowTask start(ServerPlayer player, NpcHandle npc, long requestId) {
        ServerLevel level = player.serverLevel();
        return new FollowTask(player, npc, level, requestId, level.getGameTime() + MAX_DURATION_TICKS);
    }

    @Override
    public boolean tick() {
        if (finished) {
            return true;
        }
        if (!player.isAlive() || player.hasDisconnected() || npc.entity().isRemoved() || !npc.entity().isAlive()
                || !TaskLevelPolicy.remainsInOrigin(originLevel, player.serverLevel(), npc.entity().level())) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        if (player.isSpectator() || !npc.canAssignSkill(player)) {
            finish(SkillResultCode.PERMISSION_DENIED);
            return true;
        }
        if (!npc.availableForSkill()) {
            // Given a job of their own while walking with you.
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        long gameTime = originLevel.getGameTime();
        double distanceSquared = npc.entity().distanceToSqr(player);
        if (FollowPolicy.lost(distanceSquared)) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        if (gameTime > deadline) {
            // Twenty minutes of walking with someone is a job finished, not a player lost.
            finish(SkillResultCode.SUCCESS);
            return true;
        }

        if (navigator.threatened()) {
            // Running from something comes first; walking them back after the player would walk
            // them back into it.
            moving = false;
            running = false;
            return false;
        }
        npc.entity().getLookControl().setLookAt(player, 30, 30);
        if (FollowPolicy.shouldCatchUp(distanceSquared, moving)) {
            double speed = FollowPolicy.speed(distanceSquared, gait());
            running = speed > FollowPolicy.WALKING;
            navigator.setSpeed(speed);
            navigator.walkTo(player, gameTime);
            moving = true;
        } else if (moving) {
            // Close enough: stop walking, but stay in the task so they set off again when the
            // player wanders away.
            navigator.stop();
            navigator.resetProgress(gameTime);
            moving = false;
            running = false;
        }
        return false;
    }

    private FollowPolicy.Gait gait() {
        if (player.isShiftKeyDown()) {
            return FollowPolicy.Gait.SNEAKING;
        }
        return player.isSprinting() ? FollowPolicy.Gait.SPRINTING : FollowPolicy.Gait.WALKING;
    }

    @Override
    public boolean yields() {
        return true;
    }

    /** Her pace is the player's, hurried or not: she runs while they sprint, or to catch up (ADR 033 §1). */
    @Override
    public boolean runs(boolean hurried) {
        return running;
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
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.FOLLOW, result));
    }
}
