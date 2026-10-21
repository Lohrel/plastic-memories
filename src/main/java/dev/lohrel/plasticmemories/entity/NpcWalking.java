package dev.lohrel.plasticmemories.entity;

import javax.annotation.Nullable;
import dev.lohrel.plasticmemories.server.NpcDoors;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

/**
 * She gets about as a player does (ADR 027 §1): the game's own pathfinding and steering, with what a
 * player does that the game's mobs do not. A closed fence gate is the wooden door it is to a player (to
 * the game's mobs it is a fence), and she opens it (PlasticNpc.PassDoors). A ladder or a vine is a way up
 * and down: she climbs it as a player holding jump, and climbs down it as a player letting go, straight
 * and in its middle so as not to step off it.
 */
final class NpcWalking {
    /** Within this of the middle of a ladder's column (squared), her next step is straight up or down it. */
    private static final double IN_THE_COLUMN_SQUARED = 0.5 * 0.5;
    /** How much of the way to the middle of the column she is drawn in a tick while climbing. */
    private static final double TO_THE_MIDDLE = 0.5;

    private NpcWalking() {
    }

    /** The game's walking navigation, with her pathfinder, which keeps to her way on a ladder as on the ground. */
    static PathNavigation navigation(Mob body, Level level) {
        GroundPathNavigation navigation = new GroundPathNavigation(body, level) {
            @Override
            protected PathFinder createPathFinder(int maxVisitedNodes) {
                nodeEvaluator = new Nodes();
                nodeEvaluator.setCanPassDoors(true);
                return new PathFinder(nodeEvaluator, maxVisitedNodes);
            }

            // Off the ground the game stops following a way; holding a ladder, she follows it step by step.
            @Override
            protected boolean canUpdatePath() {
                return super.canUpdatePath() || mob.onClimbable();
            }

            // A step on a ladder or vine is where she holds it, not the floor at its foot.
            @Override
            protected double getGroundY(Vec3 at) {
                return climbable(this.level, BlockPos.containing(at), mob) ? at.y : super.getGroundY(at);
            }
        };
        navigation.setCanOpenDoors(true);
        return navigation;
    }

    /**
     * A ladder or a vine, or whatever a mod makes one (isLadder), as a player climbs it; not scaffolding,
     * yet (down it a player sneaks). The block is read from {@code level}, for her pathfinder the region it
     * plans in; isLadder is given the world, as a region is not one.
     */
    static boolean climbable(BlockGetter level, BlockPos pos, @Nullable Mob body) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.is(Blocks.SCAFFOLDING)) {
            return false;
        }
        LevelReader reader = level instanceof LevelReader own ? own : body != null ? body.level() : null;
        if (reader == null) {
            return state.is(BlockTags.CLIMBABLE);
        }
        // A shut hatch over a ladder is part of it: she opens it on her way (PlasticNpc.PassDoors).
        return state.isLadder(reader, pos, body) || NpcDoors.hatch(reader, pos, state, body);
    }

    /** The game's walking pathfinder, with a player's gates, ladders and vines. */
    private static final class Nodes extends WalkNodeEvaluator {
        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = context.level().getBlockState(pos);
            if (state.getBlock() instanceof FenceGateBlock && !state.getValue(FenceGateBlock.OPEN)) {
                return PathType.DOOR_WOOD_CLOSED;
            }
            PathType type = super.getPathType(context, x, y, z);
            // A ladder or vine with more of it below is somewhere to be, as a floor; its lowest block over a drop
            // or water is not, as from it she would only slide off (climb still reaches it from below).
            if (type == PathType.OPEN && climbable(context.level(), pos, mob)
                    && climbable(context.level(), pos.below(), mob)) {
                return PathType.WALKABLE;
            }
            return type;
        }

        /** Where she holds a ladder or vine is her floor there, as the game counts floors for steps and jumps. */
        @Override
        protected double getFloorLevel(BlockPos pos) {
            return climbable(currentContext.level(), pos, mob) ? pos.getY() : super.getFloorLevel(pos);
        }

        /**
         * Holding on, she sets out from where she holds, not from the ground at the ladder's foot; under
         * water from where she floats up to, as the game starts a swimmer.
         */
        @Override
        public Node getStart() {
            BlockPos at = mob.blockPosition();
            return climbable(currentContext.level(), at, mob) && currentContext.level().getFluidState(at).isEmpty()
                    ? getStartNode(at) : super.getStart();
        }

        /** The game's steps, and up a ladder or vine above her (from it or its foot), and down one below her. */
        @Override
        public int getNeighbors(Node[] neighbors, Node node) {
            int count = super.getNeighbors(neighbors, node);
            count = climb(neighbors, count, node, node.y + 1);
            return climb(neighbors, count, node, node.y - 1);
        }

        private int climb(Node[] neighbors, int count, Node from, int y) {
            BlockPos at = new BlockPos(from.x, y, from.z);
            // Under water a ladder is water: she floats there, she does not climb.
            if (!climbable(currentContext.level(), at, mob) || !currentContext.level().getFluidState(at).isEmpty()) {
                return count;
            }
            // Her whole body must fit there: a ladder through a low gap is no way.
            PathType type = getCachedPathType(from.x, y, from.z);
            float malus = mob.getPathfindingMalus(type);
            if (malus < 0.0f) {
                return count;
            }
            Node to = getNode(from.x, y, from.z);
            to.type = type;
            to.costMalus = Math.max(to.costMalus, malus);
            if (isNeighborValid(to, from)) {
                neighbors[count++] = to;
            }
            return count;
        }
    }

    /**
     * The game's steering, and on a ladder or vine a player's climbing: straight up or down it in its
     * middle, holding jump to go up and letting go to go down; stopped on it, holding on. Out of it she
     * walks: out at its top still holding jump, so she climbs on as she steps out; off its foot or side
     * without the hop the game's mobs make on a ladder, which would lift her and drop her further.
     */
    static final class Steering extends MoveControl {
        Steering(Mob body) {
            super(body);
        }

        @Override
        public void tick() {
            boolean holding = mob.onClimbable();
            // A jump that caught a ladder above her ends there: the game would wait for a landing that never comes.
            if (holding && operation == Operation.JUMPING) {
                operation = mob.getNavigation().isDone() ? Operation.WAIT : Operation.MOVE_TO;
            }
            if (!holding || operation != Operation.MOVE_TO) {
                super.tick();
                if (holding && operation == Operation.WAIT && !mob.onGround()) {
                    holdOn();
                }
                return;
            }
            operation = Operation.WAIT;
            double dx = wantedX - mob.getX();
            double dz = wantedZ - mob.getZ();
            double dy = wantedY - mob.getY();
            // Her walking pace, which the navigation's checks for no headway go by, even where she takes no step.
            mob.setSpeed((float) (speedModifier * mob.getAttributeValue(Attributes.MOVEMENT_SPEED)));
            if (dx * dx + dz * dz < IN_THE_COLUMN_SQUARED) {
                // No step, as one into the ladder's wall would climb her; drawn to its middle, unless a blow is
                // throwing her off it.
                mob.setZza(0.0f);
                mob.setXxa(0.0f);
                if (mob.hurtTime == 0) {
                    Vec3 motion = mob.getDeltaMovement();
                    mob.setDeltaMovement(dx * TO_THE_MIDDLE, motion.y, dz * TO_THE_MIDDLE);
                }
                if (dy > 0.0) {
                    mob.getJumpControl().jump();
                }
            } else {
                float facing = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
                mob.setYRot(rotlerp(mob.getYRot(), facing, 90.0f));
                if (dy > mob.maxUpStep()) {
                    mob.getJumpControl().jump();
                }
            }
        }

        /** Stopped on a ladder or vine, she holds on where she is, as a player sneaking on one does. */
        private void holdOn() {
            Vec3 motion = mob.getDeltaMovement();
            if (motion.y < 0.0) {
                mob.setDeltaMovement(motion.x, 0.0, motion.z);
            }
        }
    }
}
