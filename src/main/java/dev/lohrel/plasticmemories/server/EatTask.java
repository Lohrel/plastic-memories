package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side EAT skill (ADR 023): she eats, alone or with the player, sat down beside them. What the
 * player holds out comes first ("here, eat this"), then what she carries; with neither, she fetches a
 * meal from a chest first (GiveFoodTask). Nothing is used up until she has eaten it, and then only if
 * it is still where it came from: the player may have put it away.
 */
final class EatTask implements NpcTask {
    private static final int MAX_DURATION_TICKS = 20 * 30;
    private static final int MEAL_TICKS = 20 * 8;
    /** At arm's length: to take what is held out, or to eat beside the player. */
    private static final double HANDING_DISTANCE_SQUARED = 2.5 * 2.5;
    private static final double MOVEMENT_SPEED = 0.65;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private final NpcMeal meal;
    private final NpcSeat seat;
    /** The player held food out when asking, so she goes to them for it. */
    private final boolean offered;
    /** Whether what she is eating is from the player's hand, rather than her own. */
    private boolean fromHand;
    private boolean finished;

    private EatTask(ServerPlayer player, NpcHandle npc, long requestId, boolean offered) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.meal = new NpcMeal(npc, originLevel);
        this.seat = new NpcSeat(npc.entity());
        this.offered = offered;
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        boolean offered = FoodTransfer.MEAL.test(player.getMainHandItem());
        if (!offered && !FoodTransfer.has(npc.inventory(), FoodTransfer.MEAL)) {
            // Nothing at hand: a meal from a chest, eaten with the player.
            return GiveFoodTask.start(player, npc, requestId, GiveFoodTask.Purpose.SHARE);
        }
        return TaskStartResult.started(new EatTask(player, npc, requestId, offered));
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
        npc.entity().getLookControl().setLookAt(player, 30, 30);
        if (meal.eating()) {
            if (meal.chew(gameTime)) {
                swallow();
            }
            return finished;
        }
        if (gameTime > deadline) {
            // Never got to the player to take it: no way there.
            finish(SkillResultCode.NO_PATH);
            return true;
        }
        // Beside the player: to take what they hold out, or to eat with them.
        if (npc.entity().distanceToSqr(player) > HANDING_DISTANCE_SQUARED) {
            navigator.walkTo(player, gameTime);
            if (navigator.cannotReach() || navigator.stuck(gameTime)) {
                finish(SkillResultCode.NO_PATH);
            }
            return finished;
        }
        navigator.stop();
        // What the player holds out, if they still do; else her own.
        ItemStack held = player.getMainHandItem();
        fromHand = offered && FoodTransfer.MEAL.test(held);
        ItemStack food = fromHand ? held : NpcHands.first(npc.inventory(), FoodTransfer.MEAL);
        if (food.isEmpty()) {
            finish(SkillResultCode.NO_FOOD);
            return true;
        }
        seat.sit(originLevel, npc.entity().getX(), npc.entity().getY(), npc.entity().getZ());
        meal.begin(food, gameTime, MEAL_TICKS);
        return false;
    }

    /** Used up only now, from where it came; gone from there mid-meal, nothing was eaten. */
    private void swallow() {
        boolean eaten;
        if (fromHand) {
            ItemStack held = player.getMainHandItem();
            eaten = ItemStack.isSameItemSameComponents(held, meal.food());
            // As when a player feeds an animal: in creative, the food stays.
            if (eaten && !player.hasInfiniteMaterials()) {
                held.shrink(1);
            }
        } else {
            eaten = !FoodTransfer.takeOne(npc.inventory(),
                    stack -> ItemStack.isSameItemSameComponents(stack, meal.food())).isEmpty();
        }
        if (!eaten) {
            finish(SkillResultCode.INTERRUPTED);
            return;
        }
        meal.burp();
        finish(SkillResultCode.SUCCESS);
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

    /** A bite to eat is not a job: asked for something else, she stops. */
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
            meal.end();
            seat.stand();
            navigator.stop();
            finished = true;
        }
    }

    private void finish(SkillResultCode result) {
        meal.end();
        seat.stand();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.EAT, result));
    }
}
