package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.npc.HomeContents;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * What she carries and what each area of her home holds, for the player asking (ADR 025): only to
 * the home's people, and only what she may open for them. Looks, moves nothing, and asks no claim mod
 * (whose handlers may act); the containers are checked again whenever she takes anything.
 */
final class HomeKnowledge {
    /** As the client caps it (NpcStatePayload): ten double chests full of one thing. */
    private static final int MAX_COUNT = 10 * 54 * 64;

    private HomeKnowledge() {
    }

    static HomeContents of(ServerLevel level, NpcHandle npc, ServerPlayer player) {
        List<HomeContents.Stack> carried = count(List.of(npc.inventory()));
        Optional<Home> home = HomeContainers.homeOf(level, npc.entity());
        if (home.isEmpty()) {
            return new HomeContents(HomeContents.Access.NO_HOME, carried, Map.of());
        }
        if (!home.get().dimension().equals(HomeContainers.dimension(level))
                || !HomeContainers.near(home.get(), npc.entity().blockPosition())) {
            // Her home is not before her: she looks around her, and is never told those chests as home. Asked
            // first, as it reveals nothing, so a stranger too hears she looked around her, not in her kitchen.
            return new HomeContents(HomeContents.Access.AWAY, carried, Map.of());
        }
        if (!HomeContainers.belongs(level, npc.entity(), player)) {
            return new HomeContents(HomeContents.Access.STRANGER, carried, Map.of());
        }
        Map<HomeArea, List<HomeContents.Stack>> areas = new EnumMap<>(HomeArea.class);
        for (HomeArea area : HomeArea.values()) {
            if (home.get().boxes(area).isEmpty()) {
                continue;
            }
            List<Container> containers = HomeContainers.containers(level, npc.entity(), area).stream()
                    .flatMap(position -> HomeContainers.peek(level, npc.entity(), position, player, area).stream())
                    .toList();
            areas.put(area, count(containers));
        }
        return new HomeContents(HomeContents.Access.MEMBER, carried, areas);
    }

    /** Every item in these containers, by id, counted together. */
    static List<HomeContents.Stack> count(List<Container> containers) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Container container : containers) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                ItemStack stack = container.getItem(slot);
                if (!stack.isEmpty()) {
                    counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
                }
            }
        }
        return HomeContents.largestFirst(counts.entrySet().stream()
                .map(entry -> new HomeContents.Stack(entry.getKey(), Math.min(entry.getValue(), MAX_COUNT)))
                .toList());
    }
}
