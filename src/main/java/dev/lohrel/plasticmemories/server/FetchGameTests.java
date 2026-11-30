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
            // Handed over as a player does (ADR 027 §1): at their feet, not into their pockets.
            helper.assertTrue(player.getInventory().countItem(Items.IRON_INGOT) == 0, "put straight into their pockets");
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

    /**
     * Food is looked for in the kitchen first, then the rest of the house (ADR 025, amended 2026-11-30),
     * even asked for as an item: apples in storage are found.
     */
    @GameTest(template = "empty")
    public static void foodInStorageIsFoundAfterTheKitchen(GameTestHelper helper) {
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
            helper.assertTrue(start.started() && start.amount() == 4,
                    "the apples in storage were not found: " + start.failure());
            helper.succeed();
        });
    }

    /**
     * Play, 2026-11-27: a home with no kitchen marked and no chest anywhere in it; she says the kitchen is
     * not marked, not that there is no chest. (With a chest elsewhere in the house she looks there.)
     */
    @GameTest(template = "empty")
    public static void aKitchenNotMarkedIsSaid(GameTestHelper helper) {
        floor(helper);
        BlockPos storage = NPC.west(3);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer owner = player(helper, "fetch-test");
        GameTestWorld.home(helper, npc, owner, HomeArea.STORAGE, storage.west(), storage.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(owner, new PlasticNpcHandle(npc), 1L, SkillId.GIVE_FOOD,
                    "minecraft:apple 3");
            helper.assertTrue(start.failure() == SkillResultCode.KITCHEN_NOT_MARKED,
                    "expected KITCHEN_NOT_MARKED, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** A kitchen marked where no chest stands, and none in the house: "no chest". */
    @GameTest(template = "empty")
    public static void aMarkedKitchenWithNoChestIsNoChest(GameTestHelper helper) {
        floor(helper);
        BlockPos storage = NPC.west(3);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer owner = player(helper, "fetch-test");
        Home home = GameTestWorld.home(helper, npc, owner, HomeArea.STORAGE, storage.west(), storage.east());
        HomesSavedData.get(helper.getLevel()).put(home.withArea(HomeArea.KITCHEN,
                HomeBox.of(helper.absolutePos(NPC.east(4)), helper.absolutePos(NPC.east(6).above(2)))));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(owner, new PlasticNpcHandle(npc), 1L, SkillId.GIVE_FOOD,
                    "minecraft:apple 3");
            helper.assertTrue(start.failure() == SkillResultCode.NO_CONTAINER,
                    "expected NO_CONTAINER, got " + (start.started() ? "STARTED" : start.failure()));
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

    /** Whether the chest may be opened is the server's (ADR 027 §2): a stranger who could open it is helped. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void aStrangerMayHaveHerFetchWhatTheyCouldOpen(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3), new ItemStack(Items.IRON_INGOT, 10));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        GameTestWorld.home(helper, npc, player(helper, "fetch-test"), HomeArea.STORAGE, chest.west(), chest.east());
        ServerPlayer stranger = player(helper, "stranger");
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(stranger, new PlasticNpcHandle(npc), 1L, SkillId.FETCH_ITEM,
                    "minecraft:iron_ingot 4");
            helper.assertTrue(start.started(), "did not set off: " + start.failure());
            helper.succeed();
        });
    }

    /**
     * Diamonds she still carries from a member's fetch that was cut short are her home's: she does not hand
     * them to a stranger, and with none in the chests there are none to bring.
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
            helper.assertTrue(start.failure() == SkillResultCode.NO_ITEM,
                    "expected NO_ITEM, got " + (start.started() ? "STARTED" : start.failure()));
            helper.assertTrue(npc.inventory().getItem(0).getCount() == 64, "the diamonds left her");
            helper.succeed();
        });
    }

    /**
     * What she carries is not part of a fetch, home or no home: diamonds she holds (perhaps fetched for
     * someone else from a chest the asker could not open) are not handed to whoever asks for diamonds.
     */
    @GameTest(template = "empty")
    public static void whatSheCarriesIsNotFetched(GameTestHelper helper) {
        floor(helper);
        chest(helper, NPC.west(3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.DIAMOND, 64));
        ServerPlayer anyone = player(helper, "fetch-test");
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(anyone, new PlasticNpcHandle(npc), 1L, SkillId.FETCH_ITEM,
                    "minecraft:diamond 4");
            helper.assertTrue(start.failure() == SkillResultCode.NO_ITEM,
                    "expected NO_ITEM, got " + (start.started() ? "STARTED" : start.failure()));
            helper.assertTrue(npc.inventory().getItem(0).getCount() == 64, "the diamonds left her");
            helper.succeed();
        });
    }

    /**
     * What she fetched for someone and could not hand over is theirs: given to them when they ask again,
     * without a trip to the chest, and to nobody else.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void whatSheFetchedForYouStaysYours(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3));
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer asker = player(helper, "fetch-test");
        ServerPlayer other = player(helper, "other");
        GameTestWorld.home(helper, entity, asker, HomeArea.STORAGE, chest.west(), chest.east());
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        entity.inventory().setItem(0, new ItemStack(Items.IRON_INGOT, 4));
        entity.heldFor().took(asker.getUUID(), new ItemStack(Items.IRON_INGOT, 4), entity.inventory());
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult refused = GiveFoodTask.fetch(other, npc, 1L, SkillId.FETCH_ITEM, "minecraft:iron_ingot 4");
                helper.assertTrue(refused.failure() == SkillResultCode.NO_ITEM,
                        "another player: expected NO_ITEM, got " + (refused.started() ? "STARTED" : refused.failure()));
                TaskStartResult start = GiveFoodTask.fetch(asker, npc, 2L, SkillId.FETCH_ITEM, "minecraft:iron_ingot 4");
                helper.assertTrue(start.started() && start.amount() == 4, "for them: " + start.failure() + " " + start.amount());
                task[0] = start.task();
            } else if (task[0].tick()) {
                helper.assertTrue(count(asker, Items.IRON_INGOT) == 4, "they have " + count(asker, Items.IRON_INGOT));
                helper.assertTrue(entity.heldFor().isEmpty(), "still held after handing over");
                helper.succeed();
            }
        });
    }

    /** What she holds for someone is saved with her. */
    @GameTest(template = "empty")
    public static void whatSheHoldsForSomeoneIsSaved(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        UUID asker = UUID.randomUUID();
        entity.inventory().setItem(0, new ItemStack(Items.IRON_INGOT, 4));
        entity.heldFor().took(asker, new ItemStack(Items.IRON_INGOT, 4), entity.inventory());

        net.minecraft.nbt.CompoundTag saved = entity.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        PlasticNpc loaded = NpcEntities.NPC.get().create(helper.getLevel());
        loaded.load(saved);

        helper.assertTrue(loaded.heldFor().allowance(asker, loaded.inventory(), false)
                        .total(stack -> true) == 4,
                "lost what she held for them");
        helper.succeed();
    }

    /** She hands over the pickaxe she fetched, never the one of her own she already carried. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT_TICKS)
    public static void sheHandsOverWhatSheFetchedNotHerOwn(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3), new ItemStack(Items.IRON_PICKAXE));
        ItemStack hers = new ItemStack(Items.IRON_PICKAXE);
        hers.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Hers"));
        fetch(helper, HomeArea.STORAGE, chest, SkillId.FETCH_ITEM, "minecraft:iron_pickaxe 1", (player, npc) -> {
            helper.assertTrue(count(player, Items.IRON_PICKAXE) == 1, "the player has " + count(player, Items.IRON_PICKAXE));
            helper.assertTrue(!player.getInventory().hasAnyMatching(stack -> stack.has(
                    net.minecraft.core.component.DataComponents.CUSTOM_NAME)), "her own pickaxe was handed over");
        }, 1, npc -> npc.inventory().setItem(0, hers));
    }

    /** A chest with a block on its lid cannot be opened: in the way, not protected, and she says so. */
    @GameTest(template = "empty")
    public static void aBlockedChestIsInTheWay(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = chest(helper, NPC.west(3), new ItemStack(Items.IRON_INGOT, 10));
        helper.setBlock(chest.above(), Blocks.STONE);
        refused(helper, HomeArea.STORAGE, chest, null, SkillId.FETCH_ITEM, "minecraft:iron_ingot 4",
                SkillResultCode.CONTAINERS_BLOCKED);
    }

    /** Play, 2026-11-27: 8 asked, 7 there; she says there are only 7, not that she will spare 7. */
    @GameTest(template = "empty")
    public static void fewerThereThanAskedIsSaidAsAllThereIs(GameTestHelper helper) {
        floor(helper);
        chest(helper, NPC.west(3), new ItemStack(Items.COPPER_INGOT, 7));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = player(helper, "fetch-test");
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(player, new PlasticNpcHandle(npc), 1L, SkillId.FETCH_ITEM,
                    "minecraft:copper_ingot 8");
            helper.assertTrue(start.started() && start.amount() == 7, "promised " + start.amount());
            helper.assertTrue(start.shortfall() == dev.lohrel.plasticmemories.network.Shortfall.ONLY_THERE,
                    "why fewer: " + start.shortfall());
            helper.succeed();
        });
    }

    /** With no home she looks in the chests around her; nothing named is nothing to bring. */
    @GameTest(template = "empty")
    public static void withNoHomeSheLooksAroundHer(GameTestHelper helper) {
        floor(helper);
        chest(helper, NPC.west(3), new ItemStack(Items.IRON_INGOT, 10));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = player(helper, "fetch-test");
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(player, new PlasticNpcHandle(npc), 1L, SkillId.FETCH_ITEM,
                    "minecraft:iron_ingot 4");
            helper.assertTrue(start.started(), "did not set off: " + start.failure());
            helper.assertTrue(start.amount() == 4, "promised " + start.amount());
            TaskStartResult nothing = GiveFoodTask.fetch(player, new PlasticNpcHandle(npc), 2L, SkillId.FETCH_ITEM, "");
            helper.assertTrue(nothing.failure() == SkillResultCode.NO_ITEM,
                    "expected NO_ITEM, got " + (nothing.started() ? "STARTED" : nothing.failure()));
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
        fetch(helper, area, chest.west(), chest.east(), skill, detail, check, promised, npc -> {
        });
    }

    private static void fetch(GameTestHelper helper, HomeArea area, BlockPos chest, SkillId skill, String detail,
                              java.util.function.BiConsumer<ServerPlayer, PlasticNpcHandle> check, int promised,
                              java.util.function.Consumer<PlasticNpc> setUp) {
        fetch(helper, area, chest.west(), chest.east(), skill, detail, check, promised, setUp);
    }

    /** Sets her home, asks, runs the task to its end, then checks; {@code promised} is the first answer's count. */
    private static void fetch(GameTestHelper helper, HomeArea area, BlockPos from, BlockPos to, SkillId skill,
                              String detail, java.util.function.BiConsumer<ServerPlayer, PlasticNpcHandle> check,
                              int promised) {
        fetch(helper, area, from, to, skill, detail, check, promised, npc -> {
        });
    }

    private static void fetch(GameTestHelper helper, HomeArea area, BlockPos from, BlockPos to, SkillId skill,
                              String detail, java.util.function.BiConsumer<ServerPlayer, PlasticNpcHandle> check,
                              int promised, java.util.function.Consumer<PlasticNpc> setUp) {
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        setUp.accept(entity);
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
        return GameTestWorld.given(player, item);
    }

    /** A fake player of its own (tests run side by side), two blocks from her. */
    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(2)));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
