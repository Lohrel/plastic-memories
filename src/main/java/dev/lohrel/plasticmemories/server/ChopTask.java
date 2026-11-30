package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.HeldFor;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import dev.lohrel.plasticmemories.skill.SkillReach;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side CHOP skill: cut down a nearby tree and bring the wood back.
 *
 * <p>She chops as a player chops (ADR 027 §1): with her own axe, log by log (Digging), each within her
 * reach and sight, the lowest first, from beside the trunk and then from where it stood, looking up;
 * where FallingTree is installed it brings the tree down for her as it does for a player. What falls
 * she picks up, and brings. With no axe of her own she does not start; if her last one breaks on the
 * tree she finishes by hand, as a player would, rather than leave it floating. She takes on only a tree
 * she can finish from the ground (TreeChopping), and breaks only what the player who asked could break
 * themselves: every log is checked on their authority before the first is cut (BreakPermission), and
 * her hands act in their name. What keeps houses standing: a log with no leaves over it is not a tree,
 * and wood that does not stand alone as one tree (TreeShape) is never cut.
 */
final class ChopTask implements NpcTask {
    /** Time to walk to a tree 128 blocks off, cut it and walk back. */
    private static final int MAX_DURATION_TICKS = 20 * 300;
    /** She may go as far as she looks for a tree, from a player within earshot. */
    private static final double TASK_RANGE = NearbyTreeLocator.RANGE + SkillReach.USUAL;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;
    /** Within an arm's swing of the trunk and seeing it: nobody chops a tree through a wall. */
    private static final ReachableTargets.Arrival CUTTING = ReachableTargets.Arrival.inSight(3);
    /** How long she looks for what fell, once the tree is down, before bringing what she has. */
    private static final int COLLECTING_TICKS = 20 * 15;
    /**
     * This near, and on her level, she walks straight at a spot or at what fell: the pathfinder stops a
     * block short, and now and then finds no way to a spot beside a cut trunk.
     */
    private static final double STRAIGHT_SQUARED = 3.0 * 3.0;
    /** A spot or a drop she gets no closer to for this long is given up on. */
    private static final int NO_HEADWAY_TICKS = 40;

    private enum Phase {
        CHOPPING,
        COLLECTING,
        DELIVERING
    }

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private final WalkToAsker toAsker;
    private final TreeShape.Tree tree;
    private final DropPickup pickup;
    /** What she picked up of what fell, and holds for the player (ADR 027 §2), stack by stack. */
    private final List<ItemStack> cut = new ArrayList<>();
    /** Places she could not get to: not tried again on this tree. */
    private final Set<BlockPos> unreachable = new HashSet<>();
    /** Leaves or vines in her way that the player may not break: never cleared, nor stood to clear. */
    private final Set<BlockPos> uncleared = new HashSet<>();
    private Phase phase = Phase.CHOPPING;
    @Nullable
    private Digging digging;
    @Nullable
    private BlockPos goingTo;
    /** What she is walking to, a spot or a drop, and her headway towards it. */
    @Nullable
    private Object approaching;
    private double closest;
    private long headwaySince;
    /** Every log was found within the player's own rights, before the first was cut. */
    private boolean permitted;
    /** Set when a log was there but off limits, so "no tree" is never said about a refusal. */
    private boolean refused;
    /** Some of the tree is down: from then on a broken axe does not leave it half cut. */
    private boolean started;
    private long collectingUntil;
    private boolean finished;

    private ChopTask(ServerPlayer player, NpcHandle npc, long requestId, TreeShape.Tree tree) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.toAsker = new WalkToAsker(npc.entity(), player, navigator);
        this.tree = tree;
        this.pickup = new DropPickup(player.getUUID());
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        return start(player, npc, requestId, NearbyTreeLocator.RANGE);
    }

    /** @param range how far she looks for a tree; less in game tests, to keep neighbouring tests' trees out */
    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId, int range) {
        ItemStack axe = npc.hold(NpcTools.ownAxe(npc));
        if (axe.isEmpty()) {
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
            // Only one tree standing alone: a giant or a tree built into a cabin stays standing.
            Map<BlockPos, TreeShape.Tree> trees = feet
                    .flatMap(foot -> TreeShape.of(level, foot).stream())
                    .collect(Collectors.toMap(TreeShape.Tree::foot, Function.identity(), (one, other) -> one,
                            LinkedHashMap::new));
            if (trees.isEmpty()) {
                return TaskStartResult.failed(SkillResultCode.NO_TARGET);
            }
            // And one that will not be left floating: one she can finish herself, or one FallingTree, as it is
            // set up here, brings down for her. Judged in order, only until one she can get to is found; the
            // way there is planned for a few at most, as ReachableTargets does.
            float eyeHeight = npc.entity().getEyeHeight();
            int checks = 0;
            boolean choppable = false;
            for (TreeShape.Tree tree : trees.values()) {
                if (!TreeChopping.finishable(level, tree, eyeHeight)
                        && !FallingTreeCompat.fellsWhole(tree, level.getBlockState(tree.foot()), axe)) {
                    continue;
                }
                choppable = true;
                if (checks++ >= ReachableTargets.MAX_CHECKS) {
                    break;
                }
                if (ReachableTargets.reachable(npc.entity(), tree.foot(), CUTTING)) {
                    return TaskStartResult.started(new ChopTask(player, npc, requestId, tree));
                }
            }
            if (choppable) {
                return TaskStartResult.failed(SkillResultCode.NO_PATH);
            }
            // Trees there, none she could finish: say so if she could get to one, else that she cannot get there.
            boolean reachable = ReachableTargets.first(List.copyOf(trees.keySet()), ReachableTargets.MAX_CHECKS,
                    foot -> ReachableTargets.reachable(npc.entity(), foot, CUTTING)).isPresent();
            return TaskStartResult.failed(reachable ? SkillResultCode.NO_TARGET : SkillResultCode.NO_PATH);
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
            // Never got to the tree: no way there. On the way back: she couldn't reach them, and keeps the
            // wood. Otherwise she was stopped, holding the wood or not.
            finish(phase == Phase.DELIVERING ? SkillResultCode.ASKER_OUT_OF_REACH
                    : !started && cut.isEmpty() ? SkillResultCode.NO_PATH : SkillResultCode.INTERRUPTED);
            return true;
        }
        // What falls within her reach she picks up as she goes, as a player does.
        pickup.pickUp(npc, this::pickedUp);
        switch (phase) {
            case CHOPPING -> tickChopping(gameTime);
            case COLLECTING -> tickCollecting(gameTime);
            case DELIVERING -> tickDelivery(gameTime);
        }
        return finished;
    }

    private void tickChopping(long gameTime) {
        List<BlockPos> standing = TreeChopping.standing(originLevel, tree);
        if (standing.isEmpty()) {
            startCollecting(gameTime);
            return;
        }
        if (!started && !NpcTools.has(npc, NpcTools.ownAxe(npc))) {
            // Taken from her, or broken on another task: nothing to chop with.
            finish(SkillResultCode.NO_TOOL);
            return;
        }
        if (digging == null) {
            Optional<BlockPos> next = TreeChopping.next(npc.entity(), standing, uncleared);
            if (next.isEmpty()) {
                walkToCut(standing, gameTime);
                return;
            }
            if (!permitted(next.get())) {
                return;
            }
            goingTo = null;
            digging = new Digging(next.get());
        }
        navigator.waitAt(digging.block(), gameTime);
        boolean wood = tree.wood().test(originLevel.getBlockState(digging.block()));
        Digging.Step step = digging.tick(npc, player, toolFor(wood), pickup::add, this::pickedUp);
        switch (step) {
            case DIGGING -> {
            }
            case BROKEN -> {
                started |= wood;
                digging = null;
            }
            case REFUSED -> {
                // Her hands were refused where the player's own rights were not.
                if (wood) {
                    refused = true;
                    startCollecting(gameTime);
                } else {
                    uncleared.add(digging.block());
                }
                digging = null;
            }
            case OUT_OF_REACH -> digging = null;
        }
    }

    /**
     * Whether she may cut this, on the asker's authority. Before the first log every log is asked: one off
     * limits, and none is cut, so no part of a tree is left hanging over a claim's edge. A leaf or vine in
     * the way is asked as it comes; one refused is left, and she looks for another way.
     */
    private boolean permitted(BlockPos block) {
        if (!permitted) {
            List<BlockPos> standing = TreeChopping.standing(originLevel, tree);
            if (!standing.stream().allMatch(log -> BreakPermission.allowed(originLevel, player, log,
                    originLevel.getBlockState(log)))) {
                refused = true;
                finish(SkillResultCode.PERMISSION_DENIED);
                return false;
            }
            permitted = true;
        }
        if (!tree.wood().test(originLevel.getBlockState(block))
                && !BreakPermission.allowed(originLevel, player, block, originLevel.getBlockState(block))) {
            uncleared.add(block);
            return false;
        }
        return true;
    }

    /**
     * Her own axe for wood; a bare hand for leaves and vines, as a player clears them, sparing the axe; a
     * bare hand for wood too once her last axe broke on this tree, rather than leave it floating.
     */
    private ItemStack toolFor(boolean wood) {
        if (wood) {
            ItemStack axe = npc.hold(NpcTools.ownAxe(npc));
            if (!axe.isEmpty()) {
                return axe;
            }
        }
        npc.emptyHand();
        return ItemStack.EMPTY;
    }

    /** Nothing to cut from here: to where she can get at the lowest wood. */
    private void walkToCut(List<BlockPos> standing, long gameTime) {
        if (goingTo == null) {
            goingTo = TreeChopping.spot(npc.entity(), tree, standing, unreachable, uncleared).orElse(null);
            if (goingTo == null) {
                // The rest is out of her reach: what was cut is what she brings.
                startCollecting(gameTime);
                return;
            }
        }
        if (!approach(goingTo, Vec3.atBottomCenterOf(goingTo), goingTo, gameTime)) {
            unreachable.add(goingTo);
            goingTo = null;
        }
    }

    /**
     * Walks towards a point: straight when it is near and on her level, else by a path. False once she
     * has got no closer to it for a while, whether the pathfinder found a way or not.
     */
    private boolean approach(Object target, Vec3 point, BlockPos block, long gameTime) {
        Mob body = npc.entity();
        double distance = body.position().distanceToSqr(point);
        if (target != approaching) {
            approaching = target;
            closest = distance;
            headwaySince = gameTime;
            navigator.resetProgress(gameTime);
        } else if (distance < closest - 0.01) {
            closest = distance;
            headwaySince = gameTime;
        } else if (gameTime - headwaySince > NO_HEADWAY_TICKS) {
            return false;
        }
        if (distance <= STRAIGHT_SQUARED && Math.abs(point.y - body.getY()) < 1.0) {
            navigator.stepTowards(point, gameTime);
        } else {
            navigator.walkTo(block, gameTime);
        }
        return true;
    }

    private void pickedUp(ItemStack stack) {
        cut.add(stack);
        npc.heldFor().took(player.getUUID(), stack, npc.inventory());
    }

    private void startCollecting(long gameTime) {
        if (digging != null) {
            digging.stop(npc.entity());
            digging = null;
        }
        phase = Phase.COLLECTING;
        collectingUntil = gameTime + COLLECTING_TICKS;
        navigator.resetProgress(gameTime);
    }

    /**
     * What fell out of her reach she walks to; what came to rest on leaves she clears the leaves under, so
     * it falls, as a player would; what she cannot get to she leaves.
     */
    private void tickCollecting(long gameTime) {
        Mob body = npc.entity();
        if (digging != null) {
            Digging.Step step = digging.tick(npc, player, toolFor(false), pickup::add, this::pickedUp);
            if (step == Digging.Step.REFUSED) {
                uncleared.add(digging.block());
            }
            if (step != Digging.Step.DIGGING) {
                digging = null;
            }
            return;
        }
        Optional<ItemEntity> nearest = pickup.nearest(body);
        if (nearest.isEmpty() || gameTime > collectingUntil) {
            startDelivering(gameTime);
            return;
        }
        ItemEntity drop = nearest.get();
        if (!drop.onGround()) {
            // Still falling: where it comes to rest decides how to get it.
            navigator.waitAt(drop.blockPosition(), gameTime);
            return;
        }
        Optional<BlockPos> leaf = TreeChopping.clearableUnder(originLevel, drop.getBoundingBox(), uncleared);
        if (leaf.isPresent()) {
            BlockPos resting = leaf.get();
            // That leaf, or leaf after leaf in the way of her aim at it.
            Optional<BlockPos> clear = TreeChopping.towards(originLevel, body.getEyePosition(), resting, body, uncleared);
            if (clear.isPresent()) {
                if (permitted(clear.get())) {
                    digging = new Digging(clear.get());
                }
                return;
            }
            Optional<BlockPos> beneath = beneath(resting);
            if (beneath.isPresent() && approach(beneath.get(), Vec3.atBottomCenterOf(beneath.get()), beneath.get(),
                    gameTime)) {
                return;
            }
            pickup.forget(drop);
            return;
        }
        if (!approach(drop, drop.position(), drop.blockPosition(), gameTime)) {
            pickup.forget(drop);
        }
    }

    /** Where she can stand under a block that something rests on, to reach up to it. */
    private Optional<BlockPos> beneath(BlockPos block) {
        for (BlockPos at = block.below(); at.getY() >= tree.foot().getY() - 1; at = at.below()) {
            if (TreeChopping.standable(originLevel, at, Set.of())) {
                return Optional.of(at);
            }
        }
        return Optional.empty();
    }

    private void startDelivering(long gameTime) {
        phase = Phase.DELIVERING;
        navigator.stop();
        navigator.resetProgress(gameTime);
        if (cut.isEmpty()) {
            // Nothing cut: refused, or there was nothing she could cut. Cut, but nothing she could pick
            // up: the wood lies where it fell, for the player.
            finish(started ? SkillResultCode.SUCCESS : refused ? SkillResultCode.PERMISSION_DENIED
                    : SkillResultCode.NO_TARGET);
        }
    }

    private void tickDelivery(long gameTime) {
        HeldFor.Allowance theirs = theirs();
        npc.hold(stack -> wasCut(stack) && theirs.left(stack) > 0);
        switch (toAsker.tick(gameTime)) {
            case ARRIVED -> deliver();
            case GAVE_UP -> finish(SkillResultCode.ASKER_OUT_OF_REACH);
            default -> {
            }
        }
    }

    private void deliver() {
        navigator.stop();
        // What she cut for them and holds for them, no more, tossed at their feet: never wood she holds for
        // someone else. None left to give: taken from her on the way.
        NpcToss.Tossed handed = NpcToss.allowed(npc, player, cut.stream().mapToInt(ItemStack::getCount).sum(),
                this::wasCut, theirs(), given -> npc.heldFor().gave(player.getUUID(), given));
        finish(handed.count() > 0 ? SkillResultCode.SUCCESS
                : handed.full() ? SkillResultCode.INVENTORY_FULL : SkillResultCode.INTERRUPTED);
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
            stopWork();
            finished = true;
        }
    }

    private void stopWork() {
        if (digging != null) {
            digging.stop(npc.entity());
            digging = null;
        }
        navigator.stop();
        FarWalking.end(npc.entity());
    }

    private void finish(SkillResultCode result) {
        stopWork();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.CHOP, result));
    }
}
