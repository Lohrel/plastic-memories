package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.column;
import static dev.lohrel.plasticmemories.server.GameTestWorld.crown;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;
import static dev.lohrel.plasticmemories.server.GameTestWorld.tree;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** CHOP as a player chops (ADR 027 §1), in a world: run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ChopGameTests {
    private static final int LANDING_TICKS = 10;
    private static final BlockPos TREE = NPC.east(4);

    private ChopGameTests() {
    }

    /**
     * A tree with leaves about its trunk, as an oak grows: the lower logs she cuts from beside it, the
     * rest from where the trunk stood, looking up, as a player does; each log wears her axe a point, and
     * every break is asked in the asker's name.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 40)
    public static void sheChopsLogByLogFromWhereTheTrunkStood(GameTestHelper helper) {
        floor(helper);
        column(helper, TREE, 5, Blocks.OAK_LOG);
        for (int y = 2; y <= 4; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        helper.setBlock(TREE.offset(dx, y, dz), Blocks.OAK_LEAVES);
                    }
                }
            }
        }
        crown(helper, TREE.above(5));
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        entity.inventory().setItem(0, axe);
        ServerPlayer player = player(helper, "log-by-log-test");
        List<UUID> askedFor = new ArrayList<>();
        Consumer<BlockEvent.BreakEvent> heard = event -> {
            if (event.getPos().getX() == helper.absolutePos(TREE).getX()
                    && event.getPos().getZ() == helper.absolutePos(TREE).getZ()) {
                askedFor.add(event.getPlayer().getUUID());
            }
        };
        NeoForge.EVENT_BUS.addListener(heard);
        until(helper, () -> ChopTask.start(player, new PlasticNpcHandle(entity), 1L, GameTestWorld.SEARCH_RANGE), () -> {
            NeoForge.EVENT_BUS.unregister(heard);
            helper.assertTrue(GameTestWorld.given(player, Items.OAK_LOG) == 5,
                    "the player has " + GameTestWorld.given(player, Items.OAK_LOG) + " of the 5 logs");
            helper.assertTrue(player.getInventory().countItem(Items.OAK_LOG) == 0, "put straight into their pockets");
            for (int y = 0; y < 5; y++) {
                helper.assertBlockNotPresent(Blocks.OAK_LOG, TREE.above(y));
            }
            helper.assertTrue(axe.getDamageValue() == 5, "her axe took " + axe.getDamageValue() + " wear for 5 logs");
            helper.assertTrue(!askedFor.isEmpty() && askedFor.stream().allMatch(player.getUUID()::equals),
                    "a break was asked in another name: " + askedFor);
        });
    }

    /**
     * A tree with a branch, its wood wrapped in leaves and its trunk hung with vines: she clears what is in
     * the way of her aim, as a player would, and cuts all of its wood, branch and all.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 60)
    public static void aBranchedTreeInItsLeavesIsCutWhole(GameTestHelper helper) {
        floor(helper);
        column(helper, TREE, 4, Blocks.OAK_LOG);
        for (int y = 2; y <= 3; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        helper.setBlock(TREE.offset(dx, y, dz), Blocks.OAK_LEAVES);
                    }
                }
            }
        }
        crown(helper, TREE.above(4));
        // The branch: out of the trunk and up, in leaves of its own.
        helper.setBlock(TREE.offset(1, 3, 0), Blocks.OAK_LOG);
        helper.setBlock(TREE.offset(2, 4, 0), Blocks.OAK_LOG);
        for (BlockPos leaf : List.of(TREE.offset(2, 3, 0), TREE.offset(3, 4, 0), TREE.offset(2, 4, 1),
                TREE.offset(2, 4, -1), TREE.offset(2, 5, 0))) {
            helper.setBlock(leaf, Blocks.OAK_LEAVES);
        }
        for (int y = 0; y <= 1; y++) {
            helper.setBlock(TREE.offset(-1, y, 0), Blocks.VINE.defaultBlockState().setValue(VineBlock.EAST, true));
        }
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventory().setItem(0, new ItemStack(Items.IRON_AXE));
        ServerPlayer player = player(helper, "branched-tree-test");
        until(helper, () -> ChopTask.start(player, new PlasticNpcHandle(entity), 1L, GameTestWorld.SEARCH_RANGE), () -> {
            for (BlockPos wood : List.of(TREE, TREE.above(), TREE.above(2), TREE.above(3), TREE.offset(1, 3, 0),
                    TREE.offset(2, 4, 0))) {
                helper.assertBlockNotPresent(Blocks.OAK_LOG, wood);
            }
            helper.assertTrue(GameTestWorld.given(player, Items.OAK_LOG) == 6,
                    "the player has " + GameTestWorld.given(player, Items.OAK_LOG) + " of the 6 logs");
        });
    }

    /** A wide trunk, two by two, as a dark oak's: from the bottom up, from beside it and then inside it. */
    @GameTest(template = "empty", timeoutTicks = 20 * 60)
    public static void aWideTrunkComesDownLogByLog(GameTestHelper helper) {
        floor(helper);
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                column(helper, TREE.offset(dx, 0, dz), 4, Blocks.DARK_OAK_LOG);
            }
        }
        for (int dx = -1; dx <= 2; dx++) {
            for (int dz = -1; dz <= 2; dz++) {
                helper.setBlock(TREE.offset(dx, 4, dz), Blocks.DARK_OAK_LEAVES);
            }
        }
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventory().setItem(0, new ItemStack(Items.IRON_AXE));
        ServerPlayer player = player(helper, "wide-trunk-test");
        until(helper, () -> ChopTask.start(player, new PlasticNpcHandle(entity), 1L, GameTestWorld.SEARCH_RANGE), () ->
                helper.assertTrue(GameTestWorld.given(player, Items.DARK_OAK_LOG) == 16,
                        "the player has " + GameTestWorld.given(player, Items.DARK_OAK_LOG) + " of the 16 logs"));
    }

    /**
     * Something up in the leaves, two leaves above her: she clears the nearer one first, then the one it
     * rests on, as a player clears leaf after leaf along their aim; a placed leaf she leaves alone.
     */
    @GameTest(template = "empty")
    public static void leafAfterLeafAlongHerAim(GameTestHelper helper) {
        floor(helper);
        BlockPos lower = NPC.above(2);
        BlockPos upper = NPC.above(3);
        helper.setBlock(lower, Blocks.OAK_LEAVES);
        helper.setBlock(upper, Blocks.OAK_LEAVES);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            Vec3 eyes = entity.getEyePosition();
            java.util.Optional<BlockPos> first = TreeChopping.towards(helper.getLevel(), eyes, helper.absolutePos(upper),
                    entity, java.util.Set.of());
            helper.assertTrue(first.equals(java.util.Optional.of(helper.absolutePos(lower))),
                    "not the nearer leaf first: " + first);
            helper.setBlock(lower, Blocks.OAK_LEAVES.defaultBlockState().setValue(
                    net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
            helper.assertTrue(TreeChopping.towards(helper.getLevel(), eyes, helper.absolutePos(upper), entity,
                    java.util.Set.of()).isEmpty(), "she would clear a placed leaf");
            helper.succeed();
        });
    }

    /** A drop lying on a leaf's edge, its middle over air, lies on that leaf: the leaf to clear so it falls. */
    @GameTest(template = "empty")
    public static void aDropOnALeafsEdgeLiesOnTheLeaf(GameTestHelper helper) {
        floor(helper);
        BlockPos leaf = NPC.above(3);
        helper.setBlock(leaf, Blocks.OAK_LEAVES);
        Vec3 edge = helper.absoluteVec(Vec3.atBottomCenterOf(leaf.above()).add(-0.6, 0.0, 0.0));
        net.minecraft.world.entity.item.ItemEntity drop = new net.minecraft.world.entity.item.ItemEntity(
                helper.getLevel(), edge.x, edge.y, edge.z, new ItemStack(Items.OAK_LOG));
        java.util.Optional<BlockPos> under = TreeChopping.clearableUnder(helper.getLevel(), drop.getBoundingBox(),
                java.util.Set.of());
        helper.assertTrue(under.equals(java.util.Optional.of(helper.absolutePos(leaf))), "lying on " + under);
        helper.succeed();
    }

    /** Taller than she can reach from the ground: without FallingTree she leaves it standing, uncut. */
    @GameTest(template = "empty")
    public static void aTreeTallerThanSheCanReachIsLeftStanding(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 9);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventory().setItem(0, new ItemStack(Items.IRON_AXE));
        ServerPlayer player = player(helper, "tall-tree-test");
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = ChopTask.start(player, new PlasticNpcHandle(entity), 1L, GameTestWorld.SEARCH_RANGE);
            helper.assertTrue(!start.started() && start.failure() == SkillResultCode.NO_TARGET,
                    "a tree she cannot finish: " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /**
     * A log takes a player's time with what she holds: an iron axe a little over half a second, Efficiency
     * V a tick or two, a bare hand three seconds. Standing on the ground counts as for a player.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void aLogTakesAPlayersTimeWithHerTool(GameTestHelper helper) {
        floor(helper);
        BlockPos log = NPC.east();
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        // No task holds her at the log here: she stands still as while her things are open, or an idle
        // stroll (onto the log, even) would end the test.
        entity.inventoryOpened();
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ServerPlayer player = player(helper, "dig-time-test");
        ItemStack iron = new ItemStack(Items.IRON_AXE);
        ItemStack efficient = new ItemStack(Items.IRON_AXE);
        efficient.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.EFFICIENCY), 5);
        entity.inventory().setItem(0, iron);
        entity.inventory().setItem(1, efficient);
        // Efficiency first: had its modifier stayed on her hands, the plain axe after it would be quick too.
        List<ItemStack> tools = List.of(efficient, iron, ItemStack.EMPTY);
        int[] ticks = new int[tools.size()];
        int[] tool = new int[1];
        Digging[] digging = new Digging[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (digging[0] == null) {
                helper.setBlock(log, Blocks.OAK_LOG);
                digging[0] = new Digging(helper.absolutePos(log));
            }
            ticks[tool[0]]++;
            Digging.Step step = digging[0].tick(npc, player, tools.get(tool[0]), drop -> { }, kept -> { });
            if (step == Digging.Step.DIGGING) {
                return;
            }
            helper.assertTrue(step == Digging.Step.BROKEN, "not broken: " + step);
            digging[0] = null;
            int took = ticks[tool[0]];
            switch (tool[0]++) {
                case 0 -> helper.assertTrue(took <= 3, "Efficiency V took " + took + " ticks");
                case 1 -> helper.assertTrue(took >= 10 && took <= 11, "an iron axe took " + took + " ticks, not 10");
                default -> {
                    helper.assertTrue(took >= 60 && took <= 61, "a bare hand took " + took + " ticks, not 60");
                    entity.inventoryClosed();
                    helper.succeed();
                }
            }
        });
    }

    /**
     * A tree whose top the asker may not cut (a claim mod's refusal, in their name) stays whole: none of
     * it is cut, so nothing is left hanging over the claim's edge.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void aTreePartlyOffLimitsStandsWhole(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 3);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        entity.inventory().setItem(0, axe);
        ServerPlayer player = player(helper, "claimed-tree-test");
        BlockPos top = helper.absolutePos(TREE.above(2));
        Consumer<BlockEvent.BreakEvent> claim = event -> {
            if (event.getPlayer().getUUID().equals(player.getUUID()) && event.getPos().equals(top)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(claim);
        until(helper, () -> ChopTask.start(player, new PlasticNpcHandle(entity), 1L, GameTestWorld.SEARCH_RANGE), () -> {
            NeoForge.EVENT_BUS.unregister(claim);
            for (int y = 0; y < 3; y++) {
                helper.assertBlockPresent(Blocks.OAK_LOG, TREE.above(y));
            }
            helper.assertTrue(axe.getDamageValue() == 0, "her axe was used on a tree she may not cut");
        });
    }

    /**
     * What another mod takes of her drops before they reach the world (a magnet, a telekinesis enchantment)
     * is not there for her to pick up: nothing comes into her pack twice.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 40)
    public static void dropsAnotherModTookAreNotPickedUp(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 3);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventory().setItem(0, new ItemStack(Items.IRON_AXE));
        ServerPlayer player = player(helper, "magnet-test");
        BlockPos column = helper.absolutePos(TREE);
        Consumer<BlockDropsEvent> magnet = event -> {
            if (event.getPos().getX() == column.getX() && event.getPos().getZ() == column.getZ()) {
                // As a mod with instant pickup would leave them, had it not taken them.
                event.getDrops().forEach(ItemEntity::setNoPickUpDelay);
                event.getDrops().clear();
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, magnet);
        until(helper, () -> ChopTask.start(player, new PlasticNpcHandle(entity), 1L, GameTestWorld.SEARCH_RANGE), () -> {
            NeoForge.EVENT_BUS.unregister(magnet);
            int logs = FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.OAK_LOG))
                    + GameTestWorld.given(player, Items.OAK_LOG);
            helper.assertTrue(logs == 0, logs + " logs came from drops that never reached the world");
        });
    }

    /** Starts a task once she has landed, ticks it to its end, then checks. */
    private static void until(GameTestHelper helper, Supplier<TaskStartResult> start, Runnable check) {
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult started = start.get();
                helper.assertTrue(started.started(), "the task did not start: " + started.failure());
                task[0] = started.task();
            } else if (task[0].tick()) {
                check.run();
                helper.succeed();
            }
        });
    }

    /** A fake player of its own (tests run side by side), two blocks from her. */
    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(2)));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
