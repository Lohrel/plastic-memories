package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.HeldFor;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

/**
 * Server-side COOK skill: turn something raw into a meal at a furnace.
 *
 * <p>The NPC gathers raw food and fuel from its own pockets or nearby chests, carries them to a
 * furnace, loads it, waits for the game to smelt the food like anyone else's furnace would, and
 * brings the result back. Nothing here bends the rules: no fuel means no meal.
 *
 * <p>Fetching food that is already edible is {@link GiveFoodTask}'s job. If there is nothing raw to
 * be found, this says so rather than quietly handing over someone's bread.
 */
final class CookTask implements NpcTask {
    private static final Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    /** Three minutes: a furnace needs ten seconds an item, and the walking is on top of that. */
    private static final int MAX_DURATION_TICKS = 20 * 180;
    private static final int TARGET_INTERACTION_TICKS = 60;
    /** Two meals. More is a long wait at a furnace for a player standing there watching. */
    static final int MAX_MEALS = 2;
    /** Enough for the furnace to cook what it was given, with room for it to light first. */
    private static final int SMELTING_PATIENCE_TICKS = 20 * 45;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;
    private static final int FURNACE_INGREDIENT_SLOT = 0;
    private static final int FURNACE_FUEL_SLOT = 1;
    private static final int FURNACE_RESULT_SLOT = 2;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private final WalkToAsker toAsker;
    private final List<BlockPos> containerTargets;
    private final List<BlockPos> furnaceTargets;
    /** Null when the NPC already carried everything it needed. */
    private final ContainerSearchProgress gathering;
    private final Predicate<ItemStack> rawFood;
    private int furnaceIndex;
    private BlockPos openedContainerPosition;
    private long smeltingDeadline;
    private boolean loadedFurnace;
    /** What came out of the furnace. The NPC's own food is hers, including anything gifted to her. */
    private Item cookedMeal;
    private int cookedCount;
    private Phase phase;
    private SkillResultCode result;
    private boolean finished;
    /** What the player asked for: COOK, or food at a meal (ADR 033 §2.7), for the answer. */
    private final SkillId skill;
    /** A meal (ADR 033 §2.7): one portion is hers, eaten beside the player. */
    private final boolean sharing;
    /** Asked to eat with only raw food (ADR 036 §1.3): one portion, hers, eaten at the furnace. */
    private final boolean forHerself;
    /** How many she cooks: two, or one for herself. */
    private final int meals;
    private final NpcSeat seat;
    private final NpcMeal meal;
    /** Ready to eat as it is (ADR 033 §2.5): what she eats when only one portion came out. */
    private final Predicate<ItemStack> ready;
    /** How many she handed over before sitting down to eat. */
    private int delivered;
    /** Somewhere to sit and eat near the player, at a meal (ADR 035 §2.3): a seat, else the ground. */
    private final Sitting sitting;
    /** On her way to sit down with this to eat. */
    private ItemStack toEat = ItemStack.EMPTY;

    private enum Phase {
        GATHERING,
        WALKING_TO_FURNACE,
        SMELTING,
        DELIVERING,
        SEATING,
        EATING
    }

    private CookTask(ServerPlayer player, NpcHandle npc, ServerLevel originLevel, long requestId,
                     List<BlockPos> containerTargets, List<BlockPos> furnaceTargets,
                     ContainerSearchProgress gathering, SkillId skill, boolean sharing, boolean forHerself) {
        this.skill = skill;
        this.sharing = sharing;
        this.forHerself = forHerself;
        this.meals = forHerself ? 1 : MAX_MEALS;
        this.seat = new NpcSeat(npc.entity());
        this.meal = new NpcMeal(npc, originLevel);
        this.ready = Snacks.ready(originLevel);
        this.player = player;
        this.npc = npc;
        this.originLevel = originLevel;
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.toAsker = new WalkToAsker(npc.entity(), player, navigator);
        // Her own seat and walk: what finishes the task stands her up from it.
        this.sitting = new Sitting(npc.entity(), navigator, seat, originLevel, false, 2.5 * 2.5);
        this.containerTargets = containerTargets;
        this.furnaceTargets = furnaceTargets;
        this.gathering = gathering;
        this.rawFood = stack -> CookingRecipes.isRawFood(originLevel, stack);
        this.phase = gathering == null ? Phase.WALKING_TO_FURNACE : Phase.GATHERING;
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        return start(player, npc, requestId, SkillId.COOK, false);
    }

    /**
     * @param skill   what the player asked for, answered as that
     * @param sharing a meal (ADR 033 §2.7): of what she cooks, one portion is hers, eaten beside the player
     */
    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId, SkillId skill, boolean sharing) {
        return start(player, npc, requestId, skill, sharing, false);
    }

    /** Asked to eat with only raw food (ADR 036 §1.3): she cooks one for herself and eats it at the furnace. */
    static TaskStartResult forHerself(ServerPlayer player, NpcHandle npc, long requestId) {
        return start(player, npc, requestId, SkillId.EAT, false, true);
    }

    private static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId, SkillId skill,
                                         boolean sharing, boolean forHerself) {
        ServerLevel level = player.serverLevel();
        // She cooks in her kitchen, else at a furnace around her, from what she carries or what is kept
        // there (ADR 025, 027), at a furnace the asking player could use themselves.
        List<BlockPos> found = HomeContainers.furnaces(level, npc.entity(), HomeArea.KITCHEN);
        // Nearest first, until one she can use: the farther ones stay unasked, and are checked on arrival.
        List<HomeContainers.Reach> reached = new ArrayList<>();
        List<BlockPos> furnaces = new ArrayList<>();
        for (int index = 0; index < found.size(); index++) {
            HomeContainers.Reach reach = HomeContainers.furnace(level, npc.entity(), found.get(index), player,
                    HomeArea.KITCHEN);
            reached.add(reach);
            if (reach == HomeContainers.Reach.OPEN) {
                furnaces.addAll(found.subList(index, found.size()));
                break;
            }
        }
        if (furnaces.isEmpty()) {
            return TaskStartResult.failed(failure(reached, HomeContainers.unmarked(level, npc.entity(), HomeArea.KITCHEN)
                    .orElse(SkillResultCode.NO_FURNACE)));
        }
        Predicate<ItemStack> raw = stack -> CookingRecipes.isRawFood(level, stack);
        Predicate<ItemStack> fuel = stack -> CookingRecipes.isSensibleFuel(level, stack);
        // Only what she holds for this player or her own: never what she holds for someone else (ADR 027 §2).
        HeldFor.Allowance mayUse = npc.heldFor().allowance(player.getUUID(), npc.inventory(), true);
        boolean carriesRaw = mayUse.total(raw) > 0;
        boolean carriesFuel = mayUse.total(fuel) > 0;
        boolean carriesIngredients = carriesRaw && carriesFuel;
        List<BlockPos> candidates = carriesIngredients
                ? List.of()
                : HomeContainers.containersFor(level, npc.entity(), HomeArea.KITCHEN);
        // Looked at for now, so the first answer can say what is missing (ADR 014) rather than the task
        // finding out at the furnace, seconds after she said she was cooking. Only the containers she can
        // open are walked to; once raw food and fuel are both known of, the rest are kept unasked.
        List<BlockPos> containers = new ArrayList<>();
        List<HomeContainers.Reach> looked = new ArrayList<>();
        boolean rawThere = carriesRaw;
        boolean fuelThere = carriesFuel;
        for (int index = 0; index < candidates.size(); index++) {
            if (rawThere && fuelThere) {
                containers.addAll(candidates.subList(index, candidates.size()));
                break;
            }
            HomeContainers.Look look = HomeContainers.look(level, npc.entity(), candidates.get(index), player,
                    HomeArea.KITCHEN);
            looked.add(look.reach());
            if (look.container().isPresent()) {
                containers.add(candidates.get(index));
                rawThere |= FoodTransfer.has(look.container().get(), raw);
                fuelThere |= FoodTransfer.has(look.container().get(), fuel);
            }
        }
        if (!carriesIngredients && containers.isEmpty()) {
            // Holding raw food with nothing to burn is a fuel problem, not a food one.
            return TaskStartResult.failed(failure(looked,
                    carriesRaw ? SkillResultCode.NO_FUEL : SkillResultCode.NOTHING_TO_COOK));
        }
        if (!rawThere) {
            return TaskStartResult.failed(SkillResultCode.NOTHING_TO_COOK);
        }
        // The task gathers fuel to carry even to a lit furnace, so the check asks the same of it.
        if (!fuelThere) {
            return TaskStartResult.failed(SkillResultCode.NO_FUEL);
        }
        ContainerSearchProgress gathering = carriesIngredients
                ? null
                : new ContainerSearchProgress(containers.size(), TARGET_INTERACTION_TICKS);
        return TaskStartResult.started(
                new CookTask(player, npc, level, requestId, containers, furnaces, gathering, skill, sharing,
                        forHerself));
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
            // Out of time while waiting with the meal is still "couldn't reach you", and she still has it.
            // Out of time at the table: the player had theirs.
            finish(phase == Phase.EATING ? SkillResultCode.SUCCESS
                    : phase == Phase.DELIVERING ? SkillResultCode.ASKER_OUT_OF_REACH : SkillResultCode.NO_PATH,
                    delivered);
            return true;
        }
        switch (phase) {
            case GATHERING -> tickGathering(gameTime);
            case WALKING_TO_FURNACE -> tickWalkingToFurnace(gameTime);
            case SMELTING -> tickSmelting(gameTime);
            case DELIVERING -> tickDelivery(gameTime);
            case SEATING -> {
                if (sitting.sitDown(player, gameTime)) {
                    meal.begin(toEat, gameTime, GiveFoodTask.MEAL_TICKS);
                    phase = Phase.EATING;
                }
            }
            case EATING -> tickEating(gameTime);
        }
        return finished;
    }

    private void tickGathering(long gameTime) {
        switch (gathering.phase()) {
            case MOVING -> tickMovingToContainer(gameTime);
            case EXAMINING -> tickExaminingContainer(gameTime);
            // Every chest visited and still short of something.
            case EXHAUSTED -> finish(carriesRawFood() ? SkillResultCode.NO_FUEL : SkillResultCode.NOTHING_TO_COOK);
            case CARRYING -> startWalkingToFurnace(gameTime);
        }
    }

    private void tickMovingToContainer(long gameTime) {
        BlockPos target = containerTargets.get(gathering.currentIndex().orElseThrow());
        lookAt(target);
        if (ContainerInteractionRange.isWithinArrivalDistance(npc.entity().distanceToSqr(target.getCenter()))) {
            if (ContainerInteractionEffects.isOccupied(originLevel, target)) {
                navigator.stop();
                return;
            }
            if (HomeContainers.open(originLevel, npc.entity(), target, player, HomeArea.KITCHEN).isEmpty()) {
                skipContainer(gameTime);
                return;
            }
            navigator.stop();
            openedContainerPosition = target;
            ContainerInteractionEffects.begin(originLevel, target);
            npc.entity().swing(InteractionHand.MAIN_HAND);
            gathering.arrived(gameTime);
            return;
        }
        navigator.walkTo(target, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            skipContainer(gameTime);
        }
    }

    private void tickExaminingContainer(long gameTime) {
        BlockPos target = containerTargets.get(gathering.currentIndex().orElseThrow());
        navigator.waitAt(target, gameTime);
        if (!ContainerInteractionRange.isWithinRetentionDistance(npc.entity().distanceToSqr(target.getCenter()))) {
            closeContainer();
            gathering.interactionInterrupted();
            return;
        }
        NpcGestures.working(npc.entity(), gameTime);
        ContainerInteractionEffects.maintain(originLevel, target);
        if (!gathering.readyToInspect(gameTime)) {
            return;
        }
        closeContainer();
        var container = HomeContainers.open(originLevel, npc.entity(), target, player, HomeArea.KITCHEN);
        if (container.isEmpty()) {
            gathering.inspected(false);
            return;
        }
        int slots = npc.inventory().getContainerSize();
        // What she takes she holds for this player, until it goes in the furnace or the meal is theirs.
        if (!carriesRawFood()) {
            FoodTransfer.move(container.orElseThrow(), npc.inventory(), slots, meals, rawFood, this::took);
        }
        if (!carriesFuel()) {
            FoodTransfer.move(container.orElseThrow(), npc.inventory(), slots, meals, this::isFuel, this::took);
        }
        gathering.inspected(carriesRawFood() && carriesFuel());
    }

    private void skipContainer(long gameTime) {
        closeContainer();
        navigator.stop();
        navigator.resetProgress(gameTime);
        gathering.pathFailed();
    }

    private void startWalkingToFurnace(long gameTime) {
        navigator.stop();
        navigator.resetProgress(gameTime);
        phase = Phase.WALKING_TO_FURNACE;
    }

    private void tickWalkingToFurnace(long gameTime) {
        HeldFor.Allowance mayUse = mayUse();
        npc.hold(stack -> rawFood.test(stack) && mayUse.left(stack) > 0);
        if (furnaceIndex >= furnaceTargets.size()) {
            finish(SkillResultCode.NO_FURNACE);
            return;
        }
        BlockPos target = furnaceTargets.get(furnaceIndex);
        lookAt(target);
        if (ContainerInteractionRange.isWithinArrivalDistance(npc.entity().distanceToSqr(target.getCenter()))) {
            navigator.stop();
            if (furnaceAt(target) == null) {
                nextFurnace(gameTime);
                return;
            }
            npc.entity().swing(InteractionHand.MAIN_HAND);
            smeltingDeadline = gameTime + SMELTING_PATIENCE_TICKS;
            loadedFurnace = false;
            phase = Phase.SMELTING;
            return;
        }
        navigator.walkTo(target, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            nextFurnace(gameTime);
        }
    }

    private void nextFurnace(long gameTime) {
        furnaceIndex++;
        navigator.stop();
        navigator.resetProgress(gameTime);
    }

    private void tickSmelting(long gameTime) {
        BlockPos target = furnaceTargets.get(furnaceIndex);
        AbstractFurnaceBlockEntity furnace = furnaceAt(target);
        if (furnace == null || !ContainerInteractionRange.isWithinRetentionDistance(
                npc.entity().distanceToSqr(target.getCenter()))) {
            // Pushed away from the furnace, or it was broken: walk back and load it again.
            loadedFurnace = false;
            phase = Phase.WALKING_TO_FURNACE;
            navigator.resetProgress(gameTime);
            return;
        }
        // Watching the furnace, not wandering off and drifting back every few seconds.
        navigator.waitAt(target, gameTime);
        NpcGestures.working(npc.entity(), gameTime);
        if (!loadedFurnace) {
            loadFurnace(furnace);
            return;
        }
        if (collectMeal(furnace)) {
            if (forHerself) {
                // Hers, eaten where it was cooked.
                sitDownToEat(gameTime);
                return;
            }
            phase = Phase.DELIVERING;
            navigator.resetProgress(gameTime);
            return;
        }
        if (gameTime > smeltingDeadline) {
            // The furnace never got going. Whatever went in is left in it, as anyone would.
            finish(furnace.getItem(FURNACE_FUEL_SLOT).isEmpty() ? SkillResultCode.NO_FUEL
                    : SkillResultCode.INTERRUPTED);
        }
    }

    /** Puts the ingredients in and lets the furnace do the cooking, exactly as a player would. */
    private void loadFurnace(AbstractFurnaceBlockEntity furnace) {
        int slots = furnace.getContainerSize();
        FoodTransfer.Result ingredients = FoodTransfer.moveAllowed(
                npc.inventory(), new FurnaceSlot(furnace, FURNACE_INGREDIENT_SLOT), slots, meals, rawFood,
                mayUse(), this::used);
        if (ingredients.quantity() <= 0 && furnace.getItem(FURNACE_INGREDIENT_SLOT).isEmpty()) {
            finish(SkillResultCode.NOTHING_TO_COOK);
            return;
        }
        boolean needsFuel = !burning(furnace.getBlockPos()) && furnace.getItem(FURNACE_FUEL_SLOT).isEmpty();
        if (needsFuel) {
            FoodTransfer.Result fuel = FoodTransfer.moveAllowed(
                    npc.inventory(), new FurnaceSlot(furnace, FURNACE_FUEL_SLOT), slots, meals, this::isFuel,
                    mayUse(), this::used);
            if (fuel.quantity() <= 0) {
                finish(SkillResultCode.NO_FUEL);
                return;
            }
        }
        furnace.setChanged();
        loadedFurnace = true;
    }

    /** True once there is something cooked to take. */
    private boolean collectMeal(AbstractFurnaceBlockEntity furnace) {
        ItemStack cooked = furnace.getItem(FURNACE_RESULT_SLOT);
        if (cooked.isEmpty()) {
            return false;
        }
        // Wait for the rest unless the furnace has nothing left to cook.
        if (!furnace.getItem(FURNACE_INGREDIENT_SLOT).isEmpty()) {
            return false;
        }
        Item meal = cooked.getItem();
        FoodTransfer.Result taken = FoodTransfer.move(
                new FurnaceSlot(furnace, FURNACE_RESULT_SLOT), npc.inventory(),
                npc.inventory().getContainerSize(), meals, FoodTransfer.FOOD, this::took);
        if (taken.quantity() <= 0) {
            return false;
        }
        // As when a player takes from a furnace: the experience it kept for its cooking is hers, and spent.
        NpcHands.takeFurnaceExperience(npc, furnace);
        cookedMeal = meal;
        cookedCount = taken.quantity();
        return true;
    }

    private void tickDelivery(long gameTime) {
        if (cookedMeal != null) {
            npc.hold(stack -> stack.is(cookedMeal));
        }
        switch (toAsker.tick(gameTime)) {
            case ARRIVED -> deliver();
            case GAVE_UP -> finish(SkillResultCode.ASKER_OUT_OF_REACH);
            default -> {
            }
        }
    }

    private void deliver() {
        navigator.stop();
        if (cookedMeal == null) {
            finish(SkillResultCode.NO_FOOD);
            return;
        }
        // Only the meal she cooked for them (held for them since she took it out), tossed at their feet.
        // Everything else in her pockets is hers or someone else's, and handing over a player's own gift is
        // not delivery.
        // At a meal one portion is hers, unless only one came out: then it is theirs (ADR 033 §2.1).
        int forThem = sharing && cookedCount >= 2 ? cookedCount - 1 : cookedCount;
        NpcToss.Tossed handed = NpcToss.allowed(npc, player, forThem, stack -> stack.is(cookedMeal),
                npc.heldFor().allowance(player.getUUID(), npc.inventory(), false), this::used);
        LOGGER.debug("Plastic Memories: tossed {} x{} to {}", cookedMeal, handed.count(), player.getGameProfile().getName());
        if (handed.count() > 0 && sharing) {
            delivered = handed.count();
            sitDownToEat(originLevel.getGameTime());
            return;
        }
        finish(handed.count() > 0 ? SkillResultCode.SUCCESS
                : handed.full() ? SkillResultCode.INVENTORY_FULL : SkillResultCode.NO_FOOD, handed.count());
    }

    /** Her portion: what she cooked, else ready food of her own; with neither she only keeps them company. */
    private void sitDownToEat(long gameTime) {
        ItemStack food = FoodTransfer.firstAllowed(npc.inventory(), portion(), mayUse());
        if (food.isEmpty()) {
            finish(SkillResultCode.SUCCESS, delivered);
            return;
        }
        if (forHerself) {
            // Hers, eaten where she cooked it.
            seat.sit(originLevel, npc.entity().getX(), npc.entity().getY(), npc.entity().getZ());
            meal.begin(food, gameTime, GiveFoodTask.MEAL_TICKS);
            phase = Phase.EATING;
            return;
        }
        // At a meal: to a seat near the player, else the ground beside them (ADR 035 §2.3).
        toEat = food.copyWithCount(1);
        phase = Phase.SEATING;
    }

    /** Beside the player, even if she is not hungry: a meal is shared (ADR 033 §2.1). */
    private void tickEating(long gameTime) {
        if (forHerself) {
            navigator.stop();
        } else {
            sitting.hold(player);
        }
        if (!meal.chew(gameTime)) {
            return;
        }
        ItemStack eaten = FoodTransfer.takeOneAllowed(npc.inventory(), portion(), mayUse());
        if (eaten.isEmpty()) {
            // Taken off her mid-meal: nothing was eaten, but the player had theirs.
            finish(SkillResultCode.SUCCESS, delivered);
            return;
        }
        used(eaten);
        if (!npc.eatNow(eaten)) {
            meal.burp();
        }
        finish(SkillResultCode.SUCCESS, delivered);
    }

    private Predicate<ItemStack> portion() {
        return cookedMeal != null && mayUse().total(stack -> stack.is(cookedMeal)) > 0
                ? stack -> stack.is(cookedMeal) : ready;
    }

    /** Eating together is company: asked for something else, she puts the food down. */
    @Override
    public boolean yields() {
        return phase == Phase.EATING || phase == Phase.SEATING;
    }

    private boolean carriesRawFood() {
        return mayUse().total(rawFood) > 0;
    }

    private boolean carriesFuel() {
        return mayUse().total(this::isFuel) > 0;
    }

    private boolean isFuel(ItemStack stack) {
        return CookingRecipes.isSensibleFuel(originLevel, stack);
    }

    /** What she holds for this player, and her own: what she may cook with for them. */
    private HeldFor.Allowance mayUse() {
        return npc.heldFor().allowance(player.getUUID(), npc.inventory(), true);
    }

    private void took(ItemStack taken) {
        npc.heldFor().took(player.getUUID(), taken, npc.inventory());
    }

    private void used(ItemStack used) {
        npc.heldFor().gave(player.getUUID(), used);
    }

    /**
     * Why none of these could be used: none at all, none the asker may open (protected), or none open
     * now (something in the way). Places she does not look are as good as none.
     */
    private static SkillResultCode failure(List<HomeContainers.Reach> reached, SkillResultCode none) {
        if (reached.stream().noneMatch(reach -> reach != HomeContainers.Reach.ELSEWHERE)) {
            return none;
        }
        return reached.stream().anyMatch(reach -> reach == HomeContainers.Reach.BLOCKED)
                ? SkillResultCode.CONTAINERS_BLOCKED
                : SkillResultCode.CONTAINERS_PROTECTED;
    }

    /** A lit furnace is already burning something; adding fuel to it would be wasteful. */
    private boolean burning(BlockPos position) {
        net.minecraft.world.level.block.state.BlockState state = originLevel.getBlockState(position);
        return state.hasProperty(AbstractFurnaceBlock.LIT) && state.getValue(AbstractFurnaceBlock.LIT);
    }

    /** The furnace there, if it is still one she may use: where she looks, the asker's to open, checked each time. */
    private AbstractFurnaceBlockEntity furnaceAt(BlockPos position) {
        if (!HomeContainers.mayUseFurnace(originLevel, npc.entity(), position, player, HomeArea.KITCHEN)) {
            return null;
        }
        return VanillaContainerAccess.resolveFurnace(originLevel, position, player).orElse(null);
    }

    private void lookAt(BlockPos target) {
        npc.entity().getLookControl().setLookAt(
                target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
    }

    private boolean isStillValid() {
        return player.isAlive()
                && !player.hasDisconnected()
                && TaskLevelPolicy.remainsInOrigin(originLevel, player.serverLevel(), npc.entity().level())
                && npc.entity().isAlive()
                && !npc.entity().isRemoved()
                && TaskDistancePolicy.withinTaskRange(npc.entity().distanceToSqr(player));
    }

    private void closeContainer() {
        if (openedContainerPosition != null) {
            ContainerInteractionEffects.end(originLevel, openedContainerPosition);
            openedContainerPosition = null;
        }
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
            meal.end();
            seat.stand();
            closeContainer();
            navigator.stop();
            finished = true;
        }
    }

    /** How it ended, for the game tests; null while it runs or when it stopped without a word. */
    SkillResultCode result() {
        return result;
    }

    private void finish(SkillResultCode result) {
        finish(result, 0);
    }

    /** @param brought how many she handed over */
    private void finish(SkillResultCode result, int brought) {
        this.result = result;
        meal.end();
        seat.stand();
        closeContainer();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, skill, result, brought));
    }

    /** How many she handed over, for the game tests. */
    int delivered() {
        return delivered;
    }
}
