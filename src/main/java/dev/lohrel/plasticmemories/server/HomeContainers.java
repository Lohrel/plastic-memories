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

    private HomeContainers() {
    }

    /** Why there is nowhere to look when she has a home here but has not been shown that area of it. */
    static Optional<SkillResultCode> unmarked(ServerLevel level, Mob npc, HomeArea area) {
        return homeOf(level, npc)
                .filter(home -> home.dimension().equals(dimension(level)) && home.boxes(area).isEmpty())
                .map(home -> switch (area) {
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

    /** The places she looks for a kind of thing: that area of her home, else the space around her. */
    static List<HomeBox> places(Optional<Home> home, String dimension, BlockPos her, HomeArea area) {
        return home.filter(found -> found.dimension().equals(dimension))
                .map(found -> found.boxes(area))
                .orElseGet(() -> List.of(HomeBox.of(her.offset(-AROUND, -AROUND_VERTICAL, -AROUND),
                        her.offset(AROUND, AROUND_VERTICAL, AROUND))));
    }

    static List<HomeBox> places(ServerLevel level, Mob npc, HomeArea area) {
        return places(homeOf(level, npc), dimension(level), npc.blockPosition(), area);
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

    /** Furnaces and smokers where cooking happens, nearest first. */
    static List<BlockPos> furnaces(ServerLevel level, Mob npc, HomeArea area) {
        return ContainerLocator.findIn(level, npc, places(level, npc, area), ContainerLocator::cooksIn);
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
        List<HomeBox> places = places(level, npc, area);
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
        if (!within(places(level, npc, area), pos)) {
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
