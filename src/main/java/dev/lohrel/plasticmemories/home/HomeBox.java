package dev.lohrel.plasticmemories.home;

import net.minecraft.core.BlockPos;

/** A box of blocks marked by two opposite corners, whichever is clicked first. Both corners are inside. */
public record HomeBox(BlockPos min, BlockPos max) {
    /** A large house with its garden; past this a "home" would be a claim on the land around it. */
    public static final int MAX_HORIZONTAL = 64;
    public static final int MAX_VERTICAL = 32;

    public HomeBox {
        min = min.immutable();
        max = max.immutable();
        if (min.getX() > max.getX() || min.getY() > max.getY() || min.getZ() > max.getZ()) {
            throw new IllegalArgumentException("A box's min corner must not be past its max corner.");
        }
    }

    public static HomeBox of(BlockPos corner, BlockPos opposite) {
        return new HomeBox(
                new BlockPos(Math.min(corner.getX(), opposite.getX()), Math.min(corner.getY(), opposite.getY()),
                        Math.min(corner.getZ(), opposite.getZ())),
                new BlockPos(Math.max(corner.getX(), opposite.getX()), Math.max(corner.getY(), opposite.getY()),
                        Math.max(corner.getZ(), opposite.getZ())));
    }

    public boolean contains(BlockPos pos) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    public boolean contains(HomeBox other) {
        return contains(other.min) && contains(other.max);
    }

    public boolean overlaps(HomeBox other) {
        return min.getX() <= other.max.getX() && max.getX() >= other.min.getX()
                && min.getY() <= other.max.getY() && max.getY() >= other.min.getY()
                && min.getZ() <= other.max.getZ() && max.getZ() >= other.min.getZ();
    }

    /** Blocks along each side, counting both corners. */
    public boolean withinLimits() {
        return max.getX() - min.getX() + 1 <= MAX_HORIZONTAL && max.getZ() - min.getZ() + 1 <= MAX_HORIZONTAL
                && max.getY() - min.getY() + 1 <= MAX_VERTICAL;
    }
}
