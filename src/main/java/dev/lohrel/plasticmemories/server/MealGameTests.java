package dev.lohrel.plasticmemories.server;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Meal times (ADR 033 §2.1, §2.2, §2.7), run to their end: she cooks for two and eats hers beside the
 * player; food named is brought and she eats beside them; with no way to cook, ready food for both. The
 * clock is not set here (the tests share one world): each starts what the meal would start.
 */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MealGameTests {
    private static final BlockPos NPC = GameTestWorld.NPC;
    private static final BlockPos CHEST = NPC.east(3);
    private static final int LANDING_TICKS = 10;
    private static final int ENDS_BY_TICKS = 20 * 60;

    private MealGameTests() {
    }

    /** Two beef cooked: one for the player, one she eats beside them, full or not. */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void cookedForTwoSheEatsHers(GameTestHelper helper) {
        Scene scene = scene(helper);
        helper.setBlock(NPC.west(2), Blocks.FURNACE);
        scene.npc().inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        scene.npc().inventory().setItem(1, new ItemStack(Items.COAL, 1));
        run(helper, () -> CookTask.start(scene.player(), scene.handle(), 1L, SkillId.GIVE_FOOD, true), task -> {
            CookTask cooking = (CookTask) task;
            helper.assertTrue(cooking.result() == SkillResultCode.SUCCESS, "ended with " + cooking.result());
            helper.assertTrue(GameTestWorld.given(scene.player(), Items.COOKED_BEEF) == 1, "the player did not get one");
            helper.assertTrue(cooking.delivered() == 1, "handed over " + cooking.delivered());
            helper.assertTrue(scene.npc().inventory().countItem(Items.COOKED_BEEF) == 0, "she did not eat hers");
        });
    }

    /** Only one came out of the furnace: it is the player's. */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void oneCookedIsThePlayers(GameTestHelper helper) {
        Scene scene = scene(helper);
        helper.setBlock(NPC.west(2), Blocks.FURNACE);
        scene.npc().inventory().setItem(0, new ItemStack(Items.BEEF, 1));
        scene.npc().inventory().setItem(1, new ItemStack(Items.COAL, 1));
        run(helper, () -> CookTask.start(scene.player(), scene.handle(), 1L, SkillId.COOK, true), task -> {
            helper.assertTrue(((CookTask) task).result() == SkillResultCode.SUCCESS, "ended with " + ((CookTask) task).result());
            helper.assertTrue(GameTestWorld.given(scene.player(), Items.COOKED_BEEF) == 1, "the player did not get it");
        });
    }

    /** Apples named at lunch: two for the player, and she eats bread of her own from the kitchen. */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void namedFoodIsBroughtAndSheEatsBeside(GameTestHelper helper) {
        Scene scene = scene(helper);
        kitchen(helper, scene, new ItemStack(Items.APPLE, 5), new ItemStack(Items.BREAD, 3), new ItemStack(Items.BEEF, 4));
        run(helper, () -> GiveFoodTask.bringAndShare(scene.player(), scene.handle(), 1L, SkillId.GIVE_FOOD,
                "minecraft:apple 2"), task -> {
            GiveFoodTask bringing = (GiveFoodTask) task;
            helper.assertTrue(bringing.result() == SkillResultCode.SUCCESS, "ended with " + bringing.result());
            helper.assertTrue(GameTestWorld.given(scene.player(), Items.APPLE) == 2, "the player did not get two apples");
            ChestBlockEntity chest = (ChestBlockEntity) helper.getBlockEntity(CHEST);
            helper.assertTrue(chest.countItem(Items.BREAD) == 2, "she took no bread for herself");
            helper.assertTrue(scene.npc().inventory().countItem(Items.BREAD) == 0, "she did not eat her bread");
            helper.assertTrue(chest.countItem(Items.BEEF) == 4, "she took raw beef");
        });
    }

    /** Lunch, nothing to cook with: ready food for the player, and she eats beside them. */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void noWayToCookIsReadyFoodTogether(GameTestHelper helper) {
        Scene scene = scene(helper);
        kitchen(helper, scene, new ItemStack(Items.BREAD, 3), new ItemStack(Items.BEEF, 4));
        run(helper, () -> {
            TaskStartResult start = ServerSkillTasks.cookTogether(scene.player(), scene.handle(), SkillId.GIVE_FOOD, 1L);
            helper.assertTrue(start.started() && start.task() instanceof GiveFoodTask giving
                    && giving.purpose() == GiveFoodTask.Purpose.BRING_AND_SHARE, "not ready food together: " + start.failure());
            helper.assertTrue(start.meal().notCooked().equals(java.util.Optional.of(SkillResultCode.NO_FURNACE)),
                    "why she could not cook is not told: " + start.meal());
            return start;
        }, task -> {
            helper.assertTrue(((GiveFoodTask) task).result() == SkillResultCode.SUCCESS, "ended with " + ((GiveFoodTask) task).result());
            helper.assertTrue(GameTestWorld.given(scene.player(), Items.BREAD) == 1, "the player did not get bread");
            ChestBlockEntity chest = (ChestBlockEntity) helper.getBlockEntity(CHEST);
            helper.assertTrue(chest.countItem(Items.BREAD) == 1 && scene.npc().inventory().countItem(Items.BREAD) == 0,
                    "she did not take and eat bread of her own");
        });
    }

    /** Eating together with a slab near the player: she eats sitting on it (ADR 035 §2.3). */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void eatingTogetherSheSitsOnASeat(GameTestHelper helper) {
        Scene scene = scene(helper);
        BlockPos slab = NPC.south(3).east(2);
        helper.setBlock(slab, Blocks.OAK_SLAB);
        scene.npc().inventory().setItem(0, new ItemStack(Items.BREAD, 2));
        seatedToEat(helper, scene, slab, () -> GiveFoodTask.start(scene.player(), scene.handle(), 1L,
                GiveFoodTask.Purpose.SHARE));
    }

    /** Food named at a meal, a slab near the player: she brings it and eats hers sitting on the slab. */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void atAMealSheEatsSittingOnASeat(GameTestHelper helper) {
        Scene scene = scene(helper);
        BlockPos slab = NPC.south(3).west(2);
        helper.setBlock(slab, Blocks.OAK_SLAB);
        kitchen(helper, scene, new ItemStack(Items.APPLE, 5), new ItemStack(Items.BREAD, 3));
        seatedToEat(helper, scene, slab, () -> GiveFoodTask.bringAndShare(scene.player(), scene.handle(), 1L,
                SkillId.GIVE_FOOD, "minecraft:apple 2"));
    }

    /** Starts the task and ticks it until she is eating: she must be on the slab, half a block up. */
    private static void seatedToEat(GameTestHelper helper, Scene scene, BlockPos slab,
                                    java.util.function.Supplier<TaskStartResult> start) {
        NpcTask[] task = new NpcTask[1];
        boolean[] done = new boolean[1];
        helper.onEachTick(() -> {
            int tick = (int) helper.getTick();
            if (tick < LANDING_TICKS || done[0]) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult started = start.get();
                helper.assertTrue(started.started(), "did not start: " + started.failure());
                task[0] = started.task();
                return;
            }
            boolean over = task[0].tick();
            GiveFoodTask giving = (GiveFoodTask) task[0];
            if (giving.sitting().seated()) {
                done[0] = true;
                helper.assertTrue(giving.sitting().chosen().map(seat -> seat.block().equals(helper.absolutePos(slab)))
                        .orElse(false), "not on the slab: " + giving.sitting().chosen());
                helper.runAfterDelay(3, () -> {
                    helper.assertTrue(Math.abs(scene.npc().getY() - (helper.absolutePos(slab).getY() + 0.5)) < 0.15,
                            "not up on the slab: " + scene.npc().getY());
                    task[0].abortQuietly();
                    helper.succeed();
                });
            } else if (over) {
                helper.fail("ended before she sat down: " + giving.result());
            }
        });
    }

    /** Asked to cook at lunch with nothing at all: she says why she could not cook, not that there is no food. */
    @GameTest(template = "empty")
    public static void nothingAtAllSaysWhyNot(GameTestHelper helper) {
        Scene scene = scene(helper);
        kitchen(helper, scene, new ItemStack(Items.STICK));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult cook = ServerSkillTasks.cookTogether(scene.player(), scene.handle(), SkillId.COOK, 1L);
            helper.assertTrue(!cook.started() && cook.failure() != SkillResultCode.NO_FOOD, "cook: " + cook.failure());
            TaskStartResult food = ServerSkillTasks.cookTogether(scene.player(), scene.handle(), SkillId.GIVE_FOOD, 2L);
            helper.assertTrue(food.failure() == SkillResultCode.NO_FOOD, "food: " + food.failure());
            helper.succeed();
        });
    }

    private record Scene(PlasticNpc npc, PlasticNpcHandle handle, ServerPlayer player) {
    }

    private static Scene scene(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "meal-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(3)));
        player.moveTo(at.x, at.y, at.z);
        return new Scene(npc, new PlasticNpcHandle(npc), player);
    }

    private static void kitchen(GameTestHelper helper, Scene scene, ItemStack... inChest) {
        helper.setBlock(CHEST, Blocks.CHEST);
        ChestBlockEntity chest = (ChestBlockEntity) helper.getBlockEntity(CHEST);
        for (int slot = 0; slot < inChest.length; slot++) {
            chest.setItem(slot, inChest[slot]);
        }
        GameTestWorld.home(helper, scene.npc(), scene.player(), HomeArea.KITCHEN, CHEST.west(), CHEST.east());
    }

    /** Starts the task after landing and ticks it to its end, then hands it to the check. */
    private static void run(GameTestHelper helper, java.util.function.Supplier<TaskStartResult> start,
                            Consumer<NpcTask> check) {
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            int tick = (int) helper.getTick();
            if (tick < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult started = start.get();
                helper.assertTrue(started.started(), "did not start: " + started.failure());
                task[0] = started.task();
                return;
            }
            if (task[0].tick()) {
                check.accept(task[0]);
                helper.succeed();
            } else if (tick > ENDS_BY_TICKS) {
                helper.fail("still going after " + tick + " ticks");
            }
        });
    }
}
