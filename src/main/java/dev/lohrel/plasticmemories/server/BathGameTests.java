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
    /** The walks, two changes of three seconds and a minute in the water. */
    private static final int BATH_ENDS_BY = 20 * 110;

    private BathGameTests() {
    }

    /** At home with a bedroom: she changes beside its chest, bathes in her bathwear, and changes back there. */
    @GameTest(template = "empty", timeoutTicks = BATH_ENDS_BY + 100)
    public static void withABedroomSheChangesThere(GameTestHelper helper) {
        Scene scene = scene(helper);
        helper.setBlock(BEDROOM_CHEST, Blocks.CHEST);
        GameTestWorld.home(helper, scene.npc(), scene.player(), HomeArea.BEDROOM, BEDROOM_CHEST.west(),
                BEDROOM_CHEST.east().above(2));
        bathe(helper, scene, BEDROOM_CHEST);
    }

    /** At home with no bedroom: she changes at the water's edge, before and after. */
    @GameTest(template = "empty", timeoutTicks = BATH_ENDS_BY + 100)
    public static void withNoBedroomSheChangesAtTheWater(GameTestHelper helper) {
        Scene scene = scene(helper);
        GameTestWorld.home(helper, scene.npc(), scene.player(), HomeArea.KITCHEN, NPC.north(6), NPC.north(4));
        bathe(helper, scene, WATER);
    }

    /** Called away in her bathwear: she changes back where she is before doing what was asked. */
    @GameTest(template = "empty", timeoutTicks = 20 * 40)
    public static void calledAwaySheChangesBackFirst(GameTestHelper helper) {
        Scene scene = scene(helper);
        helper.runAfterDelay(LANDING_TICKS, () -> ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.BATH, 1L, ""));
        boolean[] calledAway = new boolean[1];
        helper.onEachTick(() -> {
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
        helper.runAfterDelay(LANDING_TICKS, () -> ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.BATH, 1L, ""));
        boolean[] stopped = new boolean[1];
        helper.onEachTick(() -> {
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
        helper.runAfterDelay(LANDING_TICKS, () -> {
            ServerSkillTasks.start(scene.player(), scene.handle(), SkillId.BATH, 1L, "");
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

    /** A floor, a one-block bath in a stone rim, the NPC, and a player beside her. */
    private static Scene scene(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x != 0 || z != 0) {
                    helper.setBlock(WATER.offset(x, 0, z), Blocks.STONE_SLAB);
                }
            }
        }
        helper.setBlock(WATER, Blocks.WATER);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "bath-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(3)));
        player.moveTo(at.x, at.y, at.z);
        return new Scene(npc, new PlasticNpcHandle(npc), player);
    }
}
