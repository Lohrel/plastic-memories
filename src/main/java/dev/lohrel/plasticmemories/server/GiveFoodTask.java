package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side GIVE_FOOD skill: bring the requesting player some food they can eat now. Also
 * SHARE_MEAL, which fetches the same way but ends with the NPC sitting down by the player and
 * eating one plain meal of their own.
 *
 * <p>If the NPC already carries food it walks straight to the player. Otherwise it visits nearby
 * containers one by one (MOVING -> EXAMINING), takes food from the first one that has some
 * (CARRYING), then walks back and hands it over. Every tick re-checks that the player, NPC and
 * permissions are still valid, because anything can change while the task runs.
 */
final class GiveFoodTask implements NpcTask {
    private static final int MAX_DURATION_TICKS = 20 * 120; // Hard 2-minute cap for the whole task.
    private static final int TARGET_INTERACTION_TICKS = 60;
    static final int MAX_DELIVERY_QUANTITY = 4;
    private static final double DELIVERY_DISTANCE_SQUARED = 2.5 * 2.5;
    private static final double MOVEMENT_SPEED = 0.65;
    private static final int MEAL_TICKS = 20 * 8;

    enum Purpose {
        /** Hand the player food. */
        DELIVER,
        /** Sit with the player and eat. */
        SHARE
    }

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final List<BlockPos> containerTargets;
    /** Null when the NPC already had food, so there is no container search. */
    private final ContainerSearchProgress containerProgress;
    private final NpcNavigator navigator;
    private final Purpose purpose;
    private final NpcSeat seat;
    /** The food is only taken from the NPC when the meal is finished. */
    private final NpcMeal meal;
    private BlockPos openedContainerPosition;
    // These two pick the failure code when every container is used up: NO_FOOD beats NO_PATH beats NO_CONTAINER.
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
            Purpose purpose) {
        this.player = player;
        this.npc = npc;
        this.originLevel = originLevel;
        this.requestId = requestId;
        this.deadline = deadline;
        this.containerTargets = containerTargets;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.containerProgress = containerProgress;
        this.purpose = purpose;
        this.seat = new NpcSeat(npc.entity());
        this.meal = new NpcMeal(npc, originLevel);
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId, Purpose purpose) {
        ServerLevel originLevel = player.serverLevel();
        boolean npcHasFood = FoodTransfer.has(npc.inventory(), wanted(purpose));
        if (!npcHasFood && HomeContainers.homeOf(originLevel, npc.entity()).isEmpty()) {
            return TaskStartResult.failed(SkillResultCode.NO_HOME);
        }
        if (!npcHasFood && !HomeContainers.belongs(originLevel, npc.entity(), player)) {
            return TaskStartResult.failed(SkillResultCode.NOT_A_MEMBER);
        }
        // Food is looked for in her kitchen only (ADR 025).
        List<BlockPos> targets = npcHasFood
                ? List.of()
                : HomeContainers.containers(originLevel, npc.entity(), HomeArea.KITCHEN, player);
        GiveFoodStartPlanner.Result start = GiveFoodStartPlanner.resolve(npcHasFood, targets.size());
        if (start == GiveFoodStartPlanner.Result.NO_CONTAINER) {
            return TaskStartResult.failed(SkillResultCode.NO_CONTAINER);
        }
        // Looked for now, so the first answer can say there is none (ADR 014, 022), rather than her
        // setting off and finding out at the chest.
        if (!npcHasFood && targets.stream()
                .flatMap(position -> HomeContainers.open(originLevel, npc.entity(), position, player, HomeArea.KITCHEN).stream())
                .noneMatch(store -> FoodTransfer.has(store, wanted(purpose)))) {
            return TaskStartResult.failed(SkillResultCode.NO_FOOD);
        }
        ContainerSearchProgress progress = start == GiveFoodStartPlanner.Result.SEARCH_CONTAINERS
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
                purpose));
    }

    private static Predicate<ItemStack> wanted(Purpose purpose) {
        return purpose == Purpose.SHARE ? FoodTransfer.MEAL : FoodTransfer.FOOD;
    }

    private SkillId skill() {
        return purpose == Purpose.SHARE ? SkillId.SHARE_MEAL : SkillId.GIVE_FOOD;
    }

    /** Eating together is company: asked for something else, she puts the food down. */
    @Override
    public boolean yields() {
        return purpose == Purpose.SHARE;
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
            // Running out of time almost always means the NPC couldn't get somewhere.
            finish(SkillResultCode.NO_PATH);
            return true;
        }
        if (meal.eating()) {
            eat(gameTime);
        } else if (containerProgress == null
                || containerProgress.phase() == ContainerSearchProgress.Phase.CARRYING) {
            tickDelivery(gameTime);
        } else if (containerProgress.phase() == ContainerSearchProgress.Phase.MOVING) {
            tickMovingToContainer(gameTime);
        } else if (containerProgress.phase() == ContainerSearchProgress.Phase.EXAMINING) {
            tickExaminingContainer(gameTime);
        } else {
            finish(containerExhaustionResult());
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
            var resolved = HomeContainers.open(level, npc.entity(), target, player, HomeArea.KITCHEN);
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
        var liveContainer = HomeContainers.open(originLevel, npc.entity(), target, player, HomeArea.KITCHEN);
        if (liveContainer.isEmpty()) {
            containerProgress.inspected(false);
            finishIfContainersExhausted();
            return;
        }
        FoodTransfer.Result transfer = FoodTransfer.move(
                liveContainer.orElseThrow(),
                npc.inventory(),
                npc.inventory().getContainerSize(),
                purpose == Purpose.SHARE ? 1 : MAX_DELIVERY_QUANTITY,
                wanted(purpose));
        if (transfer.result() == FoodTransferPlan.Result.READY) {
            containerProgress.inspected(true);
            return;
        }
        if (transfer.result() == FoodTransferPlan.Result.INVENTORY_FULL) {
            finish(SkillResultCode.NPC_INVENTORY_FULL);
            return;
        }
        // No food here, try the next container.
        containerProgress.inspected(false);
        finishIfContainersExhausted();
    }

    private void tickDelivery(long gameTime) {
        npc.holdItem(NpcHands.first(npc.inventory(), wanted(purpose)));
        if (npc.entity().distanceToSqr(player) <= DELIVERY_DISTANCE_SQUARED) {
            if (purpose == Purpose.SHARE) {
                sitDownToEat(gameTime);
            } else {
                deliver();
            }
            return;
        }
        navigator.walkTo(player, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            finish(SkillResultCode.NO_PATH);
        }
    }

    /** Food that doesn't fit in the player's inventory stays with the NPC rather than being dropped. */
    private void deliver() {
        navigator.stop();
        FoodTransfer.Result transfer = FoodTransfer.moveFood(
                npc.inventory(), player.getInventory(), Inventory.INVENTORY_SIZE, MAX_DELIVERY_QUANTITY);
        // What vanilla's own /give does: the tick only pushes the menu the player has open, so an
        // item dropped into their inventory behind an open screen would not reach them.
        player.containerMenu.broadcastChanges();
        if (transfer.result() == FoodTransferPlan.Result.NO_FOOD) {
            finish(SkillResultCode.NO_FOOD);
        } else if (transfer.result() == FoodTransferPlan.Result.INVENTORY_FULL) {
            finish(SkillResultCode.INVENTORY_FULL);
        } else {
            finish(SkillResultCode.SUCCESS);
        }
    }

    private void sitDownToEat(long gameTime) {
        navigator.stop();
        int slot = firstMealSlot();
        if (slot < 0) {
            finish(SkillResultCode.NO_FOOD);
            return;
        }
        seat.sit(originLevel, npc.entity().getX(), npc.entity().getY(), npc.entity().getZ());
        meal.begin(npc.inventory().getItem(slot), gameTime, MEAL_TICKS);
    }

    private int firstMealSlot() {
        for (int slot = 0; slot < npc.inventory().getContainerSize(); slot++) {
            if (FoodTransfer.MEAL.test(npc.inventory().getItem(slot))) {
                return slot;
            }
        }
        return -1;
    }

    /** The food is only used up once it is eaten: interrupted half way, she still has it. */
    private void eat(long gameTime) {
        navigator.waitAt(player, gameTime);
        if (!meal.chew(gameTime)) {
            return;
        }
        if (FoodTransfer.takeOne(npc.inventory(), FoodTransfer.MEAL).isEmpty()) {
            // Taken off them mid-meal, by a hopper or another mod. Nothing was eaten, so say so.
            finish(SkillResultCode.NO_FOOD);
            return;
        }
        meal.burp();
        finish(SkillResultCode.SUCCESS);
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

    private void finishIfContainersExhausted() {
        if (containerProgress.phase() == ContainerSearchProgress.Phase.EXHAUSTED) {
            finish(containerExhaustionResult());
        }
    }

    private SkillResultCode containerExhaustionResult() {
        if (reachedContainer) {
            return SkillResultCode.NO_FOOD;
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
        meal.end();
        seat.stand();
        closeContainer();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, skill(), result));
    }

}
