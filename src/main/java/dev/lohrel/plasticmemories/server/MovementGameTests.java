package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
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

    /** Taken across the world in a moment (a teleport) while sprinting: no walk, and no tiredness from it. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void aTeleportIsNoSprint(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventoryOpened();
        // Far to go, so she sprints, and still has after the jump: it is measured while she sprints.
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(18)));
        boolean[] jumped = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS || jumped[0]) {
                return;
            }
            if (entity.getNavigation().isDone()) {
                entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6);
            }
            if (!entity.isSprinting()) {
                return;
            }
            jumped[0] = true;
            float before = entity.food().exhaustion();
            entity.teleportTo(entity.getX() - 10, entity.getY(), entity.getZ());
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(entity.isSprinting(), "she stopped sprinting, so the jump was never measured");
                helper.assertTrue(entity.food().exhaustion() - before < 0.5f, "the teleport tired her by "
                        + (entity.food().exhaustion() - before));
                entity.inventoryClosed();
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

    /** Far to go and well fed, she sprints, as a player does, and it tires her as it tires a player. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void farToGoSheSprints(GameTestHelper helper) {
        floor(helper);
        sprintTest(helper, 20, (entity, sprinted) -> {
            helper.assertTrue(sprinted, "she walked all the way");
            helper.assertTrue(entity.food().exhaustion() > 0.5f, "sprinting did not tire her: "
                    + entity.food().exhaustion());
        });
    }

    /** Too hungry to sprint (6 or less), as a player is: she walks. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void tooHungryToSprintSheWalks(GameTestHelper helper) {
        floor(helper);
        sprintTest(helper, 6, (entity, sprinted) -> helper.assertTrue(!sprinted, "she sprinted on 6 food"));
    }

    /** Sends her sixteen blocks east, with this much food, and tells the check whether she ever sprinted. */
    private static void sprintTest(GameTestHelper helper, int food,
                                   java.util.function.BiConsumer<PlasticNpc, Boolean> check) {
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.food().eat(food - entity.food().foodLevel(), 0.0f);
        entity.inventoryOpened();
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(16)));
        boolean[] sprinted = new boolean[1];
        boolean[] done = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS || done[0]) {
                return;
            }
            if (entity.getNavigation().isDone()) {
                entity.getNavigation().moveTo(target.x, target.y, target.z, 0.6);
            }
            sprinted[0] |= entity.isSprinting();
            if (entity.position().distanceToSqr(target) < 1.5 * 1.5) {
                done[0] = true;
                check.accept(entity, sprinted[0]);
                entity.inventoryClosed();
                helper.succeed();
            }
        });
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
