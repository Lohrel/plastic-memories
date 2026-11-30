package dev.lohrel.plasticmemories.server;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** She changes for the bath and back (ADR 034 §1): run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BathGameTests {
    private static final BlockPos NPC = GameTestWorld.NPC;
    private static final BlockPos WATER = NPC.east(6);
    private static final BlockPos BEDROOM_CHEST = NPC.west(8);
    private static final int LANDING_TICKS = 10;
    /**
     * The walks, two changes of three seconds and a minute in the water: about 77 s alone, with room for a
     * slow server running every test at once (one run in seven took longer than 110 s).
     */
    private static final int BATH_ENDS_BY = 20 * 150;

    private BathGameTests() {
    }

    /** At home with a bedroom: she changes beside its chest, bathes in her bathwear, and changes back there. */
    @GameTest(template = "empty", timeoutTicks = BATH_ENDS_BY + 100)
    public static void withABedroomSheChangesThere(GameTestHelper helper) {
        Scene scene = scene(helper);
        helper.setBlock(BEDROOM_CHEST, Blocks.CHEST);
        withBathroom(helper, GameTestWorld.home(helper, scene.npc(), scene.player(), HomeArea.BEDROOM,
                BEDROOM_CHEST.west(), BEDROOM_CHEST.east().above(2)));
        bathe(helper, scene, BEDROOM_CHEST);
    }

    /** At home with no bedroom: she changes at the water's edge, before and after. */
    @GameTest(template = "empty", timeoutTicks = BATH_ENDS_BY + 100)
    public static void withNoBedroomSheChangesAtTheWater(GameTestHelper helper) {
        Scene scene = scene(helper);
        withBathroom(helper, GameTestWorld.home(helper, scene.npc(), scene.player(), HomeArea.KITCHEN,
                NPC.north(6), NPC.north(4)));
        bathe(helper, scene, WATER);
    }

    /** At home she bathes in her bathroom's water, not in a pond nearer her outside it (ADR 034 §2). */
    @GameTest(template = "empty")
    public static void atHomeTheBathroomsWaterIsUsed(GameTestHelper helper) {
        Scene scene = scene(helper);
        pond(helper, NPC.north(3));
        withBathroom(helper, GameTestWorld.home(helper, scene.npc(), scene.player(), HomeArea.KITCHEN,
                NPC.south(8), NPC.south(7)));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = BathTask.start(scene.player(), scene.handle(), 1L);
            helper.assertTrue(start.started() && ((BathTask) start.task()).water().equals(helper.absolutePos(WATER)),
                    "not the bathroom's water: " + (start.started() ? ((BathTask) start.task()).water() : start.failure()));
            helper.succeed();
        });
    }

    /**
     * A seat in the bath (a waterlogged slab) beats plain water, and she sits on it, half a block up. (The
     * pool's own rim slabs may take water too, and then are seats as good as this one.)
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 40)
    public static void aSeatInTheBathIsSatOn(GameTestHelper helper) {
        Scene scene = scene(helper);
        NpcTask[] bath = new NpcTask[1];
        BlockPos slab = WATER.east(2);
        helper.setBlock(slab, Blocks.STONE_SLAB.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true));
        withBathroom(helper, GameTestWorld.home(helper, scene.npc(), scene.player(), HomeArea.KITCHEN,
                NPC.south(8), NPC.south(7)));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = BathTask.start(scene.player(), scene.handle(), 1L);
            helper.assertTrue(start.started() && NearbyBathLocator.isSeat(helper.getLevel(), ((BathTask) start.task()).water()),
                    "not a seat: " + (start.started() ? ((BathTask) start.task()).water() : start.failure()));
            ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.BATH, 2L, "");
            bath[0] = ServerSkillTasks.current(scene.npc().getUUID());
        });
        helper.onEachTick(() -> {
            if (!scene.npc().bathing()) {
                endedEarly(helper, scene, bath, "she sat in it");
            }
            if (scene.npc().bathing()) {
                double above = scene.npc().getY() - helper.absolutePos(WATER).getY();
                helper.assertTrue(Math.abs(above - 0.5) < 0.15, "she sits " + above + " above the pool's floor, not on the slab");
                ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.STOP, 3L, "");
                helper.succeed();
            }
        });
    }

    /** No water in the bathroom, a shower marked: she showers (ADR 034 §2.2). */
    @GameTest(template = "empty")
    public static void noWaterButAShowerIsAShower(GameTestHelper helper) {
        Scene scene = scene(helper);
        BlockPos spot = NPC.west(7);
        showerHome(helper, scene, spot, false);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = BathTask.start(scene.player(), scene.handle(), 1L);
            helper.assertTrue(start.started() && ((BathTask) start.task()).shower()
                    && ((BathTask) start.task()).water().equals(helper.absolutePos(spot)), "not the shower: "
                    + (start.started() ? ((BathTask) start.task()).water() : start.failure()));
            helper.succeed();
        });
    }

    /** Water in the bathroom and a shower too: the bath (ADR 034 §2.1). */
    @GameTest(template = "empty")
    public static void waterInTheBathroomBeatsTheShower(GameTestHelper helper) {
        Scene scene = scene(helper);
        showerHome(helper, scene, WATER.south(2), true);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = BathTask.start(scene.player(), scene.handle(), 1L);
            helper.assertTrue(start.started() && !((BathTask) start.task()).shower(), "the shower over the bath: "
                    + (start.started() ? "shower" : start.failure()));
            helper.succeed();
        });
    }

    /** A shower to its end: she stands on the spot in her bathwear, eyes shut, then changes back. */
    @GameTest(template = "empty", timeoutTicks = 20 * 70)
    public static void aShowerIsTakenStanding(GameTestHelper helper) {
        Scene scene = scene(helper);
        BlockPos spot = NPC.west(7);
        showerHome(helper, scene, spot, false);
        Vec3 under = helper.absoluteVec(Vec3.atBottomCenterOf(spot));
        boolean[] showered = new boolean[1];
        helper.runAfterDelay(LANDING_TICKS, () -> ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.BATH, 1L, ""));
        helper.onEachTick(() -> {
            PlasticNpc npc = scene.npc();
            if (npc.bathing()) {
                showered[0] = true;
                helper.assertTrue(npc.inBathwear(), "showering without her bathwear");
                helper.assertTrue(!npc.isPassenger(), "she sat down in the shower");
                helper.assertTrue(npc.position().distanceToSqr(under) <= 1.0, "not under the shower: "
                        + Math.sqrt(npc.position().distanceToSqr(under)));
            }
            if (showered[0] && ServerSkillTasks.current(npc.getUUID()) == null) {
                helper.assertTrue(!npc.inBathwear(), "still in her bathwear after the shower");
                helper.succeed();
            }
        });
    }

    /** Her home, a bathroom round the spot (and the pool too, if asked), the shower marked there. */
    private static void showerHome(GameTestHelper helper, Scene scene, BlockPos spot, boolean poolInBathroom) {
        dev.lohrel.plasticmemories.home.Home home = GameTestWorld.home(helper, scene.npc(), scene.player(),
                HomeArea.BATHROOM, poolInBathroom ? WATER.offset(-2, 0, -2) : spot.offset(-1, 0, -1),
                poolInBathroom ? WATER.offset(2, 2, 2) : spot.offset(1, 2, 1));
        dev.lohrel.plasticmemories.home.HomesSavedData.get(helper.getLevel()).put(home.withShower(helper.absolutePos(spot)));
    }

    /** A bathroom with no water in it, a pond outside: she says the bathroom has no bath. */
    @GameTest(template = "empty")
    public static void aBathroomWithNoWaterIsSaid(GameTestHelper helper) {
        Scene scene = scene(helper);
        dev.lohrel.plasticmemories.home.Home home = GameTestWorld.home(helper, scene.npc(), scene.player(),
                HomeArea.BATHROOM, NPC.west(8), NPC.west(6).above(2));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = BathTask.start(scene.player(), scene.handle(), 1L);
            helper.assertTrue(start.failure() == dev.lohrel.plasticmemories.network.SkillResultCode.NO_BATH,
                    "expected NO_BATH, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** At home with no bathroom marked: she says so, and does not bathe in the pond outside. */
    @GameTest(template = "empty")
    public static void noBathroomMarkedIsSaid(GameTestHelper helper) {
        Scene scene = scene(helper);
        GameTestWorld.home(helper, scene.npc(), scene.player(), HomeArea.BEDROOM, BEDROOM_CHEST.west(),
                BEDROOM_CHEST.east());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult start = BathTask.start(scene.player(), scene.handle(), 1L);
            helper.assertTrue(start.failure() == dev.lohrel.plasticmemories.network.SkillResultCode.BATHROOM_NOT_MARKED,
                    "expected BATHROOM_NOT_MARKED, got " + (start.started() ? "STARTED" : start.failure()));
            helper.succeed();
        });
    }

    /** Called away in her bathwear: she changes back where she is before doing what was asked. */
    @GameTest(template = "empty", timeoutTicks = 20 * 40)
    public static void calledAwaySheChangesBackFirst(GameTestHelper helper) {
        Scene scene = scene(helper);
        NpcTask[] bath = new NpcTask[1];
        helper.runAfterDelay(LANDING_TICKS, () -> {
            ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.BATH, 1L, "");
            bath[0] = ServerSkillTasks.current(scene.npc().getUUID());
        });
        boolean[] calledAway = new boolean[1];
        helper.onEachTick(() -> {
            if (!calledAway[0] && !scene.npc().inBathwear()) {
                endedEarly(helper, scene, bath, "she changed");
            }
            if (calledAway[0] || !scene.npc().inBathwear() || scene.npc().changing()) {
                return;
            }
            calledAway[0] = true;
            ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.FACE_PLAYER, 2L, "");
            ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.FOLLOW, 3L, "");
            helper.assertTrue(ServerSkillTasks.current(scene.npc().getUUID()) instanceof ChangeFirst,
                    "she did not change back first");
            helper.runAfterDelay(2, () -> helper.assertTrue(scene.npc().changing(), "not changing"));
            helper.runAfterDelay(dev.lohrel.plasticmemories.entity.PlasticNpc.CHANGE_TICKS + 5, () -> {
                helper.assertTrue(!scene.npc().inBathwear(), "still in her bathwear");
                ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.STOP, 4L, "");
                helper.succeed();
            });
        });
    }

    /** The bath stopped and nothing else asked: idle, she changes back where she is. */
    @GameTest(template = "empty", timeoutTicks = 20 * 40)
    public static void stoppedSheChangesBackWhenIdle(GameTestHelper helper) {
        Scene scene = scene(helper);
        NpcTask[] bath = new NpcTask[1];
        helper.runAfterDelay(LANDING_TICKS, () -> {
            ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.BATH, 1L, "");
            bath[0] = ServerSkillTasks.current(scene.npc().getUUID());
        });
        boolean[] stopped = new boolean[1];
        helper.onEachTick(() -> {
            if (!stopped[0] && !scene.npc().inBathwear()) {
                endedEarly(helper, scene, bath, "she changed");
            }
            if (!stopped[0] && scene.npc().inBathwear() && !scene.npc().changing()) {
                stopped[0] = true;
                ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.STOP, 2L, "");
                helper.runAfterDelay(dev.lohrel.plasticmemories.entity.PlasticNpc.CHANGE_TICKS + 10, () -> {
                    helper.assertTrue(!scene.npc().inBathwear(), "left in her bathwear");
                    helper.succeed();
                });
            }
        });
    }

    /**
     * Asks for the bath and watches it to its end: in her bathwear by the place she changes, still in it
     * when she sits in the water, and out of it, back at that place, when the bath is over.
     */
    private static void bathe(GameTestHelper helper, Scene scene, BlockPos changesAt) {
        Vec3 spot = helper.absoluteVec(Vec3.atBottomCenterOf(changesAt));
        boolean[] started = new boolean[1];
        boolean[] changedIn = new boolean[1];
        boolean[] bathed = new boolean[1];
        NpcTask[] running = new NpcTask[1];
        helper.runAfterDelay(LANDING_TICKS, () -> {
            // What the request will start, asked first, so a bath that never starts says why.
            TaskStartResult probe = BathTask.start(scene.player(), scene.handle(), 0L);
            helper.assertTrue(probe.started(), "the bath would not start: " + probe.failure() + " with her at "
                    + helper.relativeVec(scene.npc().position()) + ", on the ground " + scene.npc().onGround());
            ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.BATH, 1L, "");
            running[0] = ServerSkillTasks.current(scene.npc().getUUID());
            started[0] = true;
        });
        helper.onEachTick(() -> {
            if (!started[0]) {
                return;
            }
            PlasticNpc npc = scene.npc();
            if (!changedIn[0] && npc.inBathwear()) {
                changedIn[0] = true;
                helper.assertTrue(npc.position().distanceToSqr(spot) <= 3.5 * 3.5,
                        "she changed " + Math.sqrt(npc.position().distanceToSqr(spot)) + " blocks from where she should");
            }
            if (npc.bathing()) {
                bathed[0] = true;
                helper.assertTrue(npc.inBathwear(), "in the water without her bathwear");
            }
            if (!bathed[0] && ServerSkillTasks.current(npc.getUUID()) == null) {
                // Ended before she was ever in the water: say how, rather than wait out the clock.
                helper.fail("the bath ended before she got in: "
                        + (running[0] instanceof BathTask bath ? bath.result() : running[0]) + " at "
                        + helper.relativeVec(npc.position()));
            }
            if (bathed[0] && ServerSkillTasks.current(npc.getUUID()) == null) {
                helper.assertTrue(!npc.inBathwear(), "the bath is over and she is still in her bathwear");
                helper.assertTrue(npc.position().distanceToSqr(spot) <= 4.0 * 4.0,
                        "she changed back " + Math.sqrt(npc.position().distanceToSqr(spot)) + " blocks away");
                helper.succeed();
            }
        });
    }

    private record Scene(PlasticNpc npc, PlasticNpcHandle handle, ServerPlayer player) {
    }

    /** The bath ended before what the test waits for: say how, rather than wait out the clock. */
    private static void endedEarly(GameTestHelper helper, Scene scene, NpcTask[] bath, String waitingFor) {
        if (bath[0] != null && ServerSkillTasks.current(scene.npc().getUUID()) == null) {
            helper.fail("the bath ended before " + waitingFor + ": "
                    + (bath[0] instanceof BathTask task ? task.result() + " going for " + helper.relativePos(task.water())
                    + " " + helper.getLevel().getBlockState(task.water()) : bath[0]) + " at "
                    + helper.relativeVec(scene.npc().position()));
        }
    }

    /** The home, with a bathroom around the scene's bath too. */
    private static void withBathroom(GameTestHelper helper, dev.lohrel.plasticmemories.home.Home home) {
        dev.lohrel.plasticmemories.home.HomesSavedData.get(helper.getLevel()).put(home.withArea(HomeArea.BATHROOM,
                dev.lohrel.plasticmemories.home.HomeBox.of(helper.absolutePos(WATER.offset(-2, 0, -2)),
                        helper.absolutePos(WATER.offset(3, 2, 2)))));
    }

    /** A one-block bath in a slab rim. */
    private static void pond(GameTestHelper helper, BlockPos at) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x != 0 || z != 0) {
                    helper.setBlock(at.offset(x, 0, z), Blocks.STONE_SLAB);
                }
            }
        }
        helper.setBlock(at, Blocks.WATER);
    }

    /** A floor, a one-block bath in a stone rim, the NPC, and a player beside her. */
    private static Scene scene(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        pond(helper, WATER);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "bath-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(3)));
        player.moveTo(at.x, at.y, at.z);
        return new Scene(npc, new PlasticNpcHandle(npc), player);
    }
}
