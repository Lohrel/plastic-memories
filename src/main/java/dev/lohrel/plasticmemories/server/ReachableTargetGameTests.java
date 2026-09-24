package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-world checks that a task picks a target she can reach (ADR 021, step 1), run by
 * {@code ./gradlew runGameTestServer}; they are only loaded in that run. The NPC stands in the middle
 * of a 40 by 40 stone floor, so her 16-block search never reaches a neighbouring test's trees.
 */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReachableTargetGameTests {
    private static final int SIZE = 40;
    private static final BlockPos NPC = new BlockPos(20, 1, 20);
    private static final BlockPos WALLED_TREE = new BlockPos(23, 1, 20);
    private static final BlockPos OPEN_TREE = new BlockPos(30, 1, 28);
    /** Long enough for a freshly spawned NPC to settle on the floor. */
    private static final int LANDING_TICKS = 10;

    private ReachableTargetGameTests() {
    }

    /** The nearest tree is walled in; a farther one is open: she picks the open one. */
    @GameTest(template = "empty")
    public static void choosesTheReachableTree(GameTestHelper helper) {
        floor(helper);
        tree(helper, WALLED_TREE);
        wallIn(helper, WALLED_TREE);
        tree(helper, OPEN_TREE);

        chop(helper, start -> {
            helper.assertTrue(start.started(), "chopping did not start: " + start.failure());
            helper.assertTrue(((ChopTask) start.task()).firstLog().equals(helper.absolutePos(OPEN_TREE)),
                    "she chose the walled tree");
        });
    }

    /**
     * A big tree's four trunk blocks, walled in, are one candidate, not four: the open tree behind it
     * still gets its try.
     */
    @GameTest(template = "empty")
    public static void aBigWalledTreeDoesNotUseUpEveryTry(GameTestHelper helper) {
        floor(helper);
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                tree(helper, WALLED_TREE.offset(dx, 0, dz));
            }
        }
        for (int y = 0; y < 3; y++) {
            for (int dx = -1; dx <= 2; dx++) {
                for (int dz = -1; dz <= 2; dz++) {
                    boolean trunk = dx >= 0 && dx <= 1 && dz >= 0 && dz <= 1;
                    if (!trunk) {
                        helper.setBlock(WALLED_TREE.offset(dx, y, dz), Blocks.OBSIDIAN);
                    }
                }
            }
        }
        tree(helper, OPEN_TREE);

        chop(helper, start -> {
            helper.assertTrue(start.started(), "chopping did not start: " + start.failure());
            helper.assertTrue(((ChopTask) start.task()).firstLog().equals(helper.absolutePos(OPEN_TREE)),
                    "she chose the walled tree");
        });
    }

    /** Standing right beside a tree: she can see it, though the log above is nearer her eyes. */
    @GameTest(template = "empty")
    public static void aTreeRightBesideHerIsReachable(GameTestHelper helper) {
        floor(helper);
        BlockPos beside = NPC.east();
        tree(helper, beside);

        chop(helper, start -> {
            helper.assertTrue(start.started(), "chopping did not start: " + start.failure());
            helper.assertTrue(((ChopTask) start.task()).firstLog().equals(helper.absolutePos(beside)),
                    "she chose another tree");
        });
    }

    /** Every tree is walled in: the first answer says she cannot get there, before she tries. */
    @GameTest(template = "empty")
    public static void saysSoWhenNoTreeCanBeReached(GameTestHelper helper) {
        floor(helper);
        tree(helper, WALLED_TREE);
        wallIn(helper, WALLED_TREE);

        chop(helper, start -> helper.assertTrue(start.failure() == SkillResultCode.NO_PATH,
                "expected NO_PATH, got " + start.failure()));
    }

    @GameTest(template = "empty")
    public static void saysSoWhenThereIsNoTree(GameTestHelper helper) {
        floor(helper);

        chop(helper, start -> helper.assertTrue(start.failure() == SkillResultCode.NO_TARGET,
                "expected NO_TARGET, got " + start.failure()));
    }

    /** Asks her to chop once she has landed (the pathfinder plans nothing in mid-air), then checks. */
    private static void chop(GameTestHelper helper, Consumer<TaskStartResult> check) {
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        // A fake player: never joins, so other mods' join handlers (MCA's, in development) stay out of it.
        ServerPlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            check.accept(ChopTask.start(player, new PlasticNpcHandle(npc), 1L));
            helper.succeed();
        });
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
    }

    /** Three logs and a crown of leaves: what NearbyTreeLocator counts as a tree. */
    private static void tree(GameTestHelper helper, BlockPos bottom) {
        for (int y = 0; y < 3; y++) {
            helper.setBlock(bottom.above(y), Blocks.OAK_LOG);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.setBlock(bottom.offset(dx, 3, dz), Blocks.OAK_LEAVES);
            }
        }
    }

    /** Obsidian all around the trunk, three high: no spot beside it to stand on, none to climb to. */
    private static void wallIn(GameTestHelper helper, BlockPos bottom) {
        for (int y = 0; y < 3; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        helper.setBlock(bottom.offset(dx, y, dz), Blocks.OBSIDIAN);
                    }
                }
            }
        }
    }
}
