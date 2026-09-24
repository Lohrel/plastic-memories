package dev.lohrel.plasticmemories.client.entity;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * The NPC's look: one of the game's own default player skins, picked from the NPC's id the same way
 * the game picks one for a player without a skin, on the matching arm width. Nothing is copied; the
 * skins are the game's. A skin of the NPC's own comes later.
 */
public final class NpcModel extends DefaultedEntityGeoModel<PlasticNpc> {
    private static final ResourceLocation WIDE = model("npc_wide");
    private static final ResourceLocation SLIM = model("npc_slim");

    public NpcModel() {
        // "npc" names the animation file; true: the head bone follows where the NPC is looking.
        super(ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc"), true);
    }

    @Override
    public ResourceLocation getModelResource(PlasticNpc npc) {
        return skin(npc).model() == PlayerSkin.Model.SLIM ? SLIM : WIDE;
    }

    @Override
    public ResourceLocation getTextureResource(PlasticNpc npc) {
        return skin(npc).texture();
    }

    private static PlayerSkin skin(PlasticNpc npc) {
        return DefaultPlayerSkin.get(npc.getUUID());
    }

    private static ResourceLocation model(String name) {
        return ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "geo/entity/" + name + ".geo.json");
    }
}
