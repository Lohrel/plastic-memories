package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.npc.NpcFood;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Her food bar, a player's (ADR 027 §1), in a world: run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HungerGameTests {
    private static final int LANDING_TICKS = 10;

    private HungerGameTests() {
    }

    /** What her hands do tires her, as a player's work tires them. */
    @GameTest(template = "empty", timeoutTicks = 20 * 5)
    public static void workTiresHer(GameTestHelper helper) {
        floor(helper);
        BlockPos log = NPC.east();
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventoryOpened();
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ServerPlayer player = player(helper, "tired-test");
        Digging[] digging = new Digging[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (digging[0] == null) {
                helper.setBlock(log, Blocks.OAK_LOG);
                digging[0] = new Digging(helper.absolutePos(log));
            }
            if (digging[0].tick(npc, player, ItemStack.EMPTY, drop -> { }, kept -> { }) == Digging.Step.BROKEN) {
                helper.assertTrue(entity.food().exhaustion() > 0.0f, "breaking a log did not tire her");
                entity.inventoryClosed();
                helper.succeed();
            }
        });
    }

    /** Well fed she heals, as a player does; she never did before she had a food bar. */
    @GameTest(template = "empty", timeoutTicks = 20 * 5)
    public static void fedSheHeals(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.setHealth(10.0f);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(entity.getHealth() > 10.0f, "health still " + entity.getHealth());
            helper.succeed();
        });
    }

    /** Starving hurts her as it hurts a player, every four seconds, as the difficulty allows. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void starvingHurtsHer(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-NpcFood.MAX_FOOD, 0.0f);
        Difficulty difficulty = helper.getLevel().getDifficulty();
        helper.runAfterDelay(90, () -> {
            if (difficulty == Difficulty.PEACEFUL) {
                helper.assertTrue(entity.food().foodLevel() > 0, "peaceful did not feed her");
            } else {
                helper.assertTrue(entity.getHealth() < entity.getMaxHealth(), "starving did not hurt her");
            }
            helper.succeed();
        });
    }

    /** Hungry and idle, she eats her own bread, as a player tops up. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void hungrySheEatsHerOwnFood(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-10, 0.0f);
        entity.inventory().setItem(12, new ItemStack(Items.BREAD, 3));
        helper.runAfterDelay(20 * 5, () -> {
            helper.assertTrue(entity.food().foodLevel() >= 15, "food still " + entity.food().foodLevel());
            helper.assertTrue(FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.BREAD)) == 2,
                    "she ate " + (3 - FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.BREAD))) + " bread");
            helper.succeed();
        });
    }

    /**
     * Food she holds for someone is theirs, and food that does more than feed (rotten flesh, a golden
     * apple) she keeps for when someone means her to eat it: hungry, she eats none of it.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void sheLeavesFoodThatIsNotHersToEat(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-10, 0.0f);
        ItemStack theirs = new ItemStack(Items.BREAD, 3);
        entity.inventory().setItem(0, theirs);
        entity.heldFor().took(UUID.randomUUID(), theirs, entity.inventory());
        entity.inventory().setItem(1, new ItemStack(Items.ROTTEN_FLESH, 2));
        entity.inventory().setItem(2, new ItemStack(Items.GOLDEN_APPLE));
        helper.runAfterDelay(20 * 5, () -> {
            helper.assertTrue(entity.food().foodLevel() == 10, "she ate: food " + entity.food().foodLevel());
            helper.assertTrue(entity.inventory().getItem(0).getCount() == 3 && entity.inventory().getItem(1).getCount() == 2
                    && entity.inventory().getItem(2).getCount() == 1, "something was eaten");
            helper.succeed();
        });
    }

    /** Hungry but not starving, raw beef waits: she would rather cook it (ADR 036 §1). */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void hungrySheLeavesRawFood(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-15, 0.0f);
        entity.inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        entity.inventory().setItem(1, new ItemStack(Items.COD, 2));
        helper.runAfterDelay(20 * 5, () -> {
            helper.assertTrue(entity.food().foodLevel() == 5, "she ate: food " + entity.food().foodLevel());
            helper.assertTrue(entity.inventory().getItem(0).getCount() == 2 && entity.inventory().getItem(1).getCount() == 2,
                    "she ate raw food");
            helper.succeed();
        });
    }

    /** Bread and raw beef, hungry: the bread. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void hungrySheEatsBreadOverRawBeef(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-10, 0.0f);
        entity.inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        entity.inventory().setItem(1, new ItemStack(Items.BREAD, 2));
        helper.runAfterDelay(20 * 5, () -> {
            helper.assertTrue(entity.inventory().getItem(0).getCount() == 2, "she ate raw beef");
            helper.assertTrue(entity.inventory().getItem(1).getCount() < 2, "she did not eat the bread");
            helper.succeed();
        });
    }

    /** Starving (food 0), raw beef will do (ADR 036 §1), and it is a moment she speaks up about (§2). */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void starvingSheEatsRawFood(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-NpcFood.MAX_FOOD, 0.0f);
        entity.inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        helper.runAfterDelay(20 * 4, () -> {
            helper.assertTrue(entity.inventory().getItem(0).getCount() < 2, "starving, she did not eat raw beef");
            helper.assertTrue(NpcMoments.last(entity.getUUID()).filter(moment -> moment.kind()
                    == dev.lohrel.plasticmemories.network.NpcMomentPayload.Kind.ATE_RAW_STARVING
                    && moment.item().getPath().equals("beef")).isPresent(), "no moment: " + NpcMoments.last(entity.getUUID()));
            helper.succeed();
        });
    }

    /** Bread, when hungry, is no moment to speak up about. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void breadIsNoMoment(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-NpcFood.MAX_FOOD, 0.0f);
        entity.inventory().setItem(0, new ItemStack(Items.BREAD, 2));
        helper.runAfterDelay(20 * 4, () -> {
            helper.assertTrue(entity.inventory().getItem(0).getCount() < 2, "she did not eat");
            helper.assertTrue(NpcMoments.last(entity.getUUID()).isEmpty(), "bread was a moment");
            helper.succeed();
        });
    }

    /** A stew leaves her its bowl, as it leaves a player theirs. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void aStewLeavesHerTheBowl(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-10, 0.0f);
        entity.inventory().setItem(20, new ItemStack(Items.MUSHROOM_STEW));
        helper.runAfterDelay(20 * 5, () -> {
            helper.assertTrue(FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.MUSHROOM_STEW)) == 0,
                    "the stew is uneaten");
            helper.assertTrue(FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.BOWL)) == 1, "no bowl");
            helper.assertTrue(entity.food().foodLevel() == 16, "food " + entity.food().foodLevel());
            helper.succeed();
        });
    }

    /** Food held out to her and eaten (the EAT skill) fills her food bar, as a player's meal does. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void whatSheIsGivenToEatFeedsHer(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-10, 0.0f);
        // The task is not registered here, so she would count as idle and eat it by herself: her habits
        // are held, as while her things are open, so only the EAT skill can feed her.
        entity.inventoryOpened();
        ServerPlayer player = player(helper, "fed-test");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COOKED_BEEF, 1));
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(entity), 1L);
                helper.assertTrue(start.started(), "eating did not start: " + start.failure());
                task[0] = start.task();
            } else if (task[0].tick()) {
                helper.assertTrue(entity.food().foodLevel() == 18, "food " + entity.food().foodLevel() + ", not 10 + 8");
                entity.inventoryClosed();
                helper.succeed();
            }
        });
    }

    /** Starving, as a player would, she eats what only makes her hungrier; never poison. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void starvingSheEatsWhatOnlyMakesHerHungrier(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-NpcFood.MAX_FOOD, 0.0f);
        entity.inventory().setItem(0, new ItemStack(Items.PUFFERFISH, 2));
        entity.inventory().setItem(1, new ItemStack(Items.ROTTEN_FLESH, 1));
        helper.runAfterDelay(20 * 4, () -> {
            helper.assertTrue(entity.inventory().getItem(1).isEmpty(), "she would rather starve than eat rotten flesh");
            helper.assertTrue(entity.inventory().getItem(0).getCount() == 2, "she ate a pufferfish");
            helper.succeed();
        });
    }

    /** A meal taken from under her (a command) ends it; she does not stand frozen, still eating nothing. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void aMealThatVanishesEndsIt(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(-10, 0.0f);
        entity.inventory().setItem(0, new ItemStack(Items.BREAD, 1));
        helper.runAfterDelay(LANDING_TICKS + 5, () -> {
            helper.assertTrue(entity.isUsingItem(), "she did not start eating");
            entity.inventory().getItem(entity.selectedSlot()).setCount(0);
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(!entity.isUsingItem(), "still eating a meal that is gone");
                helper.succeed();
            });
        });
    }

    /** A fake player of its own (tests run side by side), two blocks from her. */
    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(2)));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
