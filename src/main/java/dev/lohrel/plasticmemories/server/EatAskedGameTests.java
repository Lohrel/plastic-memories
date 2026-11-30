package dev.lohrel.plasticmemories.server;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Asked to eat (ADR 036 §1.3, §1.4): raw food held out, raw food on her, nothing on her. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EatAskedGameTests {
    private static final BlockPos NPC = GameTestWorld.NPC;
    private static final int LANDING_TICKS = 10;
    private static final int ENDS_BY_TICKS = 20 * 60;

    private EatAskedGameTests() {
    }

    /** Raw beef held out, and she is not starving: she would rather not. */
    @GameTest(template = "empty")
    public static void rawFoodHeldOutIsRefused(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        PlasticNpc npc = hungry(helper, 10);
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF, 2));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.failure() == SkillResultCode.RAW_REFUSED,
                    "expected RAW_REFUSED, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** A golden apple held out is meant for her (play, 2026-11-30): she takes it, though she keeps her own. */
    @GameTest(template = "empty")
    public static void aGoldenAppleHeldOutIsTaken(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        PlasticNpc npc = hungry(helper, 10);
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE, 2));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.started() && start.task() instanceof EatTask, "not taken from the hand: "
                    + (start.started() ? start.task().getClass().getSimpleName() : start.failure()));
            helper.succeed();
        });
    }

    /** What would make her ill she never takes, starving or not. */
    @GameTest(template = "empty")
    public static void poisonHeldOutIsRefusedEvenStarving(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        PlasticNpc npc = hungry(helper, 0);
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SPIDER_EYE, 2));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.failure() == SkillResultCode.RAW_REFUSED,
                    "expected RAW_REFUSED, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** Starving, raw beef from the player's hand will do. */
    @GameTest(template = "empty")
    public static void starvingSheTakesRawFoodHeldOut(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        PlasticNpc npc = hungry(helper, 0);
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF, 2));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.started() && start.task() instanceof EatTask, "she refused: " + start.failure());
            helper.succeed();
        });
    }

    /** Starving with raw beef on her: she eats it as it is, no cooking. */
    @GameTest(template = "empty")
    public static void starvingSheEatsRawFoodOnHer(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        helper.setBlock(NPC.east(3), Blocks.FURNACE);
        PlasticNpc npc = hungry(helper, 0);
        npc.inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        npc.inventory().setItem(1, new ItemStack(Items.COAL, 2));
        ServerPlayer player = player(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.started() && start.task() instanceof EatTask, "not eaten as it is: "
                    + (start.started() ? start.task().getClass().getSimpleName() : start.failure()));
            helper.succeed();
        });
    }

    /** Only raw beef on her, not starving: she cooks it for herself and eats it, and the player gets nothing. */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void onlyRawFoodOnHerSheCooksForHerself(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        helper.setBlock(NPC.east(3), Blocks.FURNACE);
        PlasticNpc npc = hungry(helper, 10);
        npc.inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        npc.inventory().setItem(1, new ItemStack(Items.COAL, 1));
        ServerPlayer player = player(helper);
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            int tick = (int) helper.getTick();
            if (tick < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
                helper.assertTrue(start.started() && start.task() instanceof CookTask, "not cooking for herself: "
                        + (start.started() ? start.task().getClass().getSimpleName() : start.failure()));
                task[0] = start.task();
                return;
            }
            if (task[0].tick()) {
                helper.assertTrue(((CookTask) task[0]).result() == SkillResultCode.SUCCESS, "ended with "
                        + ((CookTask) task[0]).result());
                helper.assertTrue(npc.inventory().countItem(Items.BEEF) == 1, "she cooked more than one for herself");
                helper.assertTrue(npc.inventory().countItem(Items.COOKED_BEEF) == 0, "she did not eat what she cooked");
                helper.assertTrue(GameTestWorld.given(player, Items.COOKED_BEEF) == 0, "she handed it to the player");
                helper.assertTrue(npc.food().foodLevel() > 10, "she is no fuller: " + npc.food().foodLevel());
                npc.inventoryClosed();
                helper.succeed();
            } else if (tick > ENDS_BY_TICKS) {
                helper.fail("still going after " + tick + " ticks");
            }
        });
    }

    /** Raw beef on her and nowhere to cook it: she says why, rather than that there is no food. */
    @GameTest(template = "empty")
    public static void withNowhereToCookSheSaysWhy(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        PlasticNpc npc = hungry(helper, 10);
        npc.inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        npc.inventory().setItem(1, new ItemStack(Items.COAL, 1));
        ServerPlayer player = player(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.failure() == SkillResultCode.NO_FURNACE,
                    "expected NO_FURNACE, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** Nothing on her: she fetches bread from the kitchen for herself and eats it beside the player. */
    @GameTest(template = "empty")
    public static void nothingOnHerSheFetchesForHerself(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        BlockPos chest = NPC.west(4);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BREAD, 3));
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(1, new ItemStack(Items.BEEF, 3));
        PlasticNpc npc = hungry(helper, 10);
        ServerPlayer player = player(helper);
        GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, chest.west(), chest.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.started() && start.task() instanceof GiveFoodTask fetching
                    && fetching.purpose() == GiveFoodTask.Purpose.SHARE
                    && fetching.order().wanted().test(new ItemStack(Items.BREAD))
                    && !fetching.order().wanted().test(new ItemStack(Items.BEEF)), "not fetching bread for herself: "
                    + (start.started() ? start.task().getClass().getSimpleName() : start.failure()));
            npc.inventoryClosed();
            helper.succeed();
        });
    }

    /** At this food, with her idle habits held so only the asked-for meal feeds her. */
    private static PlasticNpc hungry(GameTestHelper helper, int food) {
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.food().set(food);
        npc.inventoryOpened();
        return npc;
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "eat-asked"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(2)));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
