package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.HeldFor;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side EAT skill: she eats something herself. What the player holds out comes first ("here,
 * eat this"), then what she carries; she does not go looking for food. Nothing is used up until she
 * has eaten it, and then only if it is still where it came from: the player may have put it away.
 */
final class EatTask implements NpcTask {
    private static final int MAX_DURATION_TICKS = 20 * 30;
    private static final int MEAL_TICKS = 20 * 4;
    /** Handed over at arm's length. */
    private static final double HANDING_DISTANCE_SQUARED = 2.5 * 2.5;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private final NpcMeal meal;
    /** The player held food out when asking, so she goes to them for it. */
    private final boolean offered;
    /** Whether what she is eating is from the player's hand, rather than her own. */
    private boolean fromHand;
    /** Whether it was handed to her for this meal: hers, so nothing she holds for them is used up. */
    private boolean handed;
    private boolean finished;

    private EatTask(ServerPlayer player, NpcHandle npc, long requestId, boolean offered) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.meal = new NpcMeal(npc, originLevel);
        this.offered = offered;
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        boolean offered = FoodTransfer.MEAL.test(player.getMainHandItem());
        // Her own food, or food she holds for this player; never food she holds for someone else.
        if (!offered && mayEat(player, npc).total(FoodTransfer.MEAL) <= 0) {
            return TaskStartResult.failed(SkillResultCode.NO_FOOD);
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
        if (offered && npc.entity().distanceToSqr(player) > HANDING_DISTANCE_SQUARED) {
            navigator.walkTo(player, gameTime);
            if (navigator.cannotReach() || navigator.stuck(gameTime)) {
                finish(SkillResultCode.NO_PATH);
            }
            return finished;
        }
        navigator.stop();
        // What the player holds out, if they still do: she takes one, and it is hers (in creative, as
        // when feeding an animal, theirs stays). No room for it in her pack, she eats it from their hand.
        ItemStack held = player.getMainHandItem();
        ItemStack food;
        fromHand = false;
        handed = false;
        if (offered && FoodTransfer.MEAL.test(held)) {
            food = held.copyWithCount(1);
            if (FoodTransfer.insertInto(npc.inventory(), food) == 1) {
                handed = true;
                if (!player.hasInfiniteMaterials()) {
                    held.shrink(1);
                }
            } else {
                fromHand = true;
                food = held;
            }
        } else {
            food = FoodTransfer.firstAllowed(npc.inventory(), FoodTransfer.MEAL, mayEat(player, npc));
        }
        if (food.isEmpty()) {
            finish(SkillResultCode.NO_FOOD);
            return true;
        }
        meal.begin(food, gameTime, MEAL_TICKS);
        return false;
    }

    private static HeldFor.Allowance mayEat(ServerPlayer player, NpcHandle npc) {
        return npc.heldFor().allowance(player.getUUID(), npc.inventory(), true);
    }

    /** Used up only now, from where it came; gone from there mid-meal, nothing was eaten. */
    private void swallow() {
        ItemStack swallowed;
        if (fromHand) {
            ItemStack held = player.getMainHandItem();
            boolean there = ItemStack.isSameItemSameComponents(held, meal.food());
            swallowed = there ? held.copyWithCount(1) : ItemStack.EMPTY;
            // As when a player feeds an animal: in creative, the food stays.
            if (there && !player.hasInfiniteMaterials()) {
                held.shrink(1);
            }
        } else {
            swallowed = FoodTransfer.takeOneAllowed(npc.inventory(),
                    stack -> ItemStack.isSameItemSameComponents(stack, meal.food()), mayEat(player, npc));
            if (!handed) {
                npc.heldFor().gave(player.getUUID(), swallowed);
            }
        }
        if (swallowed.isEmpty()) {
            finish(SkillResultCode.INTERRUPTED);
            return;
        }
        // Into her food bar, with what the food does (ADR 027 §1); an NPC without one only burps.
        if (!npc.eatNow(swallowed)) {
            meal.burp();
        }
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
            navigator.stop();
            finished = true;
        }
    }

    private void finish(SkillResultCode result) {
        meal.end();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.EAT, result));
    }
}
