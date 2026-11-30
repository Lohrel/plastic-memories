package dev.lohrel.plasticmemories.server;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Somewhere to sit (ADR 035): run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeatGameTests {
    private static final BlockPos NPC = GameTestWorld.NPC;
    /** The player, a few blocks east of her. */
    private static final BlockPos PLAYER = NPC.east(6);
    private static final int LANDING_TICKS = 10;

    private SeatGameTests() {
    }

    /** Stairs beside the player: she sits on them, facing away from their back, half a block up. */
    @GameTest(template = "empty", timeoutTicks = 20 * 30)
    public static void stairsAreSatOnFacingAwayFromTheirBack(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        BlockPos stairs = PLAYER.north(2);
        helper.setBlock(stairs, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        sitDown(helper, SkillId.SIT, task -> {
            Sitting sitting = task.sitting();
            helper.assertTrue(sitting.chosen().map(seat -> seat.block().equals(helper.absolutePos(stairs))).orElse(false),
                    "not the stairs: " + sitting.chosen());
            helper.assertTrue(Math.abs(Mth.wrapDegrees(sitting.facing() - Direction.SOUTH.toYRot())) < 1,
                    "facing " + sitting.facing() + ", not away from the stairs' back");
        }, npc -> helper.assertTrue(Math.abs(npc.getY() - (helper.absolutePos(stairs).getY() + 0.5)) < 0.15,
                "not up on the step: " + npc.getY()));
    }

    /** A bottom slab: she sits on it, facing the player. */
    @GameTest(template = "empty", timeoutTicks = 20 * 30)
    public static void aSlabIsSatOnFacingThePlayer(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        BlockPos slab = PLAYER.west(2);
        helper.setBlock(slab, Blocks.OAK_SLAB);
        sitDown(helper, SkillId.SIT, task -> {
            helper.assertTrue(task.sitting().chosen().map(seat -> seat.block().equals(helper.absolutePos(slab)))
                    .orElse(false), "not the slab: " + task.sitting().chosen());
            Vec3 from = helper.absoluteVec(Vec3.atBottomCenterOf(slab));
            Vec3 to = helper.absoluteVec(Vec3.atBottomCenterOf(PLAYER.south(2)));
            float toPlayer = (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90.0f;
            helper.assertTrue(Math.abs(Mth.wrapDegrees(task.sitting().facing() - toPlayer)) < 3,
                    "facing " + task.sitting().facing() + ", not the player at " + toPlayer);
        }, npc -> { });
    }

    /** A bed: she sits on its long side, facing out. */
    @GameTest(template = "empty", timeoutTicks = 20 * 30)
    public static void aBedsEdgeIsSatOn(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        BlockPos bed = PLAYER.north(2);
        helper.setBlock(bed, Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING,
                Direction.EAST));
        sitDown(helper, SkillId.SIT, task -> {
            helper.assertTrue(task.sitting().chosen().map(seat -> seat.block().equals(helper.absolutePos(bed)))
                    .orElse(false), "not the bed: " + task.sitting().chosen());
            // Along east-west, with the player south of it: she sits on the south side, facing south.
            helper.assertTrue(Math.abs(Mth.wrapDegrees(task.sitting().facing() - Direction.SOUTH.toYRot())) < 1,
                    "facing " + task.sitting().facing() + ", not out from the bed's side");
        }, npc -> { });
    }

    /** A seat someone is on is not hers: the free one, though farther. */
    @GameTest(template = "empty", timeoutTicks = 20 * 30)
    public static void anOccupiedSeatIsPassedOver(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        BlockPos taken = PLAYER.west(1);
        BlockPos free = PLAYER.west(4);
        helper.setBlock(taken, Blocks.OAK_SLAB);
        helper.setBlock(free, Blocks.OAK_SLAB);
        Pig pig = helper.spawn(EntityType.PIG, taken.above());
        pig.setNoAi(true);
        sitDown(helper, SkillId.SIT, task -> helper.assertTrue(task.sitting().chosen()
                .map(seat -> seat.block().equals(helper.absolutePos(free))).orElse(false),
                "not the free seat: " + task.sitting().chosen()), npc -> { });
    }

    /** Nowhere to sit: two seconds looking around, then the ground. */
    @GameTest(template = "empty", timeoutTicks = 20 * 30)
    public static void withNoSeatSheLooksAroundThenSitsOnTheGround(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        long[] asked = new long[1];
        helper.runAfterDelay(LANDING_TICKS, () -> asked[0] = helper.getTick());
        sitDown(helper, SkillId.SIT, task -> {
            helper.assertTrue(task.sitting().chosen().isEmpty(), "a seat out of nothing: " + task.sitting().chosen());
            helper.assertTrue(helper.getTick() - asked[0] >= Sitting.LOOK_AROUND_TICKS, "she did not look around first");
        }, npc -> { });
    }

    /** Watching the sky: a seat under stone is passed over for one under glass. */
    @GameTest(template = "empty", timeoutTicks = 20 * 30)
    public static void watchingTheSkyGlassWillDoStoneWillNot(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        BlockPos underStone = PLAYER.west(1);
        BlockPos underGlass = PLAYER.west(4);
        helper.setBlock(underStone, Blocks.OAK_SLAB);
        helper.setBlock(underStone.above(3), Blocks.STONE);
        helper.setBlock(underGlass, Blocks.OAK_SLAB);
        helper.setBlock(underGlass.above(3), Blocks.GLASS);
        sitDown(helper, SkillId.WATCH_SKY, task -> helper.assertTrue(task.sitting().chosen()
                .map(seat -> seat.block().equals(helper.absolutePos(underGlass))).orElse(false),
                "not the seat under glass: " + task.sitting().chosen()), npc -> { });
    }

    /**
     * Seated, with the player walking round to her side: the seat's facing is sent to every player while she
     * sits, and cleared when she stands (ADR 035 §1.6). Each player's game holds her body to it, so only her
     * head turns; that part runs in the client, which a game test does not have: it is seen in play.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 30)
    public static void seatedOnlyHerHeadTurns(GameTestHelper helper) {
        GameTestWorld.floor(helper);
        BlockPos stairs = PLAYER.north(2);
        helper.setBlock(stairs, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "seat-turn"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(PLAYER.south(2)));
        player.moveTo(at.x, at.y, at.z);
        SocialTask[] task = new SocialTask[1];
        long[] seatedAt = new long[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                task[0] = (SocialTask) SocialTask.start(player, new PlasticNpcHandle(npc), SkillId.SIT, 1L).task();
                return;
            }
            if (seatedAt[0] != 0 && helper.getTick() - seatedAt[0] >= 40) {
                // Read before the task holds her again this tick: what the game's own body control left.
                float facing = task[0].sitting().facing();
                helper.assertTrue(Math.abs(Mth.wrapDegrees(npc.yBodyRot - facing)) < 1,
                        "her body turned to " + npc.yBodyRot + " from " + facing);
                helper.assertTrue(npc.seatFacing().isPresent(), "the seat's facing was not sent");
                task[0].abortQuietly();
                helper.assertTrue(npc.seatFacing().isEmpty(), "still held to the seat's facing after standing up");
                helper.succeed();
                return;
            }
            task[0].tick();
            if (!task[0].sitting().seated()) {
                return;
            }
            if (seatedAt[0] == 0) {
                seatedAt[0] = helper.getTick();
                // Round to her side, east of the stairs: 90 degrees off where she faces (south).
                Vec3 side = helper.absoluteVec(Vec3.atBottomCenterOf(stairs.east(3)));
                player.moveTo(side.x, side.y, side.z);
            }
        });
    }

    /** Asks for the sitting gesture and ticks it until she is seated, then hands it to the checks. */
    private static void sitDown(GameTestHelper helper, SkillId skill, Consumer<SocialTask> check,
                                Consumer<PlasticNpc> seated) {
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "seat-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(PLAYER.south(2)));
        player.moveTo(at.x, at.y, at.z);
        SocialTask[] task = new SocialTask[1];
        boolean[] done = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS || done[0]) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = SocialTask.start(player, new PlasticNpcHandle(npc), skill, 1L);
                helper.assertTrue(start.started(), "did not start: " + start.failure());
                task[0] = (SocialTask) start.task();
                return;
            }
            task[0].tick();
            if (task[0].sitting().seated()) {
                done[0] = true;
                helper.assertTrue(npc.isPassenger(), "seated but not sitting");
                check.accept(task[0]);
                // A rider is put in place on the next tick.
                helper.runAfterDelay(3, () -> {
                    seated.accept(npc);
                    task[0].abortQuietly();
                    helper.succeed();
                });
            }
        });
    }
}
