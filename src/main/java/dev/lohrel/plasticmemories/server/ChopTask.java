package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side CHOP skill: cut down a nearby tree and bring the wood back.
 *
 * <p>This is the first skill that changes the world, so the rule is that the NPC may only break
 * what the player who asked could break themselves: every log is re-checked for permission, and the
 * break is announced as that player's, so anything guarding the land gets its say. A log with no
 * leaves over it is not a tree and is left alone, which is what keeps houses standing.
 */
final class ChopTask implements NpcTask {
    private static final int MAX_DURATION_TICKS = 20 * 150;
    /** A second and a half a log: long enough to watch, short enough not to be a chore. */
    private static final int TICKS_PER_LOG = 30;
    /** Shown in the NPC's hand while it chops; it is never given or dropped. */
    private static final ItemStack AXE = new ItemStack(Items.IRON_AXE);
    private static final double MOVEMENT_SPEED = 0.65;
    /** A player's reach, from the eyes: from the foot of a six-log tree, the top log too. */
    private static final double REACH_SQUARED = 4.5 * 4.5;
    private static final double DELIVERY_DISTANCE_SQUARED = 2.5 * 2.5;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private final List<BlockPos> logs;
    private final List<Item> cut = new ArrayList<>();
    private int logIndex;
    /** Set when a log was there but off limits, so "no tree" is never said about a refusal. */
    private boolean refused;
    private long felledAt;
    private boolean delivering;
    private boolean finished;

    private ChopTask(ServerPlayer player, NpcHandle npc, long requestId, List<BlockPos> logs) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.logs = logs;
    }

    /** Within an arm's swing of the trunk and seeing it: nobody chops a tree through a wall. */
    private static final ReachableTargets.Arrival CUTTING = ReachableTargets.Arrival.inSight(3);

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        ServerLevel level = player.serverLevel();
        return ReachableTargets.startAtReachable(npc.entity(), NearbyTreeLocator.trees(level, npc.entity()),
                CUTTING, bottom -> new ChopTask(player, npc, requestId, NearbyTreeLocator.trunk(level, bottom)));
    }

    /** The first log to cut: the bottom of the tree she chose. */
    BlockPos firstLog() {
        return logs.get(0);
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
        if (gameTime > deadline) {
            // Still holding the wood when time ran out: saying "delivered" would be a lie.
            finish(cut.isEmpty() ? SkillResultCode.NO_PATH : SkillResultCode.INTERRUPTED);
            return true;
        }
        if (delivering) {
            tickDelivery(gameTime);
        } else {
            tickChopping(gameTime);
        }
        return finished;
    }

    private void tickChopping(long gameTime) {
        if (logIndex >= logs.size()) {
            startDelivering(gameTime);
            return;
        }
        BlockPos log = logs.get(logIndex);
        BlockState state = originLevel.getBlockState(log);
        npc.holdItem(AXE);
        if (!state.is(net.minecraft.tags.BlockTags.LOGS)) {
            // Someone else got there first, or it burned down.
            nextLog(gameTime);
            return;
        }
        if (npc.entity().getEyePosition().distanceToSqr(log.getCenter()) > REACH_SQUARED) {
            navigator.walkTo(log, gameTime);
            if (navigator.cannotReach() || navigator.stuck(gameTime)) {
                // The rest of the trunk is out of reach; bring back what is already cut.
                startDelivering(gameTime);
            }
            return;
        }
        navigator.waitAt(log, gameTime);
        NpcGestures.working(npc.entity(), gameTime);
        if (felledAt == 0) {
            felledAt = gameTime + TICKS_PER_LOG;
            return;
        }
        if (gameTime < felledAt) {
            return;
        }
        fell(log, state);
        nextLog(gameTime);
    }

    /** Breaks one log, on the asking player's authority and never beyond it. */
    private void fell(BlockPos log, BlockState state) {
        if (!originLevel.mayInteract(player, log)) {
            refused = true;
            return;
        }
        // The game's own check, not a fresh event: this is what pre-cancels for adventure mode,
        // game-master blocks and anything else the player themselves could not break.
        BlockEvent.BreakEvent event = CommonHooks.fireBlockBreak(
                originLevel, player.gameMode.getGameModeForPlayer(), player, log, state);
        if (event.isCanceled()) {
            refused = true;
            return;
        }
        List<ItemStack> drops = Block.getDrops(state, originLevel, log, originLevel.getBlockEntity(log));
        if (!originLevel.removeBlock(log, false)) {
            // Nothing credited for a block still standing.
            return;
        }
        originLevel.levelEvent(2001, log, Block.getId(state));
        for (ItemStack drop : drops) {
            int inserted = FoodTransfer.insertInto(npc.inventory(), drop);
            if (inserted > 0) {
                cut.add(drop.getItem());
            }
            if (inserted < drop.getCount()) {
                // No room left: what will not fit falls where it was cut, as it would for anyone.
                Block.popResource(originLevel, log, drop.copyWithCount(drop.getCount() - inserted));
            }
        }
    }

    private void nextLog(long gameTime) {
        logIndex++;
        felledAt = 0;
        navigator.resetProgress(gameTime);
    }

    private void startDelivering(long gameTime) {
        delivering = true;
        navigator.stop();
        navigator.resetProgress(gameTime);
        if (cut.isEmpty()) {
            finish(refused ? SkillResultCode.PERMISSION_DENIED : SkillResultCode.NO_TARGET);
        }
    }

    private void tickDelivery(long gameTime) {
        npc.holdItem(NpcHands.first(npc.inventory(), stack -> stack.is(ItemTags.LOGS)));
        if (npc.entity().distanceToSqr(player) <= DELIVERY_DISTANCE_SQUARED) {
            deliver();
            return;
        }
        navigator.walkTo(player, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            finish(SkillResultCode.NO_PATH);
        }
    }

    private void deliver() {
        navigator.stop();
        int handed = 0;
        for (Item wood : List.copyOf(cut)) {
            FoodTransfer.Result moved = FoodTransfer.move(
                    npc.inventory(), player.getInventory(), Inventory.INVENTORY_SIZE, 64,
                    stack -> stack.is(wood));
            handed += moved.quantity();
        }
        player.containerMenu.broadcastChanges();
        finish(handed > 0 ? SkillResultCode.SUCCESS : SkillResultCode.INVENTORY_FULL);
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

    @Override
    public boolean belongsTo(UUID playerId) {
        return player.getUUID().equals(playerId);
    }

    @Override
    public void cancel() {
        if (!finished) {
            // Whatever was cut stays with the NPC rather than vanishing; asking again brings it back.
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
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.CHOP, result));
    }
}
