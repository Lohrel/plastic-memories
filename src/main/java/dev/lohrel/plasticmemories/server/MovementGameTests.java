package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** She gets about as a player does (ADR 027 §1), in a world: run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MovementGameTests {
    private static final int LANDING_TICKS = 10;
    /** The way out of the room she starts in, on its east side. */
    private static final BlockPos WAY_OUT = NPC.east(2);
    /** Where she is sent: outside, beyond the way out. */
    private static final BlockPos OUTSIDE = NPC.east(6);
    /** How high the tower she climbs is. */
    private static final int TOWER = 5;
    /** On top of the tower, a step in from the ladder. */
    private static final BlockPos ON_TOP = NPC.offset(3, TOWER, 0);
    /** At the tower's foot, a step out from the ladder. */
    private static final BlockPos AT_THE_FOOT = NPC.west();

    private MovementGameTests() {
    }

    /** A wooden door in her way she opens, and once past it and out of the doorway, closes behind her. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void sheOpensADoorInHerWayAndClosesIt(GameTestHelper helper) {
        floor(helper);
        room(helper, Blocks.STONE);
        door(helper, Blocks.OAK_DOOR);
        walkOut(helper, entity -> helper.runAfterDelay(20, () -> {
            helper.assertTrue(!helper.getBlockState(WAY_OUT).getValue(DoorBlock.OPEN), "the door was left open");
            helper.succeed();
        }));
    }

    /** A fence gate is a door to her, as to a player: through it, and shut behind her. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void sheOpensAGateInHerWayAndClosesIt(GameTestHelper helper) {
        floor(helper);
        room(helper, Blocks.OAK_FENCE);
        helper.setBlock(WAY_OUT, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST));
        walkOut(helper, entity -> helper.runAfterDelay(20, () -> {
            helper.assertTrue(!helper.getBlockState(WAY_OUT).getValue(FenceGateBlock.OPEN), "the gate was left open");
            helper.succeed();
        }));
    }

    /** Someone coming through after her: the door she opened stays open for them, and closes once they are gone. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void aDoorStaysOpenForSomeoneComingThrough(GameTestHelper helper) {
        floor(helper);
        room(helper, Blocks.STONE);
        door(helper, Blocks.OAK_DOOR);
        // A player in the world, who never joined the server: no join handler (MCA's) runs for it.
        net.minecraft.world.entity.player.Player behind = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        Vec3 inside = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.north()));
        behind.moveTo(inside.x, inside.y, inside.z);
        helper.getLevel().addFreshEntity(behind);
        walkOut(helper, entity -> helper.runAfterDelay(20, () -> {
            helper.assertTrue(helper.getBlockState(WAY_OUT).getValue(DoorBlock.OPEN), "shut in their face");
            behind.discard();
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(!helper.getBlockState(WAY_OUT).getValue(DoorBlock.OPEN), "left open once they were gone");
                helper.succeed();
            });
        }));
    }

    /** Taken across the world in a moment (a teleport) while running: no walk, and no tiredness from it. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void aTeleportIsNoSprint(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        // Told to hurry, so she runs, and still does after the jump: it is measured while she runs.
        ServerPlayer player = asker(helper, NPC.east(18));
        PlasticNpcHandle handle = new PlasticNpcHandle(entity);
        helper.runAfterDelay(LANDING_TICKS, () -> ServerSkillTasks.start(player, handle, SkillId.WAVE, 1L, "", true));
        boolean[] jumped = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() <= LANDING_TICKS || jumped[0] || !entity.isSprinting()) {
                return;
            }
            jumped[0] = true;
            float before = entity.food().exhaustion();
            entity.teleportTo(entity.getX() - 5, entity.getY(), entity.getZ());
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(entity.isSprinting(), "she stopped running, so the jump was never measured");
                helper.assertTrue(entity.food().exhaustion() - before < 0.5f, "the teleport tired her by "
                        + (entity.food().exhaustion() - before));
                ServerSkillTasks.start(player, handle, SkillId.STOP, 2L, "");
                helper.succeed();
            });
        });
    }

    /** No hand opens an iron door: shut in, she stays in. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void anIronDoorKeepsHerIn(GameTestHelper helper) {
        floor(helper);
        room(helper, Blocks.STONE);
        door(helper, Blocks.IRON_DOOR);
        stayIn(helper, null, () -> { });
    }

    /** A door the player she acts for may not open (a claim's refusal, in her owner's name) stays shut. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void aDoorHerOwnerMayNotOpenStaysShut(GameTestHelper helper) {
        floor(helper);
        room(helper, Blocks.STONE);
        door(helper, Blocks.OAK_DOOR);
        UUID owner = UUID.randomUUID();
        int[] asked = new int[1];
        Consumer<PlayerInteractEvent.RightClickBlock> claim = event -> {
            if (event.getEntity().getUUID().equals(owner)) {
                asked[0]++;
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(claim);
        stayIn(helper, owner, () -> {
            NeoForge.EVENT_BUS.unregister(claim);
            // Asked once and left be for a while, not every tick she stands at it.
            helper.assertTrue(asked[0] >= 1 && asked[0] <= 3, "the door was tried " + asked[0] + " times");
        });
    }

    /** A chore, however far, is walked, as a person goes about one (ADR 033 §1). */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void sheWalksToAChore(GameTestHelper helper) {
        floor(helper);
        paceTest(helper, 20, false, (entity, ran) -> helper.assertTrue(!ran, "she ran when nobody said to hurry"));
    }

    /** Told to hurry, she runs, and it tires her as it tires a player (ADR 033 §1). */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void toldToHurrySheRuns(GameTestHelper helper) {
        floor(helper);
        paceTest(helper, 20, true, (entity, ran) -> {
            helper.assertTrue(ran, "she walked though told to hurry");
            helper.assertTrue(entity.food().exhaustion() > 0.3f, "running did not tire her: "
                    + entity.food().exhaustion());
        });
    }

    /** Too hungry to run (6 or less), as a player is: hurried or not, she walks. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void tooHungryToRunSheWalks(GameTestHelper helper) {
        floor(helper);
        paceTest(helper, 6, true, (entity, ran) -> helper.assertTrue(!ran, "she ran on 6 food"));
    }

    /** Following a player who sprints, she runs to keep up (ADR 033 §1). */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void sheRunsWithASprintingPlayer(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = asker(helper, NPC.east(14));
        player.setSprinting(true);
        PlasticNpcHandle handle = new PlasticNpcHandle(entity);
        helper.runAfterDelay(LANDING_TICKS, () -> ServerSkillTasks.start(player, handle, SkillId.FOLLOW, 1L, ""));
        helper.onEachTick(() -> {
            if (helper.getTick() > LANDING_TICKS && entity.isSprinting()) {
                ServerSkillTasks.start(player, handle, SkillId.STOP, 2L, "");
                helper.succeed();
            }
        });
    }

    /** A monster close by is danger: she runs from it, task or not (ADR 033 §1). */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void sheRunsFromAMonster(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, NPC.east(3));
        zombie.setNoAi(true);
        helper.onEachTick(() -> {
            if (entity.isSprinting()) {
                helper.succeed();
            }
        });
    }

    /** A ladder is a way up for her, as for a player: she climbs it and steps out on top. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void sheClimbsALadderUp(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder());
        climb(helper, NPC, ON_TOP, entity -> helper.succeed());
    }

    /** And a way down: she climbs down it, a step at a time, rather than letting go at the top. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void sheClimbsALadderDown(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder());
        climb(helper, ON_TOP, AT_THE_FOOT, entity -> helper.succeed());
    }

    /**
     * Down through a hole in a floor, come to from the side the ladder faces and far to go, so sprinting:
     * she does not walk on into the ladder, which would climb her back up, but lets go and climbs down.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void sheClimbsDownALadderThroughAFloor(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder());
        // A floor on the ladder's side, level with the tower's top, open only where the ladder comes up,
        // and walled beside the hole: she comes to it facing the ladder's wall.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 1 || dz != 0) {
                    helper.setBlock(NPC.offset(dx, TOWER - 1, dz), Blocks.STONE);
                }
            }
        }
        for (int y = TOWER; y < TOWER + 2; y++) {
            helper.setBlock(NPC.offset(1, y, -1), Blocks.STONE);
            helper.setBlock(NPC.offset(1, y, 1), Blocks.STONE);
        }
        climb(helper, NPC.offset(-1, TOWER, 0), NPC.west(8), entity -> helper.succeed());
    }

    /**
     * Starting down a ladder in a shaft facing its wall, in a hurry: she lets go and goes down. Walking on
     * would push her into the ladder, and that climbs her back up.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void facingTheLadderSheStillClimbsDown(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder());
        // Open only at its foot: no stepping off it on the way down.
        shaft(helper, 2);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC.offset(1, TOWER - 1, 0));
        entity.inventoryOpened();
        // East, where the ladder's wall is.
        entity.setYRot(-90.0f);
        entity.setYBodyRot(-90.0f);
        entity.setYHeadRot(-90.0f);
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.west(8)));
        boolean[] done = new boolean[1];
        float[] lowest = {entity.getHealth()};
        helper.onEachTick(() -> {
            if (done[0]) {
                return;
            }
            lowest[0] = Math.min(lowest[0], entity.getHealth());
            if (entity.getNavigation().isDone()) {
                entity.getNavigation().moveTo(target.x, target.y, target.z, 1.0);
            }
            if (entity.onGround() && entity.position().distanceToSqr(target) < 1.5 * 1.5) {
                done[0] = true;
                helper.assertTrue(lowest[0] == entity.getMaxHealth(), "she fell: health down to " + lowest[0]);
                entity.inventoryClosed();
                helper.succeed();
            }
        });
    }

    /** Vines up a wall are a way up too. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void sheClimbsVinesUp(GameTestHelper helper) {
        floor(helper);
        tower(helper, vine());
        climb(helper, NPC, ON_TOP, entity -> helper.succeed());
    }

    /** And down. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void sheClimbsVinesDown(GameTestHelper helper) {
        floor(helper);
        tower(helper, vine());
        climb(helper, ON_TOP, AT_THE_FOOT, entity -> helper.succeed());
    }

    /**
     * Vines that start above her head, as they do over a fern: she jumps to them and climbs on. She comes
     * to them along the wall, not facing it, so only climbing gets her up.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void sheCatchesVinesAboveHerHead(GameTestHelper helper) {
        floor(helper);
        tower(helper, vine(), 1);
        climb(helper, NPC.offset(1, 0, -3), ON_TOP, entity -> helper.succeed());
    }

    /**
     * The lowest block of a vine hanging over a drop (or water, or lava) is no floor: from it she would only
     * slide off. With her way's end out of reach, it must not end there either, though nearest to it.
     */
    @GameTest(template = "empty")
    public static void aVinesTipOverADropIsNoFloor(GameTestHelper helper) {
        floor(helper);
        // Two ledges four high, a gap between too wide to cross and too deep to drop into.
        for (int dx = -4; dx <= 7; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx != 2 && dx != 3) {
                    helper.setBlock(NPC.offset(dx, 3, dz), Blocks.STONE);
                }
            }
        }
        // In the gap a pillar, with vines down its side ending level with her ledge.
        BlockPos tip = NPC.offset(2, 4, 0);
        for (int y = 0; y <= 5; y++) {
            helper.setBlock(NPC.offset(2, y, 1), Blocks.STONE);
        }
        helper.setBlock(tip.above(), Blocks.VINE.defaultBlockState().setValue(VineBlock.SOUTH, true));
        helper.setBlock(tip, Blocks.VINE.defaultBlockState().setValue(VineBlock.SOUTH, true));
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC.above(4));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            Path path = entity.getNavigation().createPath(helper.absolutePos(NPC.offset(6, 4, 0)), 0);
            helper.assertTrue(path != null, "no way planned at all");
            for (int index = 0; index < path.getNodeCount(); index++) {
                helper.assertTrue(!path.getNode(index).asBlockPos().equals(helper.absolutePos(tip)),
                        "her way steps out onto the vine's tip");
            }
            helper.succeed();
        });
    }

    /** A ladder under water is water to her: her way does not go down it, as she would only float up. */
    @GameTest(template = "empty")
    public static void aFloodedLadderIsNoWayDown(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder().setValue(LadderBlock.WATERLOGGED, true), 0);
        shaft(helper, 0);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), ON_TOP);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            Path path = entity.getNavigation().createPath(helper.absolutePos(NPC.east()), 0);
            BlockPos underWater = helper.absolutePos(NPC.offset(1, TOWER - 2, 0));
            for (int index = 0; path != null && index < path.getNodeCount(); index++) {
                BlockPos at = path.getNode(index).asBlockPos();
                helper.assertTrue(at.getX() != underWater.getX() || at.getZ() != underWater.getZ()
                        || at.getY() > underWater.getY(), "her way goes down the flooded ladder");
            }
            helper.succeed();
        });
    }

    /**
     * A ladder blocked after her way up it was planned, unknown to the pathfinder: making no headway, she
     * gives the way up, as the game's mobs do.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void blockedOnALadderSheGivesUp(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder(), 0);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventoryOpened();
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(ON_TOP));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            helper.assertTrue(entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6), "no way up");
            // Set with no block update, so no navigation hears of it and plans again.
            helper.getLevel().setBlock(helper.absolutePos(NPC.offset(1, 2, 0)), Blocks.STONE.defaultBlockState(), 0);
        });
        helper.onEachTick(() -> {
            if (helper.getTick() > LANDING_TICKS + 1 && entity.getNavigation().isDone()) {
                entity.inventoryClosed();
                helper.succeed();
            }
        });
    }

    /** A blow knocks her off a ladder, as it would a player: she does not cling to it against the blow. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void aBlowKnocksHerOffALadder(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder(), 0);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventoryOpened();
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(ON_TOP));
        double ground = helper.absoluteVec(Vec3.atBottomCenterOf(NPC)).y;
        double offTheLadder = helper.absoluteVec(Vec3.atLowerCornerOf(NPC.east())).x;
        long[] hit = {-1};
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (hit[0] < 0) {
                if (entity.getNavigation().isDone()) {
                    entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6);
                }
                if (entity.onClimbable() && entity.getY() > ground + 2.0) {
                    // A blow from the east: hurt, and thrown west, off the ladder's wall.
                    entity.hurtTime = 10;
                    entity.knockback(0.4, 1.0, 0.0);
                    hit[0] = helper.getTick();
                }
                return;
            }
            if (entity.getX() < offTheLadder) {
                entity.inventoryClosed();
                helper.succeed();
            } else {
                helper.assertTrue(helper.getTick() < hit[0] + 10, "she clung on to the ladder through the blow");
            }
        });
    }

    /** Her way ending on a ladder, she holds on where she stopped, as a player sneaking on one does. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void stoppedOnALadderSheHoldsOn(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder(), 0);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventoryOpened();
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.offset(1, TOWER - 1, 0)));
        double ground = helper.absoluteVec(Vec3.atBottomCenterOf(NPC)).y;
        double[] stoppedAt = new double[1];
        long[] stopped = {-1};
        helper.runAfterDelay(LANDING_TICKS, () -> helper.assertTrue(
                entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6), "no way up the ladder"));
        helper.onEachTick(() -> {
            if (helper.getTick() <= LANDING_TICKS + 1) {
                return;
            }
            if (stopped[0] < 0) {
                if (entity.getNavigation().isDone()) {
                    stoppedAt[0] = entity.getY();
                    stopped[0] = helper.getTick();
                }
                return;
            }
            if (helper.getTick() >= stopped[0] + 40) {
                helper.assertTrue(stoppedAt[0] > ground + 1.0, "her way ended at the ladder's foot");
                helper.assertTrue(entity.getY() > stoppedAt[0] - 0.3, "she slid down from "
                        + (stoppedAt[0] - ground) + " to " + (entity.getY() - ground));
                entity.inventoryClosed();
                helper.succeed();
            }
        });
    }

    /**
     * Holding on halfway up a ladder when a skill sends her on, by its own navigator (which plans only
     * where her pathfinder can): she goes on from where she holds, not hanging there.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void heldOnALadderASkillSendsHerOn(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder(), 0);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC.offset(1, 2, 0));
        entity.inventoryOpened();
        NpcNavigator navigator = new NpcNavigator(entity, 0.6);
        BlockPos top = helper.absolutePos(ON_TOP);
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            navigator.walkTo(top, helper.getLevel().getGameTime());
            if (entity.onGround() && entity.position().distanceToSqr(Vec3.atBottomCenterOf(top)) < 1.5 * 1.5) {
                navigator.stop();
                entity.inventoryClosed();
                helper.succeed();
            }
        });
    }

    /** Holding on to a ladder, whether she can get somewhere is planned, not guessed: a walled-in spot is not. */
    @GameTest(template = "empty")
    public static void onALadderWhatSheCannotReachIsKnown(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder(), 0);
        BlockPos shut = NPC.west(10);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int y = 0; y < 3; y++) {
                    if (dx != 0 || dz != 0) {
                        helper.setBlock(shut.offset(dx, y, dz), Blocks.STONE);
                    }
                }
            }
        }
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC.offset(1, 2, 0));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            helper.assertTrue(entity.onClimbable() && !entity.onGround(), "she is not holding on to the ladder");
            helper.assertTrue(!ReachableTargets.reachable(entity, helper.absolutePos(shut),
                    ReachableTargets.Arrival.within(1)), "a walled-in spot counts as one she can reach");
            helper.succeed();
        });
    }

    /** At the foot of a flooded ladder her way starts where she floats, at the surface, not under water. */
    @GameTest(template = "empty")
    public static void inAFloodedShaftHerWayStartsAtTheSurface(GameTestHelper helper) {
        floor(helper);
        tower(helper, ladder().setValue(LadderBlock.WATERLOGGED, true), 0);
        shaft(helper, 0);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC.east());
        helper.runAfterDelay(2, () -> {
            Path path = entity.getNavigation().createPath(helper.absolutePos(ON_TOP), 0);
            helper.assertTrue(path != null, "no way planned at all");
            int surface = helper.absolutePos(NPC.offset(1, TOWER - 1, 0)).getY();
            helper.assertTrue(path.getNode(0).y >= surface, "her way starts " + (surface - path.getNode(0).y)
                    + " blocks under water");
            helper.succeed();
        });
    }

    /** A hatch shut over her ladder: she opens it as she comes up, climbs through, and shuts it behind her. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void sheOpensAHatchToClimbUpAndClosesIt(GameTestHelper helper) {
        floor(helper);
        climbThroughAHatch(helper, Half.TOP);
    }

    /** A hatch hung low in its block, its underside a full block above the top rung: still in her reach. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void sheOpensALowHatchToClimbUp(GameTestHelper helper) {
        floor(helper);
        climbThroughAHatch(helper, Half.BOTTOM);
    }

    /** Up through a hatch, which she opens by its underside, as a player below it would, and shuts behind her. */
    private static void climbThroughAHatch(GameTestHelper helper, Half half) {
        BlockPos hatch = hatchedLadder(helper, Blocks.OAK_TRAPDOOR, Direction.WEST, half);
        java.util.List<Direction> faces = new java.util.ArrayList<>();
        Consumer<PlayerInteractEvent.RightClickBlock> clicks = clicksOn(helper, hatch, faces);
        climb(helper, NPC, ON_TOP, entity -> {
            // Held, as her idle habits would walk her home, back through the hatch; on across the top, so
            // she is well past it, as a door is shut once two blocks past.
            entity.inventoryOpened();
            Vec3 across = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.offset(4, TOWER, 0)));
            entity.getNavigation().moveTo(across.x, across.y, across.z, 0.6);
            helper.runAfterDelay(40, () -> {
                NeoForge.EVENT_BUS.unregister(clicks);
                helper.assertTrue(!helper.getBlockState(hatch).getValue(TrapDoorBlock.OPEN), "the hatch was left open");
                helper.assertTrue(!faces.isEmpty() && faces.get(0) == Direction.DOWN,
                        "she opened the hatch above her by its faces " + faces + ", not its underside");
                entity.inventoryClosed();
                helper.succeed();
            });
        });
    }

    /** Records the faces her hands click the block on, into {@code faces}; unregister when done. */
    private static Consumer<PlayerInteractEvent.RightClickBlock> clicksOn(GameTestHelper helper, BlockPos block,
                                                                         java.util.List<Direction> faces) {
        BlockPos at = helper.absolutePos(block);
        Consumer<PlayerInteractEvent.RightClickBlock> heard = event -> {
            if (event.getPos().equals(at)) {
                faces.add(event.getFace());
            }
        };
        NeoForge.EVENT_BUS.addListener(heard);
        return heard;
    }

    /** And from above: she opens it, climbs down through it, and shuts it after her. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void sheOpensAHatchToClimbDownAndClosesIt(GameTestHelper helper) {
        floor(helper);
        BlockPos hatch = hatchedLadder(helper, Blocks.OAK_TRAPDOOR, Direction.WEST);
        java.util.List<Direction> faces = new java.util.ArrayList<>();
        Consumer<PlayerInteractEvent.RightClickBlock> clicks = clicksOn(helper, hatch, faces);
        climb(helper, NPC.offset(-1, TOWER, 0), NPC.west(8), entity -> {
            // Held, as her idle habits would walk her home, back through the hatch.
            entity.inventoryOpened();
            helper.runAfterDelay(20, () -> {
                NeoForge.EVENT_BUS.unregister(clicks);
                helper.assertTrue(!helper.getBlockState(hatch).getValue(TrapDoorBlock.OPEN), "the hatch was left open");
                helper.assertTrue(!faces.isEmpty() && faces.get(0) == Direction.UP,
                        "she opened the hatch below her by its faces " + faces + ", not its top");
                entity.inventoryClosed();
                helper.succeed();
            });
        });
    }

    /** An iron hatch no hand opens: below it, she stays below. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void anIronHatchIsALid(GameTestHelper helper) {
        floor(helper);
        stayBelow(helper, hatchedLadder(helper, Blocks.IRON_TRAPDOOR, Direction.WEST));
    }

    /** A hatch facing another way than its ladder, which open would be no part of it (the game's rule): a lid. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void aHatchFacingAwayFromItsLadderIsALid(GameTestHelper helper) {
        floor(helper);
        stayBelow(helper, hatchedLadder(helper, Blocks.OAK_TRAPDOOR, Direction.NORTH));
    }

    /** A trapdoor lying shut on the floor in her way is floor to her, as to a player: she walks over it. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void sheWalksOverATrapdoorWithoutOpeningIt(GameTestHelper helper) {
        floor(helper);
        BlockPos trapdoor = NPC.east(2);
        // A corridor, so her way crosses it.
        for (int dx = 1; dx <= 3; dx++) {
            for (int y = 0; y < 2; y++) {
                helper.setBlock(NPC.offset(dx, y, -1), Blocks.STONE);
                helper.setBlock(NPC.offset(dx, y, 1), Blocks.STONE);
            }
        }
        helper.setBlock(trapdoor, Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.WEST));
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventoryOpened();
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(5)));
        boolean[] opened = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            opened[0] |= helper.getBlockState(trapdoor).getValue(TrapDoorBlock.OPEN);
            if (entity.getNavigation().isDone()) {
                entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6);
            }
            if (entity.position().distanceToSqr(target) < 1.5 * 1.5) {
                helper.assertTrue(!opened[0], "she opened the trapdoor she walked over");
                entity.inventoryClosed();
                helper.succeed();
            }
        });
    }

    /**
     * A trapdoor lying shut at the height she walks, over a ladder, which she walks across: floor to her,
     * not a hatch, as her way does not go down through it.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void aTrapdoorOverALadderSheWalksAcrossStaysShut(GameTestHelper helper) {
        floor(helper);
        // A floor three up over a ladder shaft, its hole covered by the trapdoor, and a corridor across it.
        for (int dx = -2; dx <= 5; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                helper.setBlock(NPC.offset(dx, 3, dz), Blocks.STONE);
            }
        }
        for (int y = 0; y < 4; y++) {
            helper.setBlock(NPC.offset(2, y, 0), Blocks.STONE);
            helper.setBlock(NPC.offset(1, y, 0), ladder());
        }
        for (int dx = 0; dx <= 2; dx++) {
            for (int y = 4; y < 6; y++) {
                helper.setBlock(NPC.offset(dx, y, -1), Blocks.STONE);
                helper.setBlock(NPC.offset(dx, y, 1), Blocks.STONE);
            }
        }
        BlockPos trapdoor = NPC.offset(1, 4, 0);
        helper.setBlock(trapdoor, Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.WEST));
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC.offset(-1, 4, 0));
        entity.inventoryOpened();
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.offset(4, 4, 0)));
        boolean[] opened = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            opened[0] |= helper.getBlockState(trapdoor).getValue(TrapDoorBlock.OPEN);
            if (entity.getNavigation().isDone()) {
                entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6);
            }
            if (entity.position().distanceToSqr(target) < 1.5 * 1.5) {
                helper.assertTrue(!opened[0], "she opened the trapdoor she walked across");
                entity.inventoryClosed();
                helper.succeed();
            }
        });
    }

    /** The ladder up the tower ending in a shut hatch, in a floor on its side level with the tower's top. */
    private static BlockPos hatchedLadder(GameTestHelper helper, Block trapdoor, Direction facing) {
        return hatchedLadder(helper, trapdoor, facing, Half.TOP);
    }

    /** The same, the hatch hung in the top or the bottom half of its block. */
    private static BlockPos hatchedLadder(GameTestHelper helper, Block trapdoor, Direction facing, Half half) {
        tower(helper, ladder(), 0);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 1 || dz != 0) {
                    helper.setBlock(NPC.offset(dx, TOWER - 1, dz), Blocks.STONE);
                }
            }
        }
        BlockPos hatch = NPC.offset(1, TOWER - 1, 0);
        helper.setBlock(hatch, trapdoor.defaultBlockState().setValue(TrapDoorBlock.FACING, facing)
                .setValue(TrapDoorBlock.HALF, half));
        return hatch;
    }

    /** Asks her up the ladder again and again; after six seconds she must still be below the hatch, shut. */
    private static void stayBelow(GameTestHelper helper, BlockPos hatch) {
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventoryOpened();
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(ON_TOP));
        helper.onEachTick(() -> {
            if (helper.getTick() >= LANDING_TICKS && entity.getNavigation().isDone()) {
                entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6);
            }
        });
        helper.runAfterDelay(20 * 6, () -> {
            helper.assertTrue(entity.getY() < helper.absoluteVec(Vec3.atBottomCenterOf(hatch)).y, "she got up past the hatch");
            helper.assertTrue(!helper.getBlockState(hatch).getValue(TrapDoorBlock.OPEN), "the hatch was opened");
            entity.inventoryClosed();
            helper.succeed();
        });
    }

    private static BlockState vine() {
        return Blocks.VINE.defaultBlockState().setValue(VineBlock.EAST, true);
    }

    private static BlockState ladder() {
        return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST);
    }

    /** A tower too high to jump onto or down from, with {@code way} up its west side. */
    private static void tower(GameTestHelper helper, BlockState way) {
        tower(helper, way, 0);
    }

    /** The tower, with its way up starting {@code lowest} blocks above the ground. */
    private static void tower(GameTestHelper helper, BlockState way, int lowest) {
        for (int y = 0; y < TOWER; y++) {
            for (int dx = 2; dx <= 4; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    helper.setBlock(NPC.offset(dx, y, dz), Blocks.STONE);
                }
            }
            if (y >= lowest) {
                helper.setBlock(NPC.offset(1, y, 0), way);
            }
        }
    }

    /** Walls round the way up the tower, open on the west below {@code openBelow} as a door at its foot. */
    private static void shaft(GameTestHelper helper, int openBelow) {
        for (int y = 0; y < TOWER; y++) {
            helper.setBlock(NPC.offset(1, y, -1), Blocks.STONE);
            helper.setBlock(NPC.offset(1, y, 1), Blocks.STONE);
            if (y >= openBelow) {
                helper.setBlock(NPC.offset(0, y, 0), Blocks.STONE);
            }
        }
    }

    /**
     * Puts her at {@code from} and sends her to {@code to}, and on arrival, unhurt all the way (no fall),
     * hands her to the check. As a
     * follower is sent after someone moving, she is sent to the spot and the one beside it by turns, every
     * half second: a fresh way each time, planned from wherever she is, on the ladder too.
     */
    private static void climb(GameTestHelper helper, BlockPos from, BlockPos to, Consumer<PlasticNpc> arrived) {
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), from);
        entity.inventoryOpened();
        Vec3 there = helper.absoluteVec(Vec3.atBottomCenterOf(to));
        Vec3 beside = helper.absoluteVec(Vec3.atBottomCenterOf(to.north()));
        boolean[] done = new boolean[1];
        float[] lowest = {entity.getHealth()};
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS || done[0]) {
                return;
            }
            lowest[0] = Math.min(lowest[0], entity.getHealth());
            if (helper.getTick() % 10 == 0 || entity.getNavigation().isDone()) {
                Vec3 target = helper.getTick() % 20 < 10 ? there : beside;
                entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6);
            }
            if (entity.onGround() && entity.position().distanceToSqr(there) < 1.5 * 1.5) {
                done[0] = true;
                entity.getNavigation().stop();
                entity.inventoryClosed();
                helper.assertTrue(lowest[0] == entity.getMaxHealth(), "she fell: health down to " + lowest[0]);
                arrived.accept(entity);
            }
        });
    }

    /** Sends her sixteen blocks east, with this much food, and tells the check whether she ever sprinted. */
    /**
     * Asks her to wave at a player 18 blocks off, hurried or not, and hands the check whether she ran on
     * the way, once she is near enough to wave.
     */
    private static void paceTest(GameTestHelper helper, int food, boolean hurry,
                                 java.util.function.BiConsumer<PlasticNpc, Boolean> check) {
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(food - entity.food().foodLevel(), 0.0f);
        ServerPlayer player = asker(helper, NPC.east(18));
        PlasticNpcHandle handle = new PlasticNpcHandle(entity);
        helper.runAfterDelay(LANDING_TICKS, () -> ServerSkillTasks.start(player, handle, SkillId.WAVE, 1L, "", hurry));
        boolean[] ran = new boolean[1];
        boolean[] done = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() <= LANDING_TICKS || done[0]) {
                return;
            }
            ran[0] |= entity.isSprinting();
            if (entity.distanceToSqr(player) < 7.0 * 7.0) {
                done[0] = true;
                check.accept(entity, ran[0]);
                ServerSkillTasks.start(player, handle, SkillId.STOP, 2L, "");
                helper.succeed();
            }
        });
    }

    /** A player standing at the given spot, to ask her for things. */
    private static ServerPlayer asker(GameTestHelper helper, BlockPos at) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "pace-test"));
        Vec3 where = helper.absoluteVec(Vec3.atBottomCenterOf(at));
        player.moveTo(where.x, where.y, where.z);
        return player;
    }

    /** Sends her out of the room and, once she is outside, hands her to the check. */
    private static void walkOut(GameTestHelper helper, Consumer<PlasticNpc> outside) {
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        // No task sends her: her idle habits are held, as while her things are open, so only this walk moves her.
        entity.inventoryOpened();
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(OUTSIDE));
        boolean[] arrived = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS || arrived[0]) {
                return;
            }
            if (entity.getNavigation().isDone()) {
                entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6);
            }
            if (entity.position().distanceToSqr(target) < 1.5 * 1.5) {
                arrived[0] = true;
                entity.getNavigation().stop();
                outside.accept(entity);
            }
        });
    }

    /** Asks her to walk out; after six seconds she must still be in the room, its door shut. */
    private static void stayIn(GameTestHelper helper, UUID owner, Runnable cleanUp) {
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        if (owner != null) {
            entity.setOwner(owner);
        }
        entity.inventoryOpened();
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(OUTSIDE));
        helper.onEachTick(() -> {
            if (helper.getTick() >= LANDING_TICKS && entity.getNavigation().isDone()) {
                entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6);
            }
        });
        helper.runAfterDelay(20 * 6, () -> {
            cleanUp.run();
            helper.assertTrue(entity.position().x < helper.absoluteVec(Vec3.atBottomCenterOf(WAY_OUT)).x,
                    "she got out");
            helper.assertTrue(!helper.getBlockState(WAY_OUT).getValue(DoorBlock.OPEN), "the door was opened");
            helper.succeed();
        });
    }

    /** A closed room around her, three across inside, walls two high, the way out on the east side. */
    private static void room(GameTestHelper helper, Block wall) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    for (int y = 0; y < 2; y++) {
                        helper.setBlock(NPC.offset(dx, y, dz), wall);
                    }
                }
            }
        }
        helper.setBlock(WAY_OUT.above(), Blocks.AIR);
    }

    /** A door in the way out, closed, opening along the way. */
    private static void door(GameTestHelper helper, Block door) {
        BlockState lower = door.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
        helper.setBlock(WAY_OUT, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(WAY_OUT.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }
}
