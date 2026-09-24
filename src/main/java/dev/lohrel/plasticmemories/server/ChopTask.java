package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side CHOP skill: fell a nearby tree and bring the wood back.
 *
 * <p>She chops at the foot of the tree for a while, longer for a bigger tree, and then the whole tree
 * comes down at once (TreeFelling), as with the FallingTree mod: no climbing, nothing left floating.
 * She only breaks what the player who asked could break themselves: every log is checked on their
 * authority (BreakPermission). What keeps houses standing: a log with no leaves over it is not a tree,
 * and wood that does not stand alone as one tree (TreeShape) is never felled.
 */
final class ChopTask implements NpcTask {
    private static final int MAX_DURATION_TICKS = 20 * 150;
    /** Chopping takes two seconds, and a third of a second more per log: a birch is quick, a giant slow. */
    private static final int BASE_CHOP_TICKS = 40;
    private static final int CHOP_TICKS_PER_LOG = 6;
    /** However big the tree, no longer than this to bring it down. */
    private static final int MAX_CHOP_TICKS = 20 * 12;
    /** Shown in the NPC's hand while it chops; it is never given or dropped. */
    private static final ItemStack AXE = new ItemStack(Items.IRON_AXE);
    private static final double MOVEMENT_SPEED = 0.65;
    /** A player's reach, from the eyes, to the foot of the tree. */
    private static final double REACH_SQUARED = 4.5 * 4.5;
    private static final double DELIVERY_DISTANCE_SQUARED = 2.5 * 2.5;
    /** Within an arm's swing of the trunk and seeing it: nobody chops a tree through a wall. */
    private static final ReachableTargets.Arrival CUTTING = ReachableTargets.Arrival.inSight(3);

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private final TreeShape.Tree tree;
    private List<Item> cut = List.of();
    /** Set when a log was there but off limits, so "no tree" is never said about a refusal. */
    private boolean refused;
    /** When the tree comes down; zero until she is at it. */
    private long fellsAt;
    private boolean delivering;
    private boolean finished;

    private ChopTask(ServerPlayer player, NpcHandle npc, long requestId, TreeShape.Tree tree) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.tree = tree;
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        ServerLevel level = player.serverLevel();
        // Only what can be felled whole is a candidate: a giant or a tree built into a cabin stays standing.
        Map<BlockPos, TreeShape.Tree> trees = NearbyTreeLocator.trees(level, npc.entity()).stream()
                .flatMap(foot -> TreeShape.of(level, foot).stream())
                .collect(Collectors.toMap(TreeShape.Tree::foot, Function.identity(), (one, other) -> one,
                        LinkedHashMap::new));
        return ReachableTargets.startAtReachable(npc.entity(), List.copyOf(trees.keySet()), CUTTING,
                foot -> new ChopTask(player, npc, requestId, trees.get(foot)));
    }

    /** The foot of the tree she chose. */
    BlockPos foot() {
        return tree.foot();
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
            // Never got to the tree: no way there. Otherwise she was stopped, holding the wood or not.
            finish(fellsAt == 0 && cut.isEmpty() ? SkillResultCode.NO_PATH : SkillResultCode.INTERRUPTED);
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
        npc.holdItem(AXE);
        BlockPos foot = tree.foot();
        if (!tree.wood().test(originLevel.getBlockState(foot))) {
            // Someone else felled it first.
            finish(SkillResultCode.NO_TARGET);
            return;
        }
        if (npc.entity().getEyePosition().distanceToSqr(foot.getCenter()) > REACH_SQUARED) {
            // Not there yet, or pushed away mid-chop: the tree comes down only with her at it.
            navigator.walkTo(foot, gameTime);
            if (navigator.cannotReach() || navigator.stuck(gameTime)) {
                finish(SkillResultCode.NO_PATH);
            }
            return;
        }
        navigator.waitAt(foot, gameTime);
        NpcGestures.working(npc.entity(), gameTime);
        if (fellsAt == 0) {
            fellsAt = gameTime + Math.min(MAX_CHOP_TICKS, BASE_CHOP_TICKS + CHOP_TICKS_PER_LOG * tree.logs().size());
            return;
        }
        if (gameTime < fellsAt) {
            return;
        }
        TreeFelling.Felled felled = TreeFelling.fell(originLevel, player, tree, npc.inventory());
        cut = felled.cut();
        refused = felled.refused();
        startDelivering(gameTime);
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
        for (Item wood : cut.stream().distinct().toList()) {
            // Each move empties one stack: again, until nothing more of it moves.
            int moved;
            do {
                moved = FoodTransfer.move(npc.inventory(), player.getInventory(), Inventory.INVENTORY_SIZE, 64,
                        stack -> stack.is(wood)).quantity();
                handed += moved;
            } while (moved > 0);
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
