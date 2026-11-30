package dev.lohrel.plasticmemories.server;


import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import dev.lohrel.plasticmemories.home.HomesSavedData;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Where she looks for a kind of thing, and whether she may open what she finds (ADR 027 §2). Her home
 * organizes: food is kept in the kitchen, the rest in its area, and with no home here she looks around
 * her. It grants nothing: she opens a container only if the player who asked could open it themselves,
 * by the game's rules and the server's protection, checked at the container just before anything moves.
 */
final class HomeContainers {
    /** How far around her she looks with no home here, across and up or down. */
    static final int AROUND = 16;
    static final int AROUND_VERTICAL = 8;
    /**
     * Farther than this from her home, she does not go back for things: she uses what is around her, and
     * says home is too far (ADR 025, amended 2026-11-30). Within it, she walks home whatever its size.
     */
    static final int HOME_REACH = 60;

    private HomeContainers() {
    }

    /** Why there is nowhere to look when she has a home here but has not been shown that area of it. */
    static Optional<SkillResultCode> unmarked(ServerLevel level, Mob npc, HomeArea area) {
        Optional<Home> home = homeOf(level, npc).filter(found -> found.dimension().equals(dimension(level)));
        if (home.isPresent() && !near(home.get(), npc.blockPosition())) {
            return Optional.of(SkillResultCode.HOME_TOO_FAR);
        }
        return home
                .filter(found -> found.boxes(area).isEmpty())
                .map(found -> switch (area) {
                    case KITCHEN -> SkillResultCode.KITCHEN_NOT_MARKED;
                    case STORAGE -> SkillResultCode.STORAGE_NOT_MARKED;
                    case BEDROOM -> SkillResultCode.BEDROOM_NOT_MARKED;
                    // Nothing is kept in a bathroom: no chest is ever looked for there.
                    case BATHROOM -> SkillResultCode.NO_CONTAINER;
                });
    }

    static Optional<Home> homeOf(ServerLevel level, Mob npc) {
        return npc instanceof PlasticNpc resident
                ? resident.homeId().flatMap(HomesSavedData.get(level)::home)
                : Optional.empty();
    }

    /**
     * The places she looks for a kind of thing: that area of her home, when she is within reach of it;
     * else the space around her.
     */
    static List<HomeBox> places(Optional<Home> home, String dimension, BlockPos her, HomeArea area) {
        return athome(home, dimension, her)
                .map(found -> found.boxes(area))
                .orElseGet(() -> List.of(around(her)));
    }

    static List<HomeBox> places(ServerLevel level, Mob npc, HomeArea area) {
        return places(homeOf(level, npc), dimension(level), npc.blockPosition(), area);
    }

    /**
     * Where a thing she is after may be: the area it is kept in, and for food (the kitchen) the rest of her
     * house too, looked in after the kitchen (ADR 025, amended 2026-11-30).
     */
    static List<HomeBox> reach(Optional<Home> home, String dimension, BlockPos her, HomeArea area) {
        List<HomeBox> places = places(home, dimension, her, area);
        Optional<Home> near = athome(home, dimension, her);
        if (area != HomeArea.KITCHEN || near.isEmpty()) {
            return places;
        }
        List<HomeBox> withHouse = new java.util.ArrayList<>(places);
        withHouse.add(near.get().bounds());
        return withHouse;
    }

    private static List<HomeBox> reach(ServerLevel level, Mob npc, HomeArea area) {
        return reach(homeOf(level, npc), dimension(level), npc.blockPosition(), area);
    }

    /** Her home, when it is in this world and she is within {@link #HOME_REACH} of it. */
    private static Optional<Home> athome(Optional<Home> home, String dimension, BlockPos her) {
        return home.filter(found -> found.dimension().equals(dimension) && near(found, her));
    }

    /** Within {@link #HOME_REACH} blocks of the home's outline; inside it is near at any size. */
    static boolean near(Home home, BlockPos her) {
        HomeBox bounds = home.bounds();
        long dx = Math.max(0, Math.max(bounds.min().getX() - her.getX(), her.getX() - bounds.max().getX()));
        long dy = Math.max(0, Math.max(bounds.min().getY() - her.getY(), her.getY() - bounds.max().getY()));
        long dz = Math.max(0, Math.max(bounds.min().getZ() - her.getZ(), her.getZ() - bounds.max().getZ()));
        return dx * dx + dy * dy + dz * dz <= (long) HOME_REACH * HOME_REACH;
    }

    private static HomeBox around(BlockPos her) {
        return HomeBox.of(her.offset(-AROUND, -AROUND_VERTICAL, -AROUND), her.offset(AROUND, AROUND_VERTICAL, AROUND));
    }

    static boolean within(List<HomeBox> places, BlockPos pos) {
        return places.stream().anyMatch(box -> box.contains(pos));
    }

    /**
     * Whether the player may have her use her home's things beyond what it holds: its owner, its members,
     * operators. Not who may open a chest (that is the server's), but whom she tells what her home holds.
     */
    static boolean belongs(ServerLevel level, Mob npc, ServerPlayer player) {
        return homeOf(level, npc).filter(home -> operator(player) || home.belongs(player.getUUID())).isPresent();
    }

    /** Chests and barrels where that kind of thing is kept, nearest first. */
    static List<BlockPos> containers(ServerLevel level, Mob npc, HomeArea area) {
        return ContainerLocator.findIn(level, npc, places(level, npc, area), ContainerLocator::supports);
    }

    /**
     * Where she looks for a thing: the area it is kept in, nearest first, then for food the rest of her
     * house, nearest first (ADR 025, amended 2026-11-30).
     */
    static List<BlockPos> containersFor(ServerLevel level, Mob npc, HomeArea area) {
        return areaThenHouse(level, npc, area, ContainerLocator::supports);
    }

    /** Furnaces and smokers: the kitchen's first, then any in the house. */
    static List<BlockPos> furnaces(ServerLevel level, Mob npc, HomeArea area) {
        return areaThenHouse(level, npc, area, ContainerLocator::cooksIn);
    }

    private static List<BlockPos> areaThenHouse(ServerLevel level, Mob npc, HomeArea area,
                                                java.util.function.Predicate<net.minecraft.world.level.block.Block> wanted) {
        List<BlockPos> inArea = ContainerLocator.findIn(level, npc, places(level, npc, area), wanted);
        List<HomeBox> reach = reach(level, npc, area);
        if (reach.size() == places(level, npc, area).size()) {
            return inArea;
        }
        List<BlockPos> all = new java.util.ArrayList<>(inArea);
        for (BlockPos found : ContainerLocator.findIn(level, npc, List.of(reach.getLast()), wanted)) {
            if (!all.contains(found)) {
                all.add(found);
            }
        }
        return List.copyOf(all);
    }

    /** What she finds at a container: open to her, protected, in the way, or not where she looks. */
    enum Reach {
        OPEN,
        /** The asker may not open it: protection mods, spawn protection, a lock. */
        PROTECTED,
        /** They may, but it cannot be opened now: a cat or a block on the lid, the far half unloaded. */
        BLOCKED,
        ELSEWHERE
    }

    record Look(Reach reach, Optional<Container> container) {
    }

    /**
     * The container at this block as she finds it for the player who asked: both halves of a double chest
     * where she looks, each one they could open themselves (protection mods through `OpenPermission`, then
     * the game's spawn protection and locks), and nothing in the way. Asked again at the container itself,
     * just before anything is moved.
     */
    static Look look(ServerLevel level, Mob npc, BlockPos pos, ServerPlayer player, HomeArea area) {
        List<HomeBox> places = reach(level, npc, area);
        List<BlockPos> halves = halves(level, pos);
        if (!halves.stream().allMatch(half -> within(places, half))) {
            return new Look(Reach.ELSEWHERE, Optional.empty());
        }
        // The game's own checks first: cheap, and a locked chest needs no claim mod asked about it.
        for (BlockPos half : halves) {
            if (!VanillaContainerAccess.permits(level, half, player) || !OpenPermission.allowed(player, half)) {
                return new Look(Reach.PROTECTED, Optional.empty());
            }
        }
        Optional<Container> container = VanillaContainerAccess.resolveAccessible(level, pos, player);
        return new Look(container.isPresent() ? Reach.OPEN : Reach.BLOCKED, container);
    }

    static Optional<Container> open(ServerLevel level, Mob npc, BlockPos pos, ServerPlayer player, HomeArea area) {
        return look(level, npc, pos, player, area).container();
    }

    /**
     * The container at this block, by the game's rules only, without asking protection mods (whose handlers
     * may act): for telling her home's people what it holds, which moves nothing.
     */
    static Optional<Container> peek(ServerLevel level, Mob npc, BlockPos pos, ServerPlayer player, HomeArea area) {
        List<HomeBox> places = places(level, npc, area);
        for (BlockPos half : halves(level, pos)) {
            if (!within(places, half)) {
                return Optional.empty();
            }
        }
        return VanillaContainerAccess.resolveAccessible(level, pos, player);
    }

    /** A furnace as she finds it for the player who asked, by the same rules as a container. */
    static Reach furnace(ServerLevel level, Mob npc, BlockPos pos, ServerPlayer player, HomeArea area) {
        if (!within(reach(level, npc, area), pos)) {
            return Reach.ELSEWHERE;
        }
        if (!VanillaContainerAccess.permits(level, pos, player) || !OpenPermission.allowed(player, pos)) {
            return Reach.PROTECTED;
        }
        return VanillaContainerAccess.resolveFurnace(level, pos, player).isPresent() ? Reach.OPEN : Reach.BLOCKED;
    }

    static boolean mayUseFurnace(ServerLevel level, Mob npc, BlockPos pos, ServerPlayer player, HomeArea area) {
        return furnace(level, npc, pos, player, area) == Reach.OPEN;
    }

    private static List<BlockPos> halves(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            return List.of(pos, pos.relative(ChestBlock.getConnectedDirection(state)));
        }
        return List.of(pos);
    }

    private static boolean operator(ServerPlayer player) {
        return player.getServer().getPlayerList().isOp(player.getGameProfile());
    }

    static String dimension(ServerLevel level) {
        return level.dimension().location().toString();
    }
}
