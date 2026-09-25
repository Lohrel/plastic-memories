package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.PlasticMemories;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Lets an NPC plan walks farther than usual, for one task that needs it (fetching wood from a tree
 * 128 blocks off), and only then: a longer reach makes every path she plans cost more.
 */
final class FarWalking {
    private static final ResourceLocation MODIFIER = ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID,
            "far_walking");

    private FarWalking() {
    }

    /** Transient: never saved with her, so a crash or a restart mid-task cannot leave it on. */
    static void begin(Mob mob, double range) {
        AttributeInstance reach = mob.getAttribute(Attributes.FOLLOW_RANGE);
        double usual = reach.getBaseValue();
        reach.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER, Math.max(0, range - usual),
                AttributeModifier.Operation.ADD_VALUE));
        // The search's node budget was fixed from the usual reach when she was made; scale it to match.
        mob.getNavigation().setMaxVisitedNodesMultiplier((float) Math.max(1, range / usual));
    }

    static boolean active(Mob mob) {
        return mob.getAttribute(Attributes.FOLLOW_RANGE).hasModifier(MODIFIER);
    }

    static void end(Mob mob) {
        mob.getAttribute(Attributes.FOLLOW_RANGE).removeModifier(MODIFIER);
        mob.getNavigation().setMaxVisitedNodesMultiplier(1.0f);
    }
}
