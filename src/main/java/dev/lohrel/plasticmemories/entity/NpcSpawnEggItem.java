package dev.lohrel.plasticmemories.entity;

import java.util.function.Supplier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;

/** The spawn egg, which also records who placed the NPC: its owner, who may dress it (ADR 017). */
final class NpcSpawnEggItem extends DeferredSpawnEggItem {
    /** Further than a player can reach, so the NPC the egg just placed is always inside. */
    private static final double REACH = 8.0;

    NpcSpawnEggItem(Supplier<? extends EntityType<? extends Mob>> type, int background, int highlight, Properties properties) {
        super(type, background, highlight, properties);
    }

    /** Placing on a block. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        InteractionResult result = super.useOn(context);
        if (result.consumesAction() && context.getPlayer() != null) {
            claim(context.getLevel(), context.getPlayer());
        }
        return result;
    }

    /** Placing in water, which the egg does from use() rather than useOn(). */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        InteractionResultHolder<ItemStack> result = super.use(level, player, hand);
        if (result.getResult().consumesAction()) {
            claim(level, player);
        }
        return result;
    }

    /**
     * The egg spawns the NPC during this call; that NPC, just spawned and not yet ticked, is the one.
     * An NPC that was merely loaded with its chunk this tick was never just spawned, so it is left alone.
     */
    private static void claim(Level level, Player player) {
        if (level.isClientSide()) {
            return;
        }
        level.getEntitiesOfClass(PlasticNpc.class, new AABB(player.blockPosition()).inflate(REACH),
                        npc -> npc.justSpawned() && npc.owner().isEmpty())
                .forEach(npc -> npc.setOwner(player.getUUID()));
    }
}
