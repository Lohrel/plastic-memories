package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.HeldFor;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import dev.lohrel.plasticmemories.skill.SkillReach;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side CHOP skill: fell a nearby tree and bring the wood back.
 *
 * <p>She chops with her own axe (ADR 027 §1), which takes the wear: none of her own, she says so. She
 * chops at the foot of the tree for a while, longer for a bigger tree, and then the whole tree comes
 * down at once (TreeFelling), as with the FallingTree mod: no climbing, nothing left floating.
 * She only breaks what the player who asked could break themselves: every log is checked on their
 * authority (BreakPermission). What keeps houses standing: a log with no leaves over it is not a tree,
 * and wood that does not stand alone as one tree (TreeShape) is never felled.
 */
final class ChopTask implements NpcTask {
    /** Time to walk to a tree 128 blocks off, fell it and walk back. */
    private static final int MAX_DURATION_TICKS = 20 * 300;
    /** She may go as far as she looks for a tree, from a player within earshot. */
    private static final double TASK_RANGE = NearbyTreeLocator.RANGE + SkillReach.USUAL;
    /** Chopping takes two seconds, and a third of a second more per log: a birch is quick, a giant slow. */
    private static final int BASE_CHOP_TICKS = 40;
    private static final int CHOP_TICKS_PER_LOG = 6;
    /** However big the tree, no longer than this to bring it down. */
    private static final int MAX_CHOP_TICKS = 20 * 12;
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
    /** What she cut and holds for the player (ADR 027 §2), stack by stack. */
    private List<ItemStack> cut = List.of();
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
        return start(player, npc, requestId, NearbyTreeLocator.RANGE);
    }

    /** @param range how far she looks for a tree; less in game tests, to keep neighbouring tests' trees out */
    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId, int range) {
        if (npc.hold(NpcTools.ownAxe(npc)).isEmpty()) {
            return TaskStartResult.failed(SkillResultCode.NO_TOOL);
        }
        ServerLevel level = player.serverLevel();
        // Only while the candidates are checked: the task takes it again once it runs (see tick).
        FarWalking.begin(npc.entity(), TASK_RANGE);
        try {
            // The tree the player is looking at first ("cut that one down"), then the nearest.
            Stream<BlockPos> feet = Stream.concat(
                    NearbyTreeLocator.lookedAt(level, player, npc.entity(), range).stream(),
                    NearbyTreeLocator.trees(level, npc.entity(), range).stream());
            // Only what can be felled whole is a candidate: a giant or a tree built into a cabin stays standing.
            Map<BlockPos, TreeShape.Tree> trees = feet
                    .flatMap(foot -> TreeShape.of(level, foot).stream())
                    .collect(Collectors.toMap(TreeShape.Tree::foot, Function.identity(), (one, other) -> one,
                            LinkedHashMap::new));
            return ReachableTargets.startAtReachable(npc.entity(), List.copyOf(trees.keySet()), CUTTING,
                    foot -> new ChopTask(player, npc, requestId, trees.get(foot)));
        } finally {
            FarWalking.end(npc.entity());
        }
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
        // Checked every tick: another chop's start takes and gives back the same reach.
        if (!FarWalking.active(npc.entity())) {
            FarWalking.begin(npc.entity(), TASK_RANGE);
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
        ItemStack axe = npc.hold(NpcTools.ownAxe(npc));
        if (axe.isEmpty()) {
            // Taken from her, or broken on another task: nothing to chop with.
            finish(SkillResultCode.NO_TOOL);
            return;
        }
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
        // A player's axe wears a point a log (Unbreaking applies), and may break.
        NpcTools.wear(npc, axe, felled.logs());
        cut = felled.cut();
        cut.forEach(stack -> npc.heldFor().took(player.getUUID(), stack, npc.inventory()));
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
        HeldFor.Allowance theirs = theirs();
        npc.hold(stack -> wasCut(stack) && theirs.left(stack) > 0);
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
        // What she cut for them and holds for them, no more: never wood she holds for someone else.
        int handed = FoodTransfer.moveAllowed(npc.inventory(), player.getInventory(), Inventory.INVENTORY_SIZE,
                cut.stream().mapToInt(ItemStack::getCount).sum(), this::wasCut, theirs(),
                given -> npc.heldFor().gave(player.getUUID(), given)).quantity();
        player.containerMenu.broadcastChanges();
        finish(handed > 0 ? SkillResultCode.SUCCESS : SkillResultCode.INVENTORY_FULL);
    }

    private boolean wasCut(ItemStack stack) {
        return cut.stream().anyMatch(wood -> wood.is(stack.getItem()));
    }

    private HeldFor.Allowance theirs() {
        return npc.heldFor().allowance(player.getUUID(), npc.inventory(), false);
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
                && TaskDistancePolicy.within(npc.entity().distanceToSqr(player), TASK_RANGE);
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
            FarWalking.end(npc.entity());
            finished = true;
        }
    }

    private void finish(SkillResultCode result) {
        navigator.stop();
        FarWalking.end(npc.entity());
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.CHOP, result));
    }
}
