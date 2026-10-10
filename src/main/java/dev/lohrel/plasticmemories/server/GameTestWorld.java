package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import dev.lohrel.plasticmemories.home.HomesSavedData;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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

    /**
     * Gives her a home over the test's floor, with areas where the test says, as the deed would (ADR
     * 021). Corners are relative to the test; the home is saved like any other, under its own id.
     */
    static Home home(GameTestHelper helper, PlasticNpc npc, Player owner, HomeArea area, BlockPos from, BlockPos to) {
        Home home = Home.create(UUID.randomUUID(), owner.getUUID(), helper.getLevel().dimension().location().toString(),
                        HomeBox.of(helper.absolutePos(new BlockPos(0, 0, 0)), helper.absolutePos(new BlockPos(SIZE - 1, 10, SIZE - 1))))
                .withArea(area, HomeBox.of(helper.absolutePos(from), helper.absolutePos(to)));
        HomesSavedData.get(helper.getLevel()).put(home);
        npc.moveInto(home);
        return home;
    }

    /**
     * What a player was given of an item: in their pack, or tossed to them and lying at their feet, as she
     * hands things over (ADR 027 §1). A test's fake player never picks anything up.
     */
    static int given(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item) + tossedTo(player, stack -> stack.is(item));
    }

    /** Everything a player was given, of any item. */
    static int givenAll(ServerPlayer player) {
        int held = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            held += player.getInventory().getItem(slot).getCount();
        }
        return held + tossedTo(player, stack -> true);
    }

    private static int tossedTo(ServerPlayer player, java.util.function.Predicate<ItemStack> wanted) {
        return player.serverLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8),
                        drop -> player.getUUID().equals(drop.getTarget()) && wanted.test(drop.getItem()))
                .stream().mapToInt(drop -> drop.getItem().getCount()).sum();
    }

    /** Open water to fish in, one deep in the floor, five by five, its near edge at {@code edge}, westward. */
    static void pond(GameTestHelper helper, BlockPos edge) {
        for (int dx = 0; dx < 5; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                helper.setBlock(edge.west(dx).south(dz).below(), Blocks.WATER);
            }
        }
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
