package dev.lohrel.plasticmemories;

import dev.lohrel.plasticmemories.entity.NpcEntities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/** Common entry point, loaded on both client and server. Client-only setup lives in PlasticMemoriesClient. */
@Mod(PlasticMemories.MOD_ID)
public final class PlasticMemories {
    public static final String MOD_ID = "plastic_memories";

    public PlasticMemories(IEventBus modBus) {
        // Once per launch, so a game log says which build it came from.
        com.mojang.logging.LogUtils.getLogger().info("Plastic Memories {}", BuildInfo.current().describe());
        modBus.addListener(PlasticMemoriesNetwork::registerPayloads);
        NpcEntities.register(modBus);
    }
}
