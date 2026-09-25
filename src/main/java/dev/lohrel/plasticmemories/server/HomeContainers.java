package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomesSavedData;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * The containers she may open (ADR 021, 025): only inside her home, in the area for what she wants
 * (food and cooking: the kitchen). With no home she opens none, and works from what she carries.
 * Only for the people of her home: asked by anyone else, she takes nothing from it. Checked when a
 * task starts and again at each container, just before anything is moved.
 */
final class HomeContainers {
    private HomeContainers() {
    }

    static Optional<Home> homeOf(ServerLevel level, Mob npc) {
        return npc instanceof PlasticNpc resident
                ? resident.homeId().flatMap(HomesSavedData.get(level)::home)
                : Optional.empty();
    }

    /**
     * @param player who asked: her home's things are for its owner and members (and operators), not
     *               for anyone who talks to her
     */
    static boolean allowed(Optional<Home> home, String dimension, BlockPos pos, HomeArea area, UUID player, boolean operator) {
        return home.filter(found -> found.dimension().equals(dimension))
                .filter(found -> operator || found.belongs(player))
                .flatMap(found -> found.areaAt(pos))
                .filter(area::equals)
                .isPresent();
    }

    static boolean allowed(ServerLevel level, Mob npc, BlockPos pos, HomeArea area, ServerPlayer player) {
        return allowed(homeOf(level, npc), dimension(level), pos, area, player.getUUID(), operator(player));
    }

    /** Whether the player may have her use her home at all: it is theirs, or they belong to it. */
    static boolean belongs(ServerLevel level, Mob npc, ServerPlayer player) {
        return homeOf(level, npc).filter(home -> operator(player) || home.belongs(player.getUUID())).isPresent();
    }

    /** Chests and barrels in that area of her home, nearest first; none for someone not of the home. */
    static List<BlockPos> containers(ServerLevel level, Mob npc, HomeArea area, ServerPlayer player) {
        return inArea(level, npc, area, player, true);
    }

    /** Furnaces and smokers in that area of her home, nearest first; none for someone not of the home. */
    static List<BlockPos> furnaces(ServerLevel level, Mob npc, HomeArea area, ServerPlayer player) {
        return inArea(level, npc, area, player, false);
    }

    private static List<BlockPos> inArea(ServerLevel level, Mob npc, HomeArea area, ServerPlayer player, boolean storage) {
        if (!belongs(level, npc, player)) {
            return List.of();
        }
        return homeOf(level, npc)
                .filter(home -> home.dimension().equals(dimension(level)))
                .map(home -> ContainerLocator.findIn(level, npc, home.boxes(area),
                        storage ? ContainerLocator::supports : ContainerLocator::cooksIn))
                .orElse(List.of());
    }

    /**
     * The container at this block, if she may open it for this player: both halves of a double chest
     * in that area of her home, the player of the home, and able to open it themselves (vanilla rules,
     * then claim mods). Asked at the container itself, just before anything is moved.
     */
    static Optional<Container> open(ServerLevel level, Mob npc, BlockPos pos, ServerPlayer player, HomeArea area) {
        for (BlockPos half : halves(level, pos)) {
            if (!allowed(level, npc, half, area, player) || !OpenPermission.allowed(player, half)) {
                return Optional.empty();
            }
        }
        return VanillaContainerAccess.resolveAccessible(level, pos, player);
    }

    /**
     * Whether there is a container she may look into for this player there, without asking claim mods
     * (whose handlers may act): for a quick answer that moves nothing, such as the state she sends.
     */
    static Optional<Container> peek(ServerLevel level, Mob npc, BlockPos pos, ServerPlayer player, HomeArea area) {
        for (BlockPos half : halves(level, pos)) {
            if (!allowed(level, npc, half, area, player)) {
                return Optional.empty();
            }
        }
        return VanillaContainerAccess.resolveAccessible(level, pos, player);
    }

    /** A furnace she may use for this player: in that area of her home, and one they could open. */
    static boolean mayUseFurnace(ServerLevel level, Mob npc, BlockPos pos, ServerPlayer player, HomeArea area) {
        return allowed(level, npc, pos, area, player) && OpenPermission.allowed(player, pos);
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
