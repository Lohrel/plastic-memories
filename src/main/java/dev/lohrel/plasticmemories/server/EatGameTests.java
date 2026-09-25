package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import java.util.UUID;
import java.util.function.BiConsumer;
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

/** The EAT skill in a world, run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EatGameTests {
    private static final BlockPos NPC = GameTestWorld.NPC;
    private static final int LANDING_TICKS = 10;
    /** Walking over, eating, and time to spare. */
    private static final int TIMEOUT_TICKS = 20 * 15;

    private EatGameTests() {
    }

    /** "Here, eat this": she eats one of what the player holds out, and nothing of her own. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void eatsWhatThePlayerHoldsOut(GameTestHelper helper) {
        floor(helper);
        eat(helper, (npc, player) -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 2));
            npc.inventory().setItem(0, new ItemStack(Items.APPLE, 1));
        }, (npc, player) -> {
            helper.assertTrue(player.getMainHandItem().getCount() == 1, "the offered bread was not eaten");
            helper.assertTrue(npc.inventory().getItem(0).getCount() == 1, "she ate her own apple too");
        });
    }

    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void eatsHerOwnWhenNothingIsHeldOut(GameTestHelper helper) {
        floor(helper);
        eat(helper, (npc, player) -> npc.inventory().setItem(0, new ItemStack(Items.APPLE, 2)),
                (npc, player) -> helper.assertTrue(npc.inventory().getItem(0).getCount() == 1,
                        "she did not eat her apple"));
    }

    /** Nothing held out, nothing on her, no chest about: she has nowhere to get a meal, and says so. */
    @GameTest(template = "empty")
    public static void saysSoWhenThereIsNothingToEat(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.failure() == SkillResultCode.NO_CONTAINER,
                    "expected NO_CONTAINER, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /**
     * "Bring me food" with only empty chests about: the first answer says there is none (ADR 022),
     * rather than her setting off and finding out at the chest.
     */
    @GameTest(template = "empty")
    public static void fetchingFoodFromEmptyChestsSaysSoAtOnce(GameTestHelper helper) {
        floor(helper);
        helper.setBlock(NPC.east(3), Blocks.CHEST);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            for (GiveFoodTask.Purpose purpose : GiveFoodTask.Purpose.values()) {
                TaskStartResult start = GiveFoodTask.start(player, new PlasticNpcHandle(npc), 1L, purpose);
                helper.assertTrue(start.failure() == SkillResultCode.NO_FOOD,
                        purpose + ": expected NO_FOOD, got " + (start.started() ? "STARTED" : start.failure()));
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void fetchingFoodFromAChestWithBreadSetsOff(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BREAD, 3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.start(player, new PlasticNpcHandle(npc), 1L,
                    GiveFoodTask.Purpose.DELIVER);
            helper.assertTrue(start.started(), "did not set off: " + start.failure());
            helper.succeed();
        });
    }

    /** She eats with the player (ADR 023): her own food, she walks over, sits by them, and gets up after. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void sheEatsBesideThePlayer(GameTestHelper helper) {
        floor(helper);
        eat(helper, playerAt(helper, NPC.east(5)), (npc, player) -> npc.inventory().setItem(0, new ItemStack(Items.APPLE, 2)),
                (npc, player) -> {
                    helper.assertTrue(npc.inventory().getItem(0).getCount() == 1, "she did not eat her apple");
                    helper.assertTrue(npc.entity().distanceToSqr(player) < 3.0 * 3.0, "she ate away from the player");
                    helper.assertTrue(!npc.entity().isPassenger(), "she is still sitting");
                });
    }

    /** Nothing held out and nothing on her: she fetches a meal from the chest first. */
    @GameTest(template = "empty")
    public static void withNothingAtHandSheFetchesAMeal(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.west(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BREAD, 3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.started() && start.task() instanceof GiveFoodTask,
                    "she did not set off for the chest: " + (start.started() ? start.task() : start.failure()));
            helper.succeed();
        });
    }

    /** Sets the scene, asks her to eat, runs the task to its end, then checks. */
    private static void eat(GameTestHelper helper, BiConsumer<PlasticNpcHandle, ServerPlayer> setUp,
                            BiConsumer<PlasticNpcHandle, ServerPlayer> check) {
        eat(helper, playerBeside(helper), setUp, check);
    }

    private static void eat(GameTestHelper helper, ServerPlayer player, BiConsumer<PlasticNpcHandle, ServerPlayer> setUp,
                            BiConsumer<PlasticNpcHandle, ServerPlayer> check) {
        PlasticNpcHandle npc = new PlasticNpcHandle(helper.spawn(NpcEntities.NPC.get(), NPC));
        setUp.accept(npc, player);
        // Registered now: the test's timeline cannot take a new tick callback while it runs one.
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = EatTask.start(player, npc, 1L);
                helper.assertTrue(start.started(), "eating did not start: " + start.failure());
                task[0] = start.task();
            } else if (task[0].tick()) {
                check.accept(npc, player);
                helper.succeed();
            }
        });
    }

    /** A fake player of its own (tests run side by side), two blocks from her. */
    private static ServerPlayer playerBeside(GameTestHelper helper) {
        return playerAt(helper, NPC.east(2));
    }

    private static ServerPlayer playerAt(GameTestHelper helper, BlockPos position) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "eat-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(position));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
