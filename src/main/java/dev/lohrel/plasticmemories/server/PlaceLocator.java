package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.skill.Place;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;

/**
 * Finds a place in the village from what the village itself records: every job block, bed and bell
 * is a point of interest the game already tracks, so there is no map of our own to keep.
 */
final class PlaceLocator {
    /**
     * A village is rarely wider than this; past it, "the blacksmith" is somebody else's. Kept small
     * because the search reads the village records of every chunk in range, from disk if need be.
     */
    private static final int RADIUS = 64;

    private PlaceLocator() {
    }

    static Optional<BlockPos> find(ServerLevel level, Mob npc, Place place) {
        if (place == Place.HOME) {
            // Their own bed, as their brain remembers it: "your house" is theirs, not the nearest.
            // Not every NPC's brain keeps one, and asking one that does not is an exception.
            if (!npc.getBrain().checkMemory(MemoryModuleType.HOME, MemoryStatus.REGISTERED)) {
                return Optional.empty();
            }
            return npc.getBrain().getMemory(MemoryModuleType.HOME)
                    .filter(home -> home.dimension() == level.dimension())
                    .map(GlobalPos::pos)
                    .filter(home -> home.closerThan(npc.blockPosition(), RADIUS));
        }
        List<ResourceKey<PoiType>> kinds = kindsOf(place);
        return level.getPoiManager().findClosest(
                type -> kinds.stream().anyMatch(type::is), npc.blockPosition(), RADIUS, PoiManager.Occupancy.ANY);
    }

    private static List<ResourceKey<PoiType>> kindsOf(Place place) {
        return switch (place) {
            case SMITHY -> List.of(PoiTypes.ARMORER, PoiTypes.WEAPONSMITH, PoiTypes.TOOLSMITH);
            case LIBRARY -> List.of(PoiTypes.LIBRARIAN);
            case TEMPLE -> List.of(PoiTypes.CLERIC);
            case BUTCHER -> List.of(PoiTypes.BUTCHER);
            case FISHERY -> List.of(PoiTypes.FISHERMAN);
            case FARM -> List.of(PoiTypes.FARMER);
            case SHEPHERD -> List.of(PoiTypes.SHEPHERD);
            case FLETCHER -> List.of(PoiTypes.FLETCHER);
            case MASON -> List.of(PoiTypes.MASON);
            case LEATHERWORKER -> List.of(PoiTypes.LEATHERWORKER);
            case CARTOGRAPHER -> List.of(PoiTypes.CARTOGRAPHER);
            case SQUARE -> List.of(PoiTypes.MEETING);
            case HOME -> List.of();
        };
    }
}
