package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.column;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;
import static dev.lohrel.plasticmemories.server.GameTestWorld.tree;
import static dev.lohrel.plasticmemories.server.GameTestWorld.wallIn;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-world checks that a task picks a target she can reach (ADR 021, step 1), run by
 * {@code ./gradlew runGameTestServer}; they are only loaded in that run. The world is built with
 * GameTestWorld.
 */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReachableTargetGameTests {
    private static final BlockPos NPC = GameTestWorld.NPC;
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
        tree(helper, WALLED_TREE, 3);
        wallIn(helper, WALLED_TREE, 1);
        tree(helper, OPEN_TREE, 3);

        chop(helper, start -> {
            helper.assertTrue(start.started(), "chopping did not start: " + start.failure());
            helper.assertTrue(((ChopTask) start.task()).foot().equals(helper.absolutePos(OPEN_TREE)),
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
                tree(helper, WALLED_TREE.offset(dx, 0, dz), 3);
            }
        }
        wallIn(helper, WALLED_TREE, 2);
        tree(helper, OPEN_TREE, 3);

        chop(helper, start -> {
            helper.assertTrue(start.started(), "chopping did not start: " + start.failure());
            helper.assertTrue(((ChopTask) start.task()).foot().equals(helper.absolutePos(OPEN_TREE)),
                    "she chose the walled tree");
        });
    }

    /** Standing right beside a tree: she can see it, though the log above is nearer her eyes. */
    @GameTest(template = "empty")
    public static void aTreeRightBesideHerIsReachable(GameTestHelper helper) {
        floor(helper);
        BlockPos beside = NPC.east();
        tree(helper, beside, 3);

        chop(helper, start -> {
            helper.assertTrue(start.started(), "chopping did not start: " + start.failure());
            helper.assertTrue(((ChopTask) start.task()).foot().equals(helper.absolutePos(beside)),
                    "she chose another tree");
        });
    }

    /** Every tree is walled in: the first answer says she cannot get there, before she tries. */
    @GameTest(template = "empty")
    public static void saysSoWhenNoTreeCanBeReached(GameTestHelper helper) {
        floor(helper);
        tree(helper, WALLED_TREE, 3);
        wallIn(helper, WALLED_TREE, 1);

        chop(helper, start -> helper.assertTrue(start.failure() == SkillResultCode.NO_PATH,
                "expected NO_PATH, got " + start.failure()));
    }

    /** "Cut that tree down": the one the player looks at comes first, though another is nearer her. */
    @GameTest(template = "empty")
    public static void choosesTheTreeThePlayerLooksAt(GameTestHelper helper) {
        floor(helper);
        BlockPos nearer = new BlockPos(23, 1, 20);
        BlockPos pointedAt = new BlockPos(14, 1, 20);
        tree(helper, nearer, 3);
        tree(helper, pointedAt, 3);

        chop(helper, player -> {
            Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(2)));
            player.moveTo(at.x, at.y, at.z);
            player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(Vec3.atCenterOf(pointedAt.above())));
        }, start -> {
            helper.assertTrue(start.started(), "chopping did not start: " + start.failure());
            helper.assertTrue(((ChopTask) start.task()).foot().equals(helper.absolutePos(pointedAt)),
                    "she chose the nearer tree, not the one looked at");
        });
    }

    /** Looking at a log wall is not pointing at a tree: she picks a real one. */
    @GameTest(template = "empty")
    public static void aLookedAtWallIsNoTree(GameTestHelper helper) {
        floor(helper);
        BlockPos tree = new BlockPos(23, 1, 20);
        BlockPos wall = new BlockPos(14, 1, 20);
        tree(helper, tree, 3);
        column(helper, wall, 3, Blocks.OAK_LOG);

        chop(helper, player -> {
            Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(2)));
            player.moveTo(at.x, at.y, at.z);
            player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(Vec3.atCenterOf(wall.above())));
        }, start -> {
            helper.assertTrue(start.started(), "chopping did not start: " + start.failure());
            helper.assertTrue(((ChopTask) start.task()).foot().equals(helper.absolutePos(tree)),
                    "she went for the wall");
        });
    }

    /**
     * Chopping for a player who then says "follow me": she follows (ADR 022). The axe she chopped with
     * is her own (ADR 027 §1), taken up from her pack, and stays hers.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void workGivesWayToTheSamePlayersNextRequest(GameTestHelper helper) {
        floor(helper);
        tree(helper, new BlockPos(30, 1, 20), 3);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(20, new ItemStack(Items.IRON_AXE));
        PlasticNpcHandle handle = new PlasticNpcHandle(npc);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "work-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(2)));
        player.moveTo(at.x, at.y, at.z);
        helper.runAfterDelay(LANDING_TICKS, () -> ServerSkillTasks.start(player, handle, SkillId.CHOP, 1L, ""));
        helper.runAfterDelay(LANDING_TICKS + 5, () -> {
            helper.assertTrue(ServerSkillTasks.current(npc.getUUID()) instanceof ChopTask, "she did not start chopping");
            helper.assertTrue(npc.getMainHandItem().is(Items.IRON_AXE), "no axe in hand while chopping");
            helper.assertTrue(FoodTransfer.count(npc.inventory(), stack -> stack.is(Items.IRON_AXE)) == 1,
                    "the axe in her hand is not the one from her pack");
            ServerSkillTasks.start(player, handle, SkillId.FOLLOW, 2L, "");
            helper.assertTrue(ServerSkillTasks.current(npc.getUUID()) instanceof FollowTask, "she kept chopping");
            helper.assertTrue(FoodTransfer.count(npc.inventory(), stack -> stack.is(Items.IRON_AXE)) == 1,
                    "her axe went with the task");
            ServerSkillTasks.start(player, handle, SkillId.STOP, 3L, "");
            helper.succeed();
        });
    }

    /** ADR 029: what she is doing reaches the player's prompt; nothing while she is idle. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void herRunningTaskIsHerActivity(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle handle = new PlasticNpcHandle(npc);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "activity-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(2)));
        player.moveTo(at.x, at.y, at.z);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            helper.assertTrue(handle.stateFor(player).currentActivity().isEmpty(), "idle, yet doing something");
            ServerSkillTasks.start(player, handle, SkillId.FOLLOW, 1L, "");
            helper.assertTrue(handle.stateFor(player).currentActivity().equals(java.util.Optional.of("FOLLOW")),
                    "following, but reported " + handle.stateFor(player).currentActivity());
            ServerPlayer other = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "someone-else"));
            helper.assertTrue(handle.stateFor(other).currentActivity().equals(java.util.Optional.of(
                    dev.lohrel.plasticmemories.provider.Moment.OTHERS)), "another player was told what she does: "
                    + handle.stateFor(other).currentActivity());
            ServerSkillTasks.start(player, handle, SkillId.STOP, 2L, "");
            helper.assertTrue(handle.stateFor(player).currentActivity().isEmpty(), "stopped, yet still doing something");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void saysSoWhenThereIsNoTree(GameTestHelper helper) {
        floor(helper);

        chop(helper, start -> helper.assertTrue(start.failure() == SkillResultCode.NO_TARGET,
                "expected NO_TARGET, got " + start.failure()));
    }

    /** Asks her to chop once she has landed (the pathfinder plans nothing in mid-air), then checks. */
    static void chop(GameTestHelper helper, Consumer<TaskStartResult> check) {
        // Looking at the sky: at no tree in particular.
        chop(helper, player -> player.setXRot(-90), check);
    }

    static void chop(GameTestHelper helper, Consumer<ServerPlayer> placePlayer, Consumer<TaskStartResult> check) {
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.IRON_AXE));
        // A fake player of its own (tests run side by side); it never joins, so other mods' join
        // handlers (MCA's, in development) stay out of it.
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "chop-test"));
        placePlayer.accept(player);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            check.accept(ChopTask.start(player, new PlasticNpcHandle(npc), 1L, GameTestWorld.SEARCH_RANGE));
            helper.succeed();
        });
    }
}
