package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import dev.lohrel.plasticmemories.home.HomesSavedData;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** FETCH_ITEM, and GIVE_FOOD for a named food (ADR 025), in a world, run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FetchGameTests {
    private static final int LANDING_TICKS = 10;
    /** Two chests, a few seconds at each, and the walk back. */
    private static final int TIMEOUT_TICKS = 20 * 30;

    private FetchGameTests() {
    }

    /** Twelve iron ingots asked for, twenty in storage: twelve brought, eight left. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void bringsTheCountAskedFromStorage(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3), new ItemStack(Items.IRON_INGOT, 20));
        fetch(helper, HomeArea.STORAGE, chest, SkillId.FETCH_ITEM, "minecraft:iron_ingot 12", (player, npc) -> {
            helper.assertTrue(count(player, Items.IRON_INGOT) == 12, "player has " + count(player, Items.IRON_INGOT));
            helper.assertTrue(count(chestAt(helper, chest)) == 8, "chest has " + count(chestAt(helper, chest)));
        }, 12);
    }

    /** Eight asked for, five in each of two chests: she goes on to the second for the rest. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void goesOnToTheNextChestForTheRest(GameTestHelper helper) {
        floor(helper);
        BlockPos first = chest(helper, NPC.west(3), new ItemStack(Items.TORCH, 5));
        chest(helper, NPC.west(3).north(3), new ItemStack(Items.TORCH, 5));
        fetch(helper, HomeArea.STORAGE, first.north(4), first.south(1), SkillId.FETCH_ITEM, "minecraft:torch 8",
                (player, npc) -> helper.assertTrue(count(player, Items.TORCH) == 8,
                        "player has " + count(player, Items.TORCH)), 8);
    }

    /** "There were only 3": the first answer already says how many she will bring, and she brings them. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void fewerThanAskedAreSaidAndBrought(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3), new ItemStack(Items.IRON_INGOT, 3));
        fetch(helper, HomeArea.STORAGE, chest, SkillId.FETCH_ITEM, "minecraft:iron_ingot 12",
                (player, npc) -> helper.assertTrue(count(player, Items.IRON_INGOT) == 3,
                        "player has " + count(player, Items.IRON_INGOT)), 3);
    }

    /** Six apples asked for, bread beside them in the kitchen: apples only. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void aNamedFoodIsTheOneBrought(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3), new ItemStack(Items.BREAD, 10), new ItemStack(Items.APPLE, 10));
        fetch(helper, HomeArea.KITCHEN, chest, SkillId.GIVE_FOOD, "minecraft:apple 6", (player, npc) -> {
            helper.assertTrue(count(player, Items.APPLE) == 6, "player has " + count(player, Items.APPLE) + " apples");
            helper.assertTrue(count(player, Items.BREAD) == 0, "bread was not asked for");
        }, 6);
    }

    /** Armour is kept in the bedroom (ADR 025): she looks for it there. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void armourIsFetchedFromTheBedroom(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3), new ItemStack(Items.IRON_CHESTPLATE));
        fetch(helper, HomeArea.BEDROOM, chest, SkillId.FETCH_ITEM, "minecraft:iron_chestplate 1",
                (player, npc) -> helper.assertTrue(count(player, Items.IRON_CHESTPLATE) == 1, "no chestplate"), 1);
    }

    /** Food is looked for in the kitchen only, even asked for as an item: apples in storage are not there. */
    @GameTest(template = "empty")
    public static void foodInStorageIsNotThere(GameTestHelper helper) {
        floor(helper);
        BlockPos storage = chest(helper, NPC.west(3), new ItemStack(Items.APPLE, 10));
        BlockPos kitchen = chest(helper, NPC.east(4));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer owner = player(helper, "fetch-test");
        Home home = GameTestWorld.home(helper, npc, owner, HomeArea.STORAGE, storage.west(), storage.east());
        HomesSavedData.get(helper.getLevel()).put(home.withArea(HomeArea.KITCHEN,
                HomeBox.of(helper.absolutePos(kitchen.north()), helper.absolutePos(kitchen.south()))));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(owner, new PlasticNpcHandle(npc), 1L, SkillId.FETCH_ITEM,
                    "minecraft:apple 4");
            helper.assertTrue(start.failure() == SkillResultCode.NO_ITEM,
                    "expected NO_ITEM, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** Nothing asked for is there (the client found none): the server says why, as for any fetch. */
    @GameTest(template = "empty")
    public static void nothingNamedIsNothingThere(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3), new ItemStack(Items.IRON_INGOT, 10));
        refused(helper, HomeArea.STORAGE, chest, null, SkillId.FETCH_ITEM, "", SkillResultCode.NO_ITEM);
    }

    @GameTest(template = "empty")
    public static void aStrangerGetsNothingFromHerStorage(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3), new ItemStack(Items.IRON_INGOT, 10));
        refused(helper, HomeArea.STORAGE, chest, player(helper, "stranger"), SkillId.FETCH_ITEM,
                "minecraft:iron_ingot 4", SkillResultCode.NOT_A_MEMBER);
    }

    /**
     * Diamonds she still carries from a member's fetch that was cut short are her home's: a stranger who
     * asks for them gets nothing.
     */
    @GameTest(template = "empty")
    public static void aStrangerGetsNothingSheCarriesForHerHome(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.DIAMOND, 64));
        GameTestWorld.home(helper, npc, player(helper, "fetch-test"), HomeArea.STORAGE, chest.west(), chest.east());
        ServerPlayer stranger = player(helper, "stranger");
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(stranger, new PlasticNpcHandle(npc), 1L, SkillId.FETCH_ITEM,
                    "minecraft:diamond 64");
            helper.assertTrue(start.failure() == SkillResultCode.NOT_A_MEMBER,
                    "expected NOT_A_MEMBER, got " + (start.started() ? "STARTED" : start.failure()));
            helper.assertTrue(npc.inventory().getItem(0).getCount() == 64, "the diamonds left her");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void withNoHomeThereIsNothingToFetch(GameTestHelper helper) {
        floor(helper);
        chest(helper, NPC.west(3), new ItemStack(Items.IRON_INGOT, 10));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = player(helper, "fetch-test");
        helper.runAfterDelay(LANDING_TICKS, () -> {
            for (String detail : new String[] {"minecraft:iron_ingot 4", ""}) {
                TaskStartResult start = GiveFoodTask.fetch(player, new PlasticNpcHandle(npc), 1L, SkillId.FETCH_ITEM, detail);
                helper.assertTrue(start.failure() == SkillResultCode.NO_HOME,
                        "'" + detail + "': expected NO_HOME, got " + (start.started() ? "STARTED" : start.failure()));
            }
            helper.succeed();
        });
    }

    private static void refused(GameTestHelper helper, HomeArea area, BlockPos chest, ServerPlayer asking,
                                SkillId skill, String detail, SkillResultCode expected) {
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer owner = player(helper, "fetch-test");
        GameTestWorld.home(helper, npc, owner, area, chest.west(), chest.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(asking == null ? owner : asking, new PlasticNpcHandle(npc), 1L,
                    skill, detail);
            helper.assertTrue(start.failure() == expected,
                    "expected " + expected + ", got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    private static void fetch(GameTestHelper helper, HomeArea area, BlockPos chest, SkillId skill, String detail,
                              java.util.function.BiConsumer<ServerPlayer, PlasticNpcHandle> check, int promised) {
        fetch(helper, area, chest.west(), chest.east(), skill, detail, check, promised);
    }

    /** Sets her home, asks, runs the task to its end, then checks; {@code promised} is the first answer's count. */
    private static void fetch(GameTestHelper helper, HomeArea area, BlockPos from, BlockPos to, SkillId skill,
                              String detail, java.util.function.BiConsumer<ServerPlayer, PlasticNpcHandle> check,
                              int promised) {
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ServerPlayer player = player(helper, "fetch-test");
        GameTestWorld.home(helper, entity, player, area, from, to);
        // Registered now: the test's timeline cannot take a new tick callback while it runs one.
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = GiveFoodTask.fetch(player, npc, 1L, skill, detail);
                helper.assertTrue(start.started(), "did not set off: " + start.failure());
                helper.assertTrue(start.amount() == promised, "promised " + start.amount() + ", expected " + promised);
                task[0] = start.task();
            } else if (task[0].tick()) {
                check.accept(player, npc);
                helper.succeed();
            }
        });
    }

    private static BlockPos chest(GameTestHelper helper, BlockPos at, ItemStack... contents) {
        helper.setBlock(at, Blocks.CHEST);
        ChestBlockEntity chest = (ChestBlockEntity) helper.getBlockEntity(at);
        for (int slot = 0; slot < contents.length; slot++) {
            chest.setItem(slot, contents[slot]);
        }
        return at;
    }

    private static ChestBlockEntity chestAt(GameTestHelper helper, BlockPos at) {
        return (ChestBlockEntity) helper.getBlockEntity(at);
    }

    private static int count(ChestBlockEntity chest) {
        int count = 0;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            count += chest.getItem(slot).getCount();
        }
        return count;
    }

    private static int count(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    /** A fake player of its own (tests run side by side), two blocks from her. */
    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(2)));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
