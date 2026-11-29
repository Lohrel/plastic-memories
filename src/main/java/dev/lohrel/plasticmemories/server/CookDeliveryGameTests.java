package dev.lohrel.plasticmemories.server;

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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** COOK run to its end, for the walk back with the meal (WalkToAsker): reachable, out of reach, coming down. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CookDeliveryGameTests {
    private static final BlockPos NPC = GameTestWorld.NPC;
    private static final int LANDING_TICKS = 10;
    /** Ten seconds in the furnace, the walk, five seconds of no headway and her wait: well inside a minute. */
    private static final int ENDS_BY_TICKS = 20 * 60;
    /** By now the meal is cooked and she is standing, holding it, waiting for the asker. */
    private static final int WAITING_BY_TICKS = 20 * 28;
    /** The earliest she may give up: the meal is out of the furnace at about 11 s, then her 30 s of waiting. */
    private static final int GIVES_UP_NOT_BEFORE = 20 * 41;

    private CookDeliveryGameTests() {
    }

    /** The asker stands on a pillar she can't climb (play, 2026-11-28: she never seemed to finish). */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void anAskerOnAPillarIsWaitedForThenTold(GameTestHelper helper) {
        BlockPos pillar = NPC.west(5);
        GameTestWorld.floor(helper);
        GameTestWorld.column(helper, pillar, 3, Blocks.STONE);
        cook(helper, pillar.above(3), (tick, scene) -> { }, (task, scene) -> gaveUp(helper, task));
    }

    /** Walled in with glass: she can see them, can't get there, and does not throw the meal at the glass. */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void anAskerWalledInIsWaitedForThenTold(GameTestHelper helper) {
        BlockPos at = NPC.west(6);
        GameTestWorld.floor(helper);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    GameTestWorld.column(helper, at.offset(dx, 0, dz), 3, Blocks.GLASS);
                }
            }
        }
        helper.setBlock(at.above(2), Blocks.GLASS);
        cook(helper, at, (tick, scene) -> { }, (task, scene) -> {
            gaveUp(helper, task);
            helper.assertTrue(scene.npc().inventory().countItem(Items.COOKED_BEEF) == 1, "the meal is not hers to keep");
        });
    }

    /** Out of reach at first; while she waits the asker comes down onto open ground; she walks over with it. */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void anAskerWhoComesDownWhileSheWaitsGetsTheMeal(GameTestHelper helper) {
        BlockPos pillar = NPC.west(5);
        GameTestWorld.floor(helper);
        GameTestWorld.column(helper, pillar, 3, Blocks.STONE);
        cook(helper, pillar.above(3), (tick, scene) -> {
            if (tick == WAITING_BY_TICKS) {
                helper.assertTrue(scene.npc().inventory().countItem(Items.COOKED_BEEF) == 1, "she is not holding the meal");
                // Six blocks off, on the floor: she has to walk again, not just toss it.
                Vec3 open = scene.npc().position().add(0, 0, 6);
                scene.player().moveTo(open.x, open.y, open.z);
            }
        }, (task, scene) -> handedOver(helper, task, scene.player()));
    }

    /** Reachable round a wall whose only gap is far to the side: the detour leads away from them first. */
    @GameTest(template = "empty", timeoutTicks = ENDS_BY_TICKS + 200)
    public static void anAskerBehindALongDetourIsReached(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        int wallX = NPC.getX() - 2;
        for (int z = 1; z < GameTestWorld.SIZE - 1; z++) {
            if (Math.abs(z - (NPC.getZ() + 13)) > 1) {
                GameTestWorld.column(helper, new BlockPos(wallX, 1, z), 3, Blocks.STONE);
            }
        }
        cook(helper, NPC.west(4), (tick, scene) -> { }, (task, scene) -> handedOver(helper, task, scene.player()));
    }

    private record Scene(PlasticNpc npc, ServerPlayer player) {
    }

    private interface During {
        void at(int tick, Scene scene);
    }

    private static void gaveUp(GameTestHelper helper, CookTask task) {
        helper.assertTrue(task.result() == SkillResultCode.ASKER_OUT_OF_REACH, "ended with " + task.result());
        helper.assertTrue(helper.getTick() >= GIVES_UP_NOT_BEFORE, "she did not wait 30 s: ended at " + helper.getTick());
        helper.assertTrue(helper.getTick() <= ENDS_BY_TICKS, "she gave up only after " + helper.getTick() + " ticks");
    }

    private static void handedOver(GameTestHelper helper, CookTask task, ServerPlayer player) {
        helper.assertTrue(task.result() == SkillResultCode.SUCCESS, "ended with " + task.result());
        helper.assertTrue(GameTestWorld.given(player, Items.COOKED_BEEF) == 1, "the meal was not handed over");
    }

    /** One beef and one coal on her, a furnace beside her, the asker where the test puts them; runs to the end. */
    private static void cook(GameTestHelper helper, BlockPos asker, During during, BiConsumer<CookTask, Scene> check) {
        helper.setBlock(NPC.east(2), Blocks.FURNACE);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.BEEF, 1));
        npc.inventory().setItem(1, new ItemStack(Items.COAL, 1));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "cook-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(asker));
        player.moveTo(at.x, at.y, at.z);
        Scene scene = new Scene(npc, player);
        CookTask[] task = new CookTask[1];
        helper.onEachTick(() -> {
            int tick = (int) helper.getTick();
            if (tick < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = CookTask.start(player, new PlasticNpcHandle(npc), 1L);
                helper.assertTrue(start.started(), "cooking did not start: " + start.failure());
                task[0] = (CookTask) start.task();
                return;
            }
            during.at(tick, scene);
            if (task[0].tick()) {
                check.accept(task[0], scene);
                helper.succeed();
            } else if (tick > ENDS_BY_TICKS) {
                helper.fail("still going after " + tick + " ticks");
            }
        });
    }
}
