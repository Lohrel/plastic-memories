package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomesSavedData;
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

    @GameTest(template = "empty")
    public static void saysSoWhenThereIsNothingToEat(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = EatTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.failure() == SkillResultCode.NO_FOOD, "expected NO_FOOD, got " + start.failure());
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
        GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, NPC.east(2), NPC.east(4));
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
        GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, chest.west(), chest.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.start(player, new PlasticNpcHandle(npc), 1L,
                    GiveFoodTask.Purpose.DELIVER);
            helper.assertTrue(start.started(), "did not set off: " + start.failure());
            helper.succeed();
        });
    }

    /** With no home she looks in the chests around her, as a player would (ADR 027 §2). */
    @GameTest(template = "empty")
    public static void withNoHomeSheLooksInTheChestsAroundHer(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BREAD, 3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.start(player, new PlasticNpcHandle(npc), 1L, GiveFoodTask.Purpose.DELIVER);
            helper.assertTrue(start.started(), "did not set off: " + start.failure());
            helper.succeed();
        });
    }

    /** Whether a chest may be opened is the server's (ADR 027 §2): a stranger who could open it may have her fetch. */
    @GameTest(template = "empty")
    public static void aStrangerMayHaveHerFetchWhatTheyCouldOpen(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BREAD, 3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer owner = playerBeside(helper);
        GameTestWorld.home(helper, npc, owner, HomeArea.KITCHEN, chest.west(), chest.east());
        ServerPlayer stranger = playerBeside(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.start(stranger, new PlasticNpcHandle(npc), 1L, GiveFoodTask.Purpose.DELIVER);
            helper.assertTrue(start.started(), "did not set off: " + start.failure());
            helper.succeed();
        });
    }

    /** A chest a protection mod keeps the asker out of is not opened, and she says it is protected, not empty. */
    @GameTest(template = "empty")
    public static void aChestTheAskerMayNotOpenIsProtected(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BREAD, 3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, chest.west(), chest.east());
        // What a claim mod does for someone else's claim: the right-click is refused in the player's name.
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock> claim =
                event -> {
                    if (event.getEntity() == player) {
                        event.setCanceled(true);
                    }
                };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(claim);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.start(player, new PlasticNpcHandle(npc), 1L, GiveFoodTask.Purpose.DELIVER);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(claim);
            helper.assertTrue(start.failure() == SkillResultCode.CONTAINERS_PROTECTED,
                    "expected CONTAINERS_PROTECTED, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** Food she holds for someone is theirs: another player asking for food gets none of it. */
    @GameTest(template = "empty")
    public static void foodSheHoldsForSomeoneIsTheirs(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer asker = playerBeside(helper);
        ServerPlayer other = playerBeside(helper);
        GameTestWorld.home(helper, npc, asker, HomeArea.KITCHEN, chest.west(), chest.east());
        npc.inventory().setItem(0, new ItemStack(Items.BREAD, 3));
        npc.heldFor().took(asker.getUUID(), new ItemStack(Items.BREAD, 3), npc.inventory());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult refused = GiveFoodTask.start(other, new PlasticNpcHandle(npc), 1L, GiveFoodTask.Purpose.DELIVER);
            helper.assertTrue(refused.failure() == SkillResultCode.NO_FOOD,
                    "another player: expected NO_FOOD, got " + (refused.started() ? "STARTED" : refused.failure()));
            TaskStartResult start = GiveFoodTask.start(asker, new PlasticNpcHandle(npc), 2L, GiveFoodTask.Purpose.DELIVER);
            // A snack (ADR 033 §2.4): bread is filling, so one.
            helper.assertTrue(start.started() && start.amount() == 1, "for them: " + start.failure() + " " + start.amount());
            helper.succeed();
        });
    }

    /** A chest with a block on its lid is in the way, not protected: she says which. */
    @GameTest(template = "empty")
    public static void aBlockedKitchenChestIsInTheWay(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BREAD, 3));
        helper.setBlock(chest.above(), Blocks.STONE);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, chest.west(), chest.east().above());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.start(player, new PlasticNpcHandle(npc), 1L, GiveFoodTask.Purpose.DELIVER);
            helper.assertTrue(start.failure() == SkillResultCode.CONTAINERS_BLOCKED,
                    "expected CONTAINERS_BLOCKED, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** A locked furnace is the game's own protection: she does not set off to cook at it. */
    @GameTest(template = "empty")
    public static void aLockedFurnaceIsProtected(GameTestHelper helper) {
        floor(helper);
        BlockPos furnace = NPC.east(3);
        helper.setBlock(furnace, Blocks.FURNACE);
        var entity = helper.getBlockEntity(furnace);
        var tag = entity.saveWithoutMetadata(helper.getLevel().registryAccess());
        tag.putString("Lock", "a key nobody here has");
        entity.loadWithComponents(tag, helper.getLevel().registryAccess());
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        npc.inventory().setItem(1, new ItemStack(Items.COAL, 2));
        ServerPlayer player = playerBeside(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = CookTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.failure() == SkillResultCode.CONTAINERS_PROTECTED,
                    "expected CONTAINERS_PROTECTED, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** A deleted home is no home: her id for it points nowhere, and she looks around her instead. */
    @GameTest(template = "empty")
    public static void aDeletedHomeIsNoHome(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BREAD, 3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        Home home = GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, chest.west(), chest.east());
        HomesSavedData.get(helper.getLevel()).remove(home.id());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.start(player, new PlasticNpcHandle(npc), 1L, GiveFoodTask.Purpose.DELIVER);
            helper.assertTrue(start.started(), "did not set off: " + start.failure());
            helper.succeed();
        });
    }

    /**
     * A home with no kitchen marked and no furnace in it: she says the kitchen is not marked, not that there
     * is no furnace. (A furnace elsewhere in the house she would use.)
     */
    @GameTest(template = "empty")
    public static void aKitchenNotMarkedIsSaidWhenCooking(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.west(3);
        helper.setBlock(chest, Blocks.CHEST);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        npc.inventory().setItem(1, new ItemStack(Items.COAL, 2));
        ServerPlayer player = playerBeside(helper);
        GameTestWorld.home(helper, npc, player, HomeArea.STORAGE, chest.west(), chest.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = CookTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.failure() == SkillResultCode.KITCHEN_NOT_MARKED,
                    "expected KITCHEN_NOT_MARKED, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** With no home she cooks at a furnace near her, if the asker could use it. */
    @GameTest(template = "empty")
    public static void withNoHomeSheCooksAtAFurnaceNearHer(GameTestHelper helper) {
        floor(helper);
        helper.setBlock(NPC.east(3), Blocks.FURNACE);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.BEEF, 2));
        npc.inventory().setItem(1, new ItemStack(Items.COAL, 2));
        ServerPlayer player = playerBeside(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = CookTask.start(player, new PlasticNpcHandle(npc), 1L);
            helper.assertTrue(start.started(), "did not set off: " + start.failure());
            helper.succeed();
        });
    }

    /** Sets the scene, asks her to eat, runs the task to its end, then checks. */
    private static void eat(GameTestHelper helper, BiConsumer<PlasticNpcHandle, ServerPlayer> setUp,
                            BiConsumer<PlasticNpcHandle, ServerPlayer> check) {
        PlasticNpcHandle npc = new PlasticNpcHandle(helper.spawn(NpcEntities.NPC.get(), NPC));
        ServerPlayer player = playerBeside(helper);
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
    /** "Bring me food" with raw beef and bread in the kitchen: bread, one, as it is filling (ADR 033 §2). */
    @GameTest(template = "empty")
    public static void aSnackIsNeverRaw(GameTestHelper helper) {
        snack(helper, "", new ItemStack[] {new ItemStack(Items.BEEF, 5), new ItemStack(Items.BREAD, 3)},
                (start, order) -> {
                    helper.assertTrue(start.started() && start.amount() == 1, "expected one: " + start.failure()
                            + " " + start.amount());
                    helper.assertTrue(order.wanted().test(new ItemStack(Items.BREAD)), "not the bread");
                    helper.assertTrue(!order.wanted().test(new ItemStack(Items.BEEF)), "raw beef would do");
                });
    }

    /** Light things come two at a time, and a light one is chosen over a filling one. */
    @GameTest(template = "empty")
    public static void aLightSnackComesInTwos(GameTestHelper helper) {
        snack(helper, "", new ItemStack[] {new ItemStack(Items.BREAD, 3), new ItemStack(Items.APPLE, 5)},
                (start, order) -> {
                    helper.assertTrue(start.started() && start.amount() == 2, "expected two: " + start.failure()
                            + " " + start.amount());
                    helper.assertTrue(order.wanted().test(new ItemStack(Items.APPLE)), "not the apples");
                    helper.assertTrue(!order.wanted().test(new ItemStack(Items.BREAD)), "bread mixed in");
                });
    }

    /** Nothing but raw food, rotten flesh and a spider eye: nothing to snack on. */
    @GameTest(template = "empty")
    public static void onlyRawFoodIsNoSnack(GameTestHelper helper) {
        snack(helper, "", new ItemStack[] {new ItemStack(Items.BEEF, 2), new ItemStack(Items.COD, 2),
                        new ItemStack(Items.POTATO, 2), new ItemStack(Items.ROTTEN_FLESH), new ItemStack(Items.SPIDER_EYE)},
                (start, order) -> helper.assertTrue(start.failure() == SkillResultCode.NO_FOOD,
                        "expected NO_FOOD, got " + (start.started() ? "STARTED " + start.amount() : start.failure())));
    }

    /** Named, raw beef is brought as asked: the player's words win (ADR 033 §2.6). */
    @GameTest(template = "empty")
    public static void rawFoodNamedIsBrought(GameTestHelper helper) {
        snack(helper, "minecraft:beef 2", new ItemStack[] {new ItemStack(Items.BEEF, 5), new ItemStack(Items.BREAD, 3)},
                (start, order) -> {
                    helper.assertTrue(start.started() && start.amount() == 2, "expected two beef: " + start.failure()
                            + " " + start.amount());
                    helper.assertTrue(order.wanted().test(new ItemStack(Items.BEEF)), "not the beef");
                });
    }

    /** A number with nothing named: that many, all ready to eat. */
    @GameTest(template = "empty")
    public static void aNumberOfThingsToEatAreReady(GameTestHelper helper) {
        snack(helper, "3", new ItemStack[] {new ItemStack(Items.BEEF, 5), new ItemStack(Items.BREAD, 3)},
                (start, order) -> {
                    helper.assertTrue(start.started() && start.amount() == 3, "expected three: " + start.failure()
                            + " " + start.amount());
                    helper.assertTrue(!order.wanted().test(new ItemStack(Items.BEEF)), "raw beef would do");
                });
    }

    /** Eating together, she brings nothing raw to the table either. */
    @GameTest(template = "empty")
    public static void aSharedMealIsNeverRaw(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BEEF, 5));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, chest.west(), chest.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.start(player, new PlasticNpcHandle(npc), 1L, GiveFoodTask.Purpose.SHARE);
            helper.assertTrue(start.failure() == SkillResultCode.NO_FOOD,
                    "expected NO_FOOD, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** A kitchen chest with these in it, and "bring me food" with this detail. */
    private static void snack(GameTestHelper helper, String detail, ItemStack[] inChest,
                              BiConsumer<TaskStartResult, BringOrder> check) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ChestBlockEntity box = (ChestBlockEntity) helper.getBlockEntity(chest);
        for (int slot = 0; slot < inChest.length; slot++) {
            box.setItem(slot, inChest[slot]);
        }
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, chest.west(), chest.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(player, new PlasticNpcHandle(npc), 1L,
                    dev.lohrel.plasticmemories.skill.SkillId.GIVE_FOOD, detail);
            check.accept(start, start.started() ? ((GiveFoodTask) start.task()).order() : null);
            helper.succeed();
        });
    }

    /** Nothing in the kitchen, bread in a chest elsewhere in the house: she finds it (ADR 025, amended). */
    @GameTest(template = "empty")
    public static void foodElsewhereInTheHouseIsFound(GameTestHelper helper) {
        floor(helper);
        BlockPos kitchen = NPC.west(6);
        BlockPos hall = NPC.east(3);
        helper.setBlock(kitchen, Blocks.CHEST);
        helper.setBlock(hall, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(hall)).setItem(0, new ItemStack(Items.BREAD, 3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, kitchen.west(), kitchen.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(player, new PlasticNpcHandle(npc), 1L,
                    dev.lohrel.plasticmemories.skill.SkillId.GIVE_FOOD, "");
            helper.assertTrue(start.started() && start.amount() == 1, "the hall's bread was not found: "
                    + start.failure() + " " + start.amount());
            helper.succeed();
        });
    }

    /** The kitchen is looked in first, though a chest in the hall is nearer. */
    @GameTest(template = "empty")
    public static void theKitchenIsLookedInFirst(GameTestHelper helper) {
        floor(helper);
        BlockPos kitchen = NPC.west(8);
        BlockPos hall = NPC.east(2);
        helper.setBlock(kitchen, Blocks.CHEST);
        helper.setBlock(hall, Blocks.CHEST);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        GameTestWorld.home(helper, npc, player, HomeArea.KITCHEN, kitchen.west(), kitchen.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            java.util.List<BlockPos> order = HomeContainers.containersFor(helper.getLevel(), npc, HomeArea.KITCHEN);
            helper.assertTrue(order.equals(java.util.List.of(helper.absolutePos(kitchen), helper.absolutePos(hall))),
                    "looked in " + order);
            helper.succeed();
        });
    }

    /** More than 60 blocks from home, with nothing near her: she says home is too far (ADR 025, amended). */
    @GameTest(template = "empty")
    public static void homeTooFarIsSaid(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        farHome(helper, npc, player);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(player, new PlasticNpcHandle(npc), 1L,
                    dev.lohrel.plasticmemories.skill.SkillId.GIVE_FOOD, "");
            helper.assertTrue(start.failure() == SkillResultCode.HOME_TOO_FAR,
                    "expected HOME_TOO_FAR, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** Far from home, a chest near her will do. */
    @GameTest(template = "empty")
    public static void farFromHomeSheUsesWhatIsNear(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.BREAD, 3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = playerBeside(helper);
        farHome(helper, npc, player);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = GiveFoodTask.fetch(player, new PlasticNpcHandle(npc), 1L,
                    dev.lohrel.plasticmemories.skill.SkillId.GIVE_FOOD, "");
            helper.assertTrue(start.started() && start.amount() == 1, "the bread near her was not found: "
                    + start.failure());
            helper.succeed();
        });
    }

    /** Her home, kitchen and all, 200 blocks east of the test. */
    private static void farHome(GameTestHelper helper, PlasticNpc npc, ServerPlayer owner) {
        BlockPos at = helper.absolutePos(NPC).east(200);
        dev.lohrel.plasticmemories.home.Home home = dev.lohrel.plasticmemories.home.Home.create(UUID.randomUUID(),
                        owner.getUUID(), helper.getLevel().dimension().location().toString(),
                        dev.lohrel.plasticmemories.home.HomeBox.of(at, at.offset(20, 10, 20)))
                .withArea(HomeArea.KITCHEN, dev.lohrel.plasticmemories.home.HomeBox.of(at, at.offset(5, 4, 5)));
        HomesSavedData.get(helper.getLevel()).put(home);
        npc.moveInto(home);
    }

    private static ServerPlayer playerBeside(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "eat-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(2)));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
