package dev.lohrel.plasticmemories.server;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Building blocks for the in-world tests: a floor, trees and walls on the 40 by 40 "empty" template.
 * Only used by the game tests, which are loaded only in {@code runGameTestServer}.
 */
final class GameTestWorld {
    static final int SIZE = 40;
    /** Where the NPC stands: the middle, so her 16-block search stays inside the test's own floor. */
    static final BlockPos NPC = new BlockPos(20, 1, 20);
    /** How far she looks for things in a test: within its own floor, never into the next test's. */
    static final int SEARCH_RANGE = 16;

    private GameTestWorld() {
    }

    static void floor(GameTestHelper helper) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
    }

    /** A trunk of oak logs with a crown of leaves on top: what NearbyTreeLocator counts as a tree. */
    static void tree(GameTestHelper helper, BlockPos bottom, int height) {
        column(helper, bottom, height, Blocks.OAK_LOG);
        crown(helper, bottom.above(height));
    }

    static void column(GameTestHelper helper, BlockPos bottom, int height, Block block) {
        for (int y = 0; y < height; y++) {
            helper.setBlock(bottom.above(y), block);
        }
    }

    static void crown(GameTestHelper helper, BlockPos centre) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.setBlock(centre.offset(dx, 0, dz), Blocks.OAK_LEAVES);
            }
        }
    }

    /** Obsidian all around a trunk, three high: no spot beside it to stand on, none to climb to. */
    static void wallIn(GameTestHelper helper, BlockPos bottom, int width) {
        for (int y = 0; y < 3; y++) {
            for (int dx = -1; dx <= width; dx++) {
                for (int dz = -1; dz <= width; dz++) {
                    boolean trunk = dx >= 0 && dx < width && dz >= 0 && dz < width;
                    if (!trunk) {
                        helper.setBlock(bottom.offset(dx, y, dz), Blocks.OBSIDIAN);
                    }
                }
            }
        }
    }
}
