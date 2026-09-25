package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.column;
import static dev.lohrel.plasticmemories.server.GameTestWorld.crown;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;
import static dev.lohrel.plasticmemories.server.GameTestWorld.tree;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-world checks that a tree comes down whole, and nothing else does (ADR 021), run by
 * {@code ./gradlew runGameTestServer}. The world is built with GameTestWorld.
 */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TreeFellingGameTests {
    private static final BlockPos TREE = new BlockPos(24, 1, 20);
    /** Long enough for freshly placed leaves to learn how far their log is. */
    private static final int SETTLE = 10;

    private TreeFellingGameTests() {
    }

    /** A trunk with a branch off to the side: all of it comes down, nothing is left floating. */
    @GameTest(template = "empty")
    public static void aBranchingTreeComesDownWhole(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 5);
        // A branch: up and out diagonally from the trunk, with its own leaves.
        helper.setBlock(TREE.offset(1, 3, 0), Blocks.OAK_LOG);
        helper.setBlock(TREE.offset(2, 4, 1), Blocks.OAK_LOG);
        crown(helper, TREE.offset(2, 5, 1));

        TreeShape.Tree tree = TreeShape.of(helper.getLevel(), helper.absolutePos(TREE)).orElseThrow();
        helper.assertTrue(tree.logs().size() == 7, "the tree is 7 logs, found " + tree.logs().size());

        SimpleContainer bag = fell(helper, tree);

        for (BlockPos log : tree.logs()) {
            helper.assertBlockNotPresent(Blocks.OAK_LOG, helper.relativePos(log));
        }
        helper.assertTrue(bag.countItem(Items.OAK_LOG) == 7, "7 logs in her bag, found " + bag.countItem(Items.OAK_LOG));
        helper.succeed();
    }

    /** A big tree's 2 by 2 trunk is one tree. */
    @GameTest(template = "empty")
    public static void aWideTrunkIsOneTree(GameTestHelper helper) {
        floor(helper);
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                tree(helper, TREE.offset(dx, 0, dz), 4);
            }
        }

        TreeShape.Tree tree = TreeShape.of(helper.getLevel(), helper.absolutePos(TREE)).orElseThrow();

        helper.assertTrue(tree.logs().size() == 16, "the tree is 16 logs, found " + tree.logs().size());
        helper.succeed();
    }

    /** A cabin of another wood, right beside the tree, stays standing. */
    @GameTest(template = "empty")
    public static void theCabinNextDoorStands(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 4);
        for (int dz = -2; dz <= 2; dz++) {
            column(helper, TREE.offset(1, 0, dz), 4, Blocks.SPRUCE_LOG);
        }

        fell(helper, TreeShape.of(helper.getLevel(), helper.absolutePos(TREE)).orElseThrow());

        for (int dz = -2; dz <= 2; dz++) {
            helper.assertBlockPresent(Blocks.SPRUCE_LOG, TREE.offset(1, 2, dz));
        }
        helper.succeed();
    }

    /** Too big to fell whole: she leaves it standing rather than cut part of it. */
    @GameTest(template = "empty")
    public static void aGiantIsLeftStanding(GameTestHelper helper) {
        floor(helper);
        for (int dx = 0; dx < 5; dx++) {
            for (int dz = 0; dz < 5; dz++) {
                column(helper, TREE.offset(dx, 0, dz), 11, Blocks.OAK_LOG);
            }
        }
        crown(helper, TREE.offset(0, 11, 0));

        helper.assertTrue(TreeShape.of(helper.getLevel(), helper.absolutePos(TREE)).isEmpty(),
                "a block of 275 logs was taken for a tree small enough to fell");
        ReachableTargetGameTests.chop(helper, start -> helper.assertTrue(start.failure() == SkillResultCode.NO_TARGET,
                "expected NO_TARGET, got " + start.failure()));
    }

    /** A cabin of the same wood, touching the trunk at the ground: not a tree she will fell at all. */
    @GameTest(template = "empty")
    public static void aSameWoodCabinTouchingTheTreeSavesBoth(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 4);
        for (int dz = -2; dz <= 2; dz++) {
            column(helper, TREE.offset(1, 0, dz), 3, Blocks.OAK_LOG);
        }

        helper.assertTrue(TreeShape.of(helper.getLevel(), helper.absolutePos(TREE)).isEmpty(),
                "a tree joined to an oak cabin counted as one to fell");
        helper.succeed();
    }

    /** Joined wood reaching past what a tree could spread to: refused whole, never cut short. */
    @GameTest(template = "empty")
    public static void woodReachingTooFarIsNotCutShort(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 4);
        for (int dx = 1; dx <= 10; dx++) {
            helper.setBlock(TREE.offset(dx, 3, 0), Blocks.OAK_LOG);
        }

        helper.assertTrue(TreeShape.of(helper.getLevel(), helper.absolutePos(TREE)).isEmpty(),
                "wood reaching 10 blocks out counted as one tree");
        helper.succeed();
    }

    /** Log, bark-covered wood and stripped log of one species are one tree. */
    @GameTest(template = "empty")
    public static void oneSpeciesInAnyFormIsOneTree(GameTestHelper helper) {
        floor(helper);
        helper.setBlock(TREE, Blocks.STRIPPED_OAK_LOG);
        column(helper, TREE.above(), 3, Blocks.OAK_LOG);
        helper.setBlock(TREE.offset(1, 3, 0), Blocks.OAK_WOOD);
        crown(helper, TREE.above(4));

        TreeShape.Tree tree = TreeShape.of(helper.getLevel(), helper.absolutePos(TREE)).orElseThrow();

        helper.assertTrue(tree.logs().size() == 5, "the tree is 5 blocks of oak, found " + tree.logs().size());
        helper.succeed();
    }

    /** A cabin on a stone foundation, touching a branch: a building, so the tree stays too. */
    @GameTest(template = "empty")
    public static void aCabinOnAFoundationTouchingABranchSavesBoth(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 5);
        helper.setBlock(TREE.offset(1, 3, 0), Blocks.OAK_LOG);
        // The cabin wall: a foundation course of cobblestone, oak logs on it, meeting the branch.
        for (int dz = -2; dz <= 2; dz++) {
            helper.setBlock(TREE.offset(2, 1, dz), Blocks.COBBLESTONE);
            column(helper, TREE.offset(2, 2, dz), 3, Blocks.OAK_LOG);
        }

        helper.assertTrue(TreeShape.of(helper.getLevel(), helper.absolutePos(TREE)).isEmpty(),
                "a tree joined to a cabin on a foundation counted as one to fell");
        helper.succeed();
    }

    /** A branch hanging over air is part of a tree, not the foot of another. */
    @GameTest(template = "empty")
    public static void aHangingBranchIsNotATree(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 5);
        helper.setBlock(TREE.offset(1, 3, 0), Blocks.OAK_LOG);
        helper.setBlock(TREE.offset(2, 2, 0), Blocks.OAK_LOG);
        crown(helper, TREE.offset(2, 5, 0));

        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), GameTestWorld.NPC);
        helper.assertTrue(NearbyTreeLocator.trees(helper.getLevel(), npc, GameTestWorld.SEARCH_RANGE)
                        .equals(List.of(helper.absolutePos(TREE))),
                "a branch was taken for the foot of a tree");
        helper.succeed();
    }

    /**
     * Beyond the few blocks around her that are searched block by block, trees are found from the
     * surface: one 18 blocks off on a rise far above her is found, and its foot, not its top.
     */
    @GameTest(template = "empty")
    public static void aFarTreeOnHighGroundIsFound(GameTestHelper helper) {
        floor(helper);
        BlockPos pillar = new BlockPos(38, 1, 20);
        column(helper, pillar, 8, Blocks.STONE);
        BlockPos foot = pillar.above(8);
        tree(helper, foot, 4);

        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), GameTestWorld.NPC);
        // 18: past the near box, still short of the next test's floor.
        helper.assertTrue(NearbyTreeLocator.trees(helper.getLevel(), npc, 18).contains(helper.absolutePos(foot)),
                "the far tree was not found, or not by its foot");
        helper.succeed();
    }

    /**
     * The crown does not float once the trunk is gone: its leaves fall a moment later (FallingLeaves),
     * once the game has spread the news that no log holds them. Leaves a player placed stay.
     */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void theCrownFallsWithTheTree(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 4);
        BlockPos placed = TREE.above(4).north(2);
        helper.setBlock(placed, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));

        // Settled first, as a grown tree is: the leaves know how far their log is.
        helper.runAfterDelay(SETTLE, () -> fell(helper, TreeShape.of(helper.getLevel(), helper.absolutePos(TREE))
                .orElseThrow()));
        helper.runAfterDelay(SETTLE + 60, () -> {
            helper.assertBlockNotPresent(Blocks.OAK_LEAVES, TREE.above(4));
            helper.assertBlockNotPresent(Blocks.OAK_LEAVES, TREE.above(4).east());
            helper.assertBlockPresent(Blocks.OAK_LEAVES, placed);
            helper.succeed();
        });
    }

    /** A neighbour's crown grown into the felled one keeps its own trunk: its leaves all stay. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aNeighboursCrownStays(GameTestHelper helper) {
        floor(helper);
        tree(helper, TREE, 4);
        BlockPos neighbour = TREE.east(3);
        tree(helper, neighbour, 4);

        helper.runAfterDelay(SETTLE, () -> fell(helper, TreeShape.of(helper.getLevel(), helper.absolutePos(TREE))
                .orElseThrow()));
        helper.runAfterDelay(SETTLE + 60, () -> {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    helper.assertBlockPresent(Blocks.OAK_LEAVES, neighbour.above(4).offset(dx, 0, dz));
                }
            }
            helper.succeed();
        });
    }

    private static SimpleContainer fell(GameTestHelper helper, TreeShape.Tree tree) {
        ServerPlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        SimpleContainer bag = new SimpleContainer(8);
        TreeFelling.fell(helper.getLevel(), player, tree, bag);
        return bag;
    }
}
