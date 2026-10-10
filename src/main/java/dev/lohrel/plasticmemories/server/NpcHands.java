package dev.lohrel.plasticmemories.server;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Her hands at work (ADR 027 §1), for one action: the player who stands in for her (HandsPlayer) takes
 * her place and her look, holds what she holds (the stack itself, so wear lands on it) and wears what she
 * wears, so its dig time is hers, Efficiency and Aqua Affinity included. Afterwards everything goes back:
 * what she held, worn, used up or replaced, to where it lay in her pack, and anything the action put in
 * its pack into hers, or at her feet. One player per world and asker, made once and kept until they leave.
 */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID)
final class NpcHands {
    private static final Map<Key, HandsPlayer> PLAYERS = new HashMap<>();
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    private record Key(ServerLevel level, UUID asker) {
    }

    private record Applied(AttributeInstance attribute, ResourceLocation id) {
    }

    private final NpcHandle npc;
    private final HandsPlayer player;
    private final ItemStack held;
    /** Where what she holds lies in her pack; -1 for bare hands. */
    private final int slot;
    private final List<Applied> applied = new ArrayList<>();

    private NpcHands(NpcHandle npc, HandsPlayer player, ItemStack held, Vec3 lookingAt) {
        this.npc = npc;
        this.player = player;
        this.held = held;
        this.slot = slotOf(npc.inventory(), held);
        Mob body = npc.entity();
        player.lend(body);
        player.moveTo(body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot());
        player.lookAt(EntityAnchorArgument.Anchor.EYES, lookingAt);
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, held);
        wear(held, EquipmentSlot.MAINHAND);
        for (EquipmentSlot worn : WORN) {
            wear(body.getItemBySlot(worn), worn);
        }
    }

    /**
     * Her hands, in the asking player's name, holding {@code held} (from NpcHandle.hold, or empty for bare
     * hands) and looking at {@code lookingAt}. Give them back (giveBack) in the same tick.
     */
    static NpcHands lend(NpcHandle npc, ServerPlayer asker, ItemStack held, Vec3 lookingAt) {
        ServerLevel level = (ServerLevel) npc.entity().level();
        HandsPlayer player = PLAYERS.computeIfAbsent(new Key(level, asker.getUUID()),
                key -> new HandsPlayer(level, new GameProfile(asker.getUUID(), asker.getGameProfile().getName())));
        return new NpcHands(npc, player, held, lookingAt);
    }

    HandsPlayer player() {
        return player;
    }

    /**
     * Everything back to her: what she held to its slot (a broken tool leaves it empty), and whatever the
     * action put in the hands' pack into hers, told to {@code kept}; what will not fit falls at her feet.
     */
    void giveBack(Consumer<ItemStack> kept) {
        Inventory hands = player.getInventory();
        ItemStack after = hands.getItem(0);
        hands.setItem(0, ItemStack.EMPTY);
        Container pack = npc.inventory();
        if (slot >= 0 && (after != held || held.isEmpty())) {
            pack.setItem(slot, after.isEmpty() ? ItemStack.EMPTY : after);
        } else if (slot < 0 && !after.isEmpty()) {
            keep(after, kept);
        }
        for (int index = 0; index < hands.getContainerSize(); index++) {
            ItemStack stack = hands.getItem(index);
            if (!stack.isEmpty()) {
                hands.setItem(index, ItemStack.EMPTY);
                keep(stack, kept);
            }
        }
        applied.forEach(modifier -> modifier.attribute().removeModifier(modifier.id()));
        applied.clear();
        player.collectDrops(null);
        player.lend(null);
    }

    private void keep(ItemStack stack, Consumer<ItemStack> kept) {
        int fitted = FoodTransfer.insertInto(npc.inventory(), stack);
        if (fitted > 0) {
            kept.accept(stack.copyWithCount(fitted));
        }
        if (fitted < stack.getCount()) {
            npc.entity().spawnAtLocation(stack.copyWithCount(stack.getCount() - fitted));
        }
    }

    /** What she wears or holds counts as on a player: its attributes and its enchantments' (Efficiency). */
    private void wear(ItemStack stack, EquipmentSlot slot) {
        if (stack.isEmpty()) {
            return;
        }
        stack.forEachModifier(slot, (attribute, modifier) -> {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null && !instance.hasModifier(modifier.id())) {
                instance.addTransientModifier(modifier);
                applied.add(new Applied(instance, modifier.id()));
            }
        });
    }

    private static int slotOf(Container pack, ItemStack held) {
        if (held.isEmpty()) {
            return -1;
        }
        for (int index = 0; index < pack.getContainerSize(); index++) {
            if (pack.getItem(index) == held) {
                return index;
            }
        }
        return -1;
    }

    /** What a block broken by her hands drops goes to whoever is collecting it; the rest of the game sees it fall. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void dropped(BlockDropsEvent event) {
        if (!event.isCanceled() && event.getBreaker() instanceof HandsPlayer hands) {
            event.getDrops().forEach(hands::dropped);
        }
    }

    /** A server's world only: a client's unloading runs on its own thread, and was never here. */
    @SubscribeEvent
    static void unloaded(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel) {
            PLAYERS.keySet().removeIf(key -> key.level() == event.getLevel());
        }
    }

    /** Made again when they come back: the hands keep nothing of a player who has left. */
    @SubscribeEvent
    static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        PLAYERS.keySet().removeIf(key -> key.asker().equals(event.getEntity().getUUID()));
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        PLAYERS.clear();
    }
}
