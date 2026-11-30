package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.HeldFor;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side GIVE_FOOD and FETCH_ITEM skills: bring the requesting player what they asked for (ADR
 * 025), any food or one item, as many as asked. Also SHARE_MEAL, which fetches the same way but ends
 * with the NPC sitting down by the player and eating one plain meal of their own.
 *
 * <p>If the NPC already carries enough it may hand over, it walks straight to the player: what it holds
 * for them, and its own food (a fetch of an item hands over only what it holds for them; ADR 027 §2).
 * Otherwise it visits the containers where such things are kept
 * (that area of its home, else those around it) that the player could open, one by one (MOVING ->
 * EXAMINING), taking what it still needs from each, until it has enough or has seen them all
 * (CARRYING), then walks back and hands over what it has. Every tick re-checks that the player, NPC
 * and permissions are still valid, because anything can change while the task runs.
 */
final class GiveFoodTask implements NpcTask {
    private static final int MAX_DURATION_TICKS = 20 * 120; // Hard 2-minute cap for the whole task.
    private static final int TARGET_INTERACTION_TICKS = 60;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;
    static final int MEAL_TICKS = 20 * 8;

    enum Purpose {
        /** Hand the player food. */
        DELIVER,
        /** Sit with the player and eat. */
        SHARE,
        /**
         * A meal (ADR 033 §2.7): hand the player what they asked for, then sit beside them and eat ready
         * food of her own, taken from her pack or from the kitchen on the way.
         */
        BRING_AND_SHARE
    }

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final List<BlockPos> containerTargets;
    /** Null when she brings only what she carries, so there is no container search. */
    private final ContainerSearchProgress containerProgress;
    private final NpcNavigator navigator;
    private final WalkToAsker toAsker;
    private final Purpose purpose;
    private final SkillId skill;
    private final BringOrder order;
    /** How many she set off to bring: what she carried, and what she knew was in the chests. */
    private final int amount;
    /** Whether her own things count too (food she shares), beside what she holds for this player (see start). */
    private final boolean ownToo;
    private final NpcSeat seat;
    /** The food is only taken from the NPC when the meal is finished. */
    private final NpcMeal meal;
    /** Ready to eat as it is (ADR 033 §2.5): all she eats at the table. */
    private final Predicate<ItemStack> ready;
    /** How many she handed over before sitting down to eat (BRING_AND_SHARE). */
    private int delivered;
    /** Somewhere to sit and eat near the player (ADR 035 §2.3): a seat, else the ground. */
    private final Sitting sitting;
    /** On her way to sit down with this to eat. */
    private ItemStack toEat = ItemStack.EMPTY;
    /** How it ended, for the game tests. */
    private SkillResultCode result;
    private BlockPos openedContainerPosition;
    // These two pick the failure code when every container is used up: none there beats NO_PATH beats NO_CONTAINER.
    private boolean reachedContainer;
    private boolean failedContainerPath;
    private boolean finished;

    private GiveFoodTask(
            ServerPlayer player,
            NpcHandle npc,
            ServerLevel originLevel,
            long requestId,
            long deadline,
            List<BlockPos> containerTargets,
            ContainerSearchProgress containerProgress,
            Purpose purpose,
            SkillId skill,
            BringOrder order,
            int amount,
            boolean ownToo) {
        this.player = player;
        this.npc = npc;
        this.originLevel = originLevel;
        this.requestId = requestId;
        this.deadline = deadline;
        this.containerTargets = containerTargets;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.toAsker = new WalkToAsker(npc.entity(), player, navigator);
        this.containerProgress = containerProgress;
        this.purpose = purpose;
        this.skill = skill;
        this.order = order;
        this.amount = amount;
        this.ownToo = ownToo;
        this.seat = new NpcSeat(npc.entity());
        this.meal = new NpcMeal(npc, originLevel);
        this.ready = Snacks.ready(originLevel);
        this.sitting = new Sitting(npc.entity(), navigator, seat, originLevel, false, 2.5 * 2.5);
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId, Purpose purpose) {
        Predicate<ItemStack> ready = Snacks.ready(player.serverLevel());
        return purpose == Purpose.SHARE
                ? start(player, npc, requestId, SkillId.SHARE_MEAL, purpose, BringOrder.meal(ready))
                : start(player, npc, requestId, SkillId.GIVE_FOOD, purpose, BringOrder.snack(ready));
    }

    /**
     * At a meal (ADR 033 §2.7): what was named, GIVE_FOOD or FETCH_ITEM of a food, brought to the player,
     * and then she eats beside them.
     */
    static TaskStartResult bringAndShare(ServerPlayer player, NpcHandle npc, long requestId, SkillId skill,
                                         String detail) {
        Optional<BringOrder> order = skill == SkillId.FETCH_ITEM ? BringOrder.item(detail)
                : BringOrder.food(detail, Snacks.ready(player.serverLevel()));
        return order.map(bring -> start(player, npc, requestId, skill, Purpose.BRING_AND_SHARE, bring))
                .orElse(TaskStartResult.failed(SkillResultCode.INVALID_REQUEST));
    }

    /**
     * Asked to eat with nothing ready on her (ADR 036 §1.3): ready food fetched from the house for herself,
     * the kitchen first, and eaten beside the player.
     */
    static TaskStartResult forHerself(ServerPlayer player, NpcHandle npc, long requestId) {
        return start(player, npc, requestId, SkillId.EAT, Purpose.SHARE, BringOrder.meal(Snacks.ready(player.serverLevel())));
    }

    /** At a meal she could not cook for (ADR 033 §2.2): ready food for the player, and she eats beside them. */
    static TaskStartResult snackTogether(ServerPlayer player, NpcHandle npc, long requestId, SkillId skill) {
        return start(player, npc, requestId, skill, Purpose.BRING_AND_SHARE,
                BringOrder.snack(Snacks.ready(player.serverLevel())));
    }

    /**
     * GIVE_FOOD or FETCH_ITEM with the client's order (ADR 025). A fetch with no item is the client
     * finding none of what was asked among what she knows of.
     */
    static TaskStartResult fetch(ServerPlayer player, NpcHandle npc, long requestId, SkillId skill, String detail) {
        if (skill == SkillId.FETCH_ITEM && detail.isEmpty()) {
            return TaskStartResult.failed(SkillResultCode.NO_ITEM);
        }
        Optional<BringOrder> order = skill == SkillId.FETCH_ITEM ? BringOrder.item(detail)
                : BringOrder.food(detail, Snacks.ready(player.serverLevel()));
        return order.map(bring -> start(player, npc, requestId, skill, Purpose.DELIVER, bring))
                .orElse(TaskStartResult.failed(SkillResultCode.INVALID_REQUEST));
    }

    private static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId, SkillId skill,
                                         Purpose purpose, BringOrder order) {
        ServerLevel originLevel = player.serverLevel();
        // What she holds for this player is theirs to have (ADR 027 §2); what she holds for anyone else is
        // not. A fetch of an item brings only that, never her own things; food she shares as she always has.
        boolean ownToo = skill != SkillId.FETCH_ITEM;
        HeldFor.Allowance allowance = npc.heldFor().allowance(player.getUUID(), npc.inventory(), ownToo);
        int carried = allowance.total(order.wanted());
        // A snack is chosen from all she can get (ADR 033 §2.4), so every container is looked in first.
        boolean choosing = order.snack();
        // Where such things are kept (ADR 025, 027): that area of her home, else the containers around her.
        List<BlockPos> found = carried >= order.count() && !choosing
                ? List.of()
                : HomeContainers.containersFor(originLevel, npc.entity(), order.area());
        // Looked at now, so the first answer can say there are none, fewer than asked, or that they are
        // protected or in the way (ADR 014, 022), rather than her setting off and finding out at the chest.
        int containers = 0;
        int permitted = 0;
        int there = 0;
        ItemStack sample = ItemStack.EMPTY;
        List<BlockPos> targets = new ArrayList<>();
        List<Container> opened = new ArrayList<>();
        for (int index = 0; index < found.size(); index++) {
            if (!choosing && there >= order.count() - carried) {
                // Enough known of: the rest are not opened, nor their claim mods asked, until she is there.
                targets.addAll(found.subList(index, found.size()));
                break;
            }
            BlockPos position = found.get(index);
            HomeContainers.Look look = HomeContainers.look(originLevel, npc.entity(), position, player, order.area());
            if (look.reach() == HomeContainers.Reach.ELSEWHERE) {
                continue;
            }
            containers++;
            if (look.reach() == HomeContainers.Reach.PROTECTED) {
                continue;
            }
            permitted++;
            if (look.container().isPresent()) {
                // Only containers she can open are walked to; one protected or in the way is not.
                targets.add(position);
                opened.add(look.container().get());
                there += FoodTransfer.count(look.container().get(), order.wanted());
                if (sample.isEmpty()) {
                    sample = first(look.container().get(), order.wanted());
                }
            }
        }
        if (choosing) {
            Optional<ItemStack> chosen = Snacks.choose(snacksWithin(npc.inventory(), allowance, opened, order.wanted()));
            if (chosen.isPresent()) {
                order = BringOrder.snackOf(chosen.get());
                carried = allowance.total(order.wanted());
                there = 0;
                sample = ItemStack.EMPTY;
                List<BlockPos> holding = new ArrayList<>();
                for (int index = 0; index < opened.size(); index++) {
                    int here = FoodTransfer.count(opened.get(index), order.wanted());
                    if (here > 0) {
                        // Only the containers that have it are walked to.
                        holding.add(targets.get(index));
                        there += here;
                        if (sample.isEmpty()) {
                            sample = first(opened.get(index), order.wanted());
                        }
                    }
                }
                targets = holding;
            }
        }
        int room = sample.isEmpty() ? 0 : FoodTransfer.room(npc.inventory(), sample);
        GiveFoodStartPlanner.Plan plan = GiveFoodStartPlanner.resolve(
                order.count(), carried, containers, permitted, targets.size(), there, room, order.noneThere(),
                HomeContainers.unmarked(originLevel, npc.entity(), order.area()).orElse(SkillResultCode.NO_CONTAINER));
        if (plan.result() == GiveFoodStartPlanner.Result.FAILED) {
            return TaskStartResult.failed(plan.failure());
        }
        ContainerSearchProgress progress = plan.result() == GiveFoodStartPlanner.Result.SEARCH_CONTAINERS
                ? new ContainerSearchProgress(targets.size(), TARGET_INTERACTION_TICKS)
                : null;
        return TaskStartResult.started(new GiveFoodTask(
                player,
                npc,
                originLevel,
                requestId,
                originLevel.getGameTime() + MAX_DURATION_TICKS,
                targets,
                progress,
                purpose,
                skill,
                order,
                plan.amount(),
                ownToo), plan.amount(), plan.shortfall());
    }

    /** Where she sat to eat, for the game tests. */
    Sitting sitting() {
        return sitting;
    }

    /** What she is bringing: for tests. */
    BringOrder order() {
        return order;
    }

    Purpose purpose() {
        return purpose;
    }

    /** How it ended, for the game tests; null while it runs or when it stopped without a word. */
    SkillResultCode result() {
        return result;
    }

    /** What she could bring as a snack, in the order she would find it: her own pack, then each container. */
    private static List<ItemStack> snacksWithin(Container pack, HeldFor.Allowance allowance, List<Container> opened,
                                               Predicate<ItemStack> wanted) {
        List<ItemStack> found = new ArrayList<>();
        for (int slot = 0; slot < pack.getContainerSize(); slot++) {
            ItemStack stack = pack.getItem(slot);
            if (wanted.test(stack) && allowance.left(stack) > 0) {
                found.add(stack);
            }
        }
        for (Container container : opened) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                if (wanted.test(container.getItem(slot))) {
                    found.add(container.getItem(slot));
                }
            }
        }
        return found;
    }

    private static ItemStack first(Container container, Predicate<ItemStack> wanted) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (wanted.test(container.getItem(slot))) {
                return container.getItem(slot);
            }
        }
        return ItemStack.EMPTY;
    }

    /** How many of these she may hand this player: what she holds for them, and her own if she shares them. */
    private int held() {
        return allowance().total(order.wanted());
    }

    private HeldFor.Allowance allowance() {
        return npc.heldFor().allowance(player.getUUID(), npc.inventory(), ownToo);
    }

    /** Eating together is company: asked for something else, she puts the food down. */
    @Override
    public boolean yields() {
        return purpose == Purpose.SHARE || purpose == Purpose.BRING_AND_SHARE && meal.eating();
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
        if (player.isSpectator() || !npc.canAssignSkill(player)) {
            finish(SkillResultCode.PERMISSION_DENIED);
            return true;
        }
        if (!npc.availableForSkill()) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        long gameTime = originLevel.getGameTime();
        if (gameTime > deadline) {
            boolean bringing = !meal.eating() && (containerProgress == null
                    || containerProgress.phase() == ContainerSearchProgress.Phase.CARRYING);
            // On the way back it means she couldn't reach the player, and still has it; else she couldn't get somewhere.
            finish(bringing ? SkillResultCode.ASKER_OUT_OF_REACH : SkillResultCode.NO_PATH);
            return true;
        }
        if (!toEat.isEmpty()) {
            if (sitting.sitDown(player, gameTime)) {
                meal.begin(toEat, gameTime, MEAL_TICKS);
                toEat = ItemStack.EMPTY;
            }
        } else if (meal.eating()) {
            eat(gameTime);
        } else if (containerProgress == null
                || containerProgress.phase() == ContainerSearchProgress.Phase.CARRYING) {
            tickDelivery(gameTime);
        } else if (containerProgress.phase() == ContainerSearchProgress.Phase.MOVING) {
            tickMovingToContainer(gameTime);
        } else if (containerProgress.phase() == ContainerSearchProgress.Phase.EXAMINING) {
            tickExaminingContainer(gameTime);
        } else {
            finishIfContainersExhausted();
        }
        return finished;
    }

    @Override
    public boolean belongsTo(UUID playerId) {
        return player.getUUID().equals(playerId);
    }

    @Override
    public void abortQuietly() {
        if (!finished) {
            meal.end();
            seat.stand();
            closeContainer();
            navigator.stop();
            finished = true;
        }
    }

    private boolean isStillValid() {
        return player.isAlive()
                && !player.hasDisconnected()
                && TaskLevelPolicy.remainsInOrigin(
                        originLevel, player.serverLevel(), npc.entity().level())
                && npc.entity().isAlive()
                && !npc.entity().isRemoved()
                && TaskDistancePolicy.withinTaskRange(npc.entity().distanceToSqr(player));
    }

    private void tickMovingToContainer(long gameTime) {
        BlockPos target = currentTarget();
        ServerLevel level = originLevel;
        if (level.getChunkSource().getChunkNow(target.getX() >> 4, target.getZ() >> 4) == null
                || !ContainerLocator.supports(level.getBlockState(target).getBlock())) {
            skipCurrentContainer(false);
            return;
        }
        npc.entity().getLookControl().setLookAt(
                target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
        if (ContainerInteractionRange.isWithinArrivalDistance(
                npc.entity().distanceToSqr(target.getCenter()))) {
            if (ContainerInteractionEffects.isOccupied(level, target)) {
                // Someone else has it open; wait instead of skipping it.
                navigator.stop();
                return;
            }
            var resolved = HomeContainers.open(level, npc.entity(), target, player, order.area());
            if (resolved.isEmpty()) {
                skipCurrentContainer(false);
                return;
            }
            navigator.stop();
            openedContainerPosition = target;
            ContainerInteractionEffects.begin(level, target);
            npc.entity().swing(InteractionHand.MAIN_HAND);
            reachedContainer = true;
            containerProgress.arrived(gameTime);
            return;
        }
        navigator.walkTo(target, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            // The walking behaviour has already worked out there is no way there, or the NPC has
            // been shuffling against a fence for five seconds. Either way, try the next container.
            skipCurrentContainer(true);
        }
    }

    private void tickExaminingContainer(long gameTime) {
        BlockPos target = currentTarget();
        // Stood at the chest going through it, rather than drifting off mid-search.
        navigator.waitAt(target, gameTime);
        if (!ContainerInteractionRange.isWithinRetentionDistance(
                npc.entity().distanceToSqr(target.getCenter()))) {
            closeContainer();
            containerProgress.interactionInterrupted();
            return;
        }
        NpcGestures.working(npc.entity(), gameTime);
        ContainerInteractionEffects.maintain(originLevel, target);
        if (!containerProgress.readyToInspect(gameTime)) {
            return;
        }

        // Look the container up again: it may have been broken, locked or emptied during the wait.
        closeContainer();
        var liveContainer = HomeContainers.open(originLevel, npc.entity(), target, player, order.area());
        if (liveContainer.isEmpty()) {
            containerProgress.inspected(false);
            finishIfContainersExhausted();
            return;
        }
        int still = amount - held();
        FoodTransfer.Result transfer = still <= 0
                ? new FoodTransfer.Result(FoodTransferPlan.Result.READY, 0)
                : FoodTransfer.moveUpTo(liveContainer.orElseThrow(), npc.inventory(),
                        npc.inventory().getContainerSize(), still, order.wanted(),
                        taken -> npc.heldFor().took(player.getUUID(), taken, npc.inventory()));
        if (transfer.result() == FoodTransferPlan.Result.INVENTORY_FULL && held() == 0) {
            finish(SkillResultCode.NPC_INVENTORY_FULL);
            return;
        }
        if (purpose == Purpose.BRING_AND_SHARE && !hasHerPortion()) {
            takeHerPortion(liveContainer.orElseThrow());
        }
        // Took fewer than she still needed though some are left here: her hands are full.
        boolean handsFull = transfer.result() == FoodTransferPlan.Result.INVENTORY_FULL
                || transfer.quantity() < still && FoodTransfer.has(liveContainer.orElseThrow(), order.wanted());
        // Enough, or her hands are full: back to the player with what she has.
        if (held() >= amount || handsFull) {
            containerProgress.inspected(true);
            return;
        }
        // Not here, or not enough here: try the next container.
        containerProgress.inspected(false);
        finishIfContainersExhausted();
    }

    private void tickDelivery(long gameTime) {
        HeldFor.Allowance allowance = allowance();
        npc.hold(stack -> order.wanted().test(stack) && allowance.left(stack) > 0);
        switch (toAsker.tick(gameTime)) {
            case ARRIVED -> {
                if (purpose == Purpose.SHARE) {
                    sitDownToEat(gameTime);
                } else {
                    deliver(gameTime);
                }
            }
            case GAVE_UP -> finish(SkillResultCode.ASKER_OUT_OF_REACH);
            default -> {
            }
        }
    }

    /**
     * As many as she set off to bring, of only what was asked for, tossed at the player's feet as a player
     * hands things over (ADR 027 §1); what their pockets have no room for she keeps.
     */
    private void deliver(long gameTime) {
        navigator.stop();
        NpcToss.Tossed handed = NpcToss.allowed(npc, player, amount, order.wanted(), allowance(),
                given -> npc.heldFor().gave(player.getUUID(), given));
        if (handed.count() > 0 && purpose == Purpose.BRING_AND_SHARE) {
            delivered = handed.count();
            sitDownToEat(gameTime);
        } else if (handed.count() > 0) {
            finish(SkillResultCode.SUCCESS, handed.count());
        } else {
            finish(handed.full() ? SkillResultCode.INVENTORY_FULL : order.noneThere());
        }
    }

    private void sitDownToEat(long gameTime) {
        navigator.stop();
        ItemStack food = FoodTransfer.firstAllowed(npc.inventory(), ready, eatingAllowance());
        if (food.isEmpty()) {
            // At a meal the player has theirs; with nothing ready of her own, she only keeps them company.
            if (purpose == Purpose.BRING_AND_SHARE) {
                finish(SkillResultCode.SUCCESS, delivered);
            } else {
                finish(SkillResultCode.NO_FOOD);
            }
            return;
        }
        // To a seat near the player, else the ground beside them, and then the meal (ADR 035 §2.3).
        toEat = food.copyWithCount(1);
    }

    /** The food is only used up once it is eaten: interrupted half way, she still has it. */
    private void eat(long gameTime) {
        sitting.hold(player);
        if (!meal.chew(gameTime)) {
            return;
        }
        ItemStack eaten = FoodTransfer.takeOneAllowed(npc.inventory(), ready, eatingAllowance());
        if (eaten.isEmpty()) {
            // Taken off them mid-meal, by a hopper or another mod. Nothing was eaten, so say so.
            finish(SkillResultCode.NO_FOOD);
            return;
        }
        npc.heldFor().gave(player.getUUID(), eaten);
        if (!npc.eatNow(eaten)) {
            meal.burp();
        }
        finish(SkillResultCode.SUCCESS, delivered);
    }

    /** What she may eat at the table: for a meal her own food too, whatever the player asked her to fetch. */
    private HeldFor.Allowance eatingAllowance() {
        return purpose == Purpose.BRING_AND_SHARE
                ? npc.heldFor().allowance(player.getUUID(), npc.inventory(), true) : allowance();
    }

    /** Ready food she has beyond what she is bringing the player. */
    private boolean hasHerPortion() {
        HeldFor.Allowance mine = eatingAllowance();
        int besides = mine.total(ready.and(order.wanted().negate()));
        int spare = mine.total(ready.and(order.wanted())) - (amount - delivered);
        return besides + Math.max(0, spare) > 0;
    }

    /** One ready thing for herself from the kitchen: something other than what she brings, if there is any. */
    private void takeHerPortion(Container container) {
        Predicate<ItemStack> other = ready.and(order.wanted().negate());
        Predicate<ItemStack> portion = FoodTransfer.has(container, other) ? other : ready;
        FoodTransfer.moveUpTo(container, npc.inventory(), npc.inventory().getContainerSize(), 1, portion);
    }

    private BlockPos currentTarget() {
        return containerTargets.get(containerProgress.currentIndex().orElseThrow());
    }

    private void skipCurrentContainer(boolean pathFailed) {
        closeContainer();
        if (pathFailed) {
            failedContainerPath = true;
        }
        containerProgress.pathFailed();
        // Walking again from here, so the "no progress" clock starts fresh, and the old target is
        // dropped before the walking behaviour has a chance to resume it.
        navigator.stop();
        navigator.resetProgress(originLevel.getGameTime());
        finishIfContainersExhausted();
    }

    /** Every container seen: back with what she found, or why there is nothing. */
    private void finishIfContainersExhausted() {
        if (containerProgress.phase() != ContainerSearchProgress.Phase.EXHAUSTED) {
            return;
        }
        if (held() > 0) {
            containerProgress.carryWhatWasFound();
        } else {
            finish(containerExhaustionResult());
        }
    }

    private SkillResultCode containerExhaustionResult() {
        if (reachedContainer) {
            return order.noneThere();
        }
        return failedContainerPath ? SkillResultCode.NO_PATH : SkillResultCode.NO_CONTAINER;
    }

    private void closeContainer() {
        if (openedContainerPosition != null) {
            ContainerInteractionEffects.end(originLevel, openedContainerPosition);
            openedContainerPosition = null;
        }
    }

    @Override
    public void cancel() {
        if (!finished) {
            finish(SkillResultCode.INTERRUPTED);
        }
    }

    private void finish(SkillResultCode result) {
        finish(result, 0);
    }

    /** @param brought how many she handed over, for a fetch that succeeded */
    private void finish(SkillResultCode result, int brought) {
        this.result = result;
        meal.end();
        seat.stand();
        closeContainer();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, skill, result, brought));
    }

}
