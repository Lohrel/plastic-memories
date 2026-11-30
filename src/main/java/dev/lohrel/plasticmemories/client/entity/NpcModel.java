package dev.lohrel.plasticmemories.client.entity;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.npc.Blinking;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * The NPC's look. A dressed NPC (ADR 017) wears its parts, stacked into one texture, on the arm width
 * chosen for it. An undressed one wears one of the game's own default player skins, picked from the
 * NPC's id the way the game picks one for a player without a skin; nothing is copied.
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
        NpcAppearance look = npc.appearance();
        boolean slim = look.dressed() || npc.previewTexture() != null
                ? look.slimArms() : skin(npc).model() == PlayerSkin.Model.SLIM;
        return slim ? SLIM : WIDE;
    }

    /** Baked models that already have their chest; a reload bakes new ones, which get it again. */
    private final Set<BakedGeoModel> shaped = Collections.newSetFromMap(new WeakHashMap<>());

    /** The wedges of the chest are added the first time each baked model is used. */
    @Override
    public BakedGeoModel getBakedModel(ResourceLocation location) {
        BakedGeoModel model = super.getBakedModel(location);
        if (shaped.add(model)) {
            ChestShape.addTo(model);
        }
        return model;
    }

    @Override
    public ResourceLocation getTextureResource(PlasticNpc npc) {
        if (npc.previewTexture() != null) {
            return npc.previewTexture();
        }
        NpcAppearance look = npc.appearance();
        if (look.dressed()) {
            return NpcSkins.textureFor(look.layers(npc.bathing() ? Occasion.BATHWEAR : Occasion.EVERYDAY), look.slimArms(), face(npc))
                    .orElseGet(() -> skin(npc).texture());
        }
        return skin(npc).texture();
    }

    /**
     * Shows and sizes the chest (ADR 017) before the frame is drawn. Under a chestplate it is not shown:
     * the armour fits a player's flat torso, and the chest would stand through it (ADR 027 §1). While her
     * look is being edited it is, so the editor shows the chest it changes.
     */
    @Override
    public void setCustomAnimations(PlasticNpc npc, long instanceId, AnimationState<PlasticNpc> state) {
        super.setCustomAnimations(npc, instanceId, state);
        NpcAppearance look = npc.appearance();
        boolean armoured = !npc.previewing() && npc.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmorItem;
        getBone("chest").ifPresent(chest -> {
            chest.setHidden(!look.chest() || armoured);
            chest.setScaleX(look.chestSize());
            chest.setScaleY(look.chestSize());
            chest.setScaleZ(look.chestSize());
        });
    }

    /**
     * The face to show (ADR 019): the server's expression, eyes shut in the bath, and a blink now and
     * then over anything with open eyes.
     */
    private static NpcExpression face(PlasticNpc npc) {
        NpcExpression shown = npc.bathing() ? NpcExpression.CLOSED : npc.expression();
        return shown != NpcExpression.CLOSED && Blinking.closed(npc.getUUID(), npc.tickCount)
                ? NpcExpression.CLOSED : shown;
    }

    private static PlayerSkin skin(PlasticNpc npc) {
        return DefaultPlayerSkin.get(npc.getUUID());
    }

    private static ResourceLocation model(String name) {
        return ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "geo/entity/" + name + ".geo.json");
    }
}
