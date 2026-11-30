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
 * "Look at that!": the NPC stops where it is and looks at whatever the player is pointing at for a
 * few seconds. A creature is followed with the eyes as it moves.
 */
final class LookTask implements NpcTask {
    private static final int LOOK_TICKS = 20 * 6;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final PlayerSight sight;
    private final long requestId;
    private final long until;
    private final NpcNavigator navigator;
    private boolean finished;

    private LookTask(ServerPlayer player, NpcHandle npc, PlayerSight sight, long requestId) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.sight = sight;
        this.requestId = requestId;
        this.until = originLevel.getGameTime() + LOOK_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
    }

    static LookTask start(ServerPlayer player, NpcHandle npc, long requestId) {
        return new LookTask(player, npc, PlayerSight.of(player, npc.entity()), requestId);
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
        long gameTime = originLevel.getGameTime();
        if (sight.entity() != null && sight.entity().isAlive()) {
            navigator.waitAt(sight.entity(), gameTime);
        } else {
            navigator.waitAt(BlockPos.containing(sight.point()), gameTime);
        }
        // The look target above goes through the brain, which only turns the head so far per tick;
        // setting the head straight as well is what makes it read as "she turned to look".
        Vec3 there = sight.position();
        npc.entity().getLookControl().setLookAt(there.x, there.y, there.z);
        if (gameTime >= until) {
            finish(SkillResultCode.SUCCESS);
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
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.LOOK_THERE, result));
    }
}
