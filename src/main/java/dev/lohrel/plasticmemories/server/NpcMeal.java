package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.NpcGesture;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * An NPC eating, as it is seen and heard: the food in hand (her own, taken up from her pack), crumbs
 * and chewing, a burp at the end. Using the food up is the caller's: only it knows where the food came from.
 */
final class NpcMeal {
    /** Crumbs and a chewing sound every so often; every tick would sound like a machine. */
    private static final int BITE_INTERVAL_TICKS = 5;

    private final NpcHandle npc;
    private final ServerLevel level;
    private ItemStack food = ItemStack.EMPTY;
    private long until = -1;

    NpcMeal(NpcHandle npc, ServerLevel level) {
        this.npc = npc;
        this.level = level;
    }

    boolean eating() {
        return until >= 0;
    }

    /** One of what is being eaten. */
    ItemStack food() {
        return food;
    }

    void begin(ItemStack food, long gameTime, int ticks) {
        this.food = food.copyWithCount(1);
        until = gameTime + ticks;
        npc.hold(stack -> ItemStack.isSameItemSameComponents(stack, this.food));
        npc.gesture(NpcGesture.EAT);
    }

    /** One tick of chewing; true once the meal has lasted its time. */
    boolean chew(long gameTime) {
        if (gameTime % BITE_INTERVAL_TICKS == 0) {
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, food),
                    npc.entity().getX(), npc.entity().getEyeY() - 0.15, npc.entity().getZ(),
                    3, 0.1, 0.05, 0.1, 0.05);
        }
        if (gameTime % (BITE_INTERVAL_TICKS * 2) == 0) {
            level.playSound(null, npc.entity().blockPosition(), SoundEvents.GENERIC_EAT,
                    SoundSource.NEUTRAL, 0.5f, 0.9f + level.random.nextFloat() * 0.2f);
        }
        return gameTime >= until;
    }

    /** The food was eaten. */
    void burp() {
        level.playSound(null, npc.entity().blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.NEUTRAL, 0.5f, 1.0f);
    }

    /** However it ends, eaten or not, she stops eating. */
    void end() {
        if (until >= 0) {
            npc.endGesture();
            until = -1;
        }
    }
}
