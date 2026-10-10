package dev.lohrel.plasticmemories.server;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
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
    /** The hands that hold her rod while her hook is out: one per NPC and asker, as a cast outlives a tick. */
    private static final Map<AnglerKey, HandsPlayer> ANGLERS = new HashMap<>();
    /** What an action in progress brings into the world, when it is wanted (catching). */
    @Nullable
    private static Caught catching;

    /** What an action brought into the world: items, and experience orbs. */
    record Caught(List<ItemEntity> items, List<ExperienceOrb> orbs) {
    }
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    private record Key(ServerLevel level, UUID asker) {
    }

    private record AnglerKey(ServerLevel level, UUID npc, UUID asker) {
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
        // What the action costs the hands in exhaustion is hers (giveBack), and what it earns.
        player.getFoodData().setExhaustion(0.0f);
        player.earnings(npc.earnsExperience() ? npc::giveExperience : null);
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
        return lend(npc, new GameProfile(asker.getUUID(), asker.getGameProfile().getName()), false, held, lookingAt);
    }

    /**
     * Her hands in the name of this profile: a player's, who need not be online (her owner, when she works
     * for no one), or, when {@code own}, her own (NpcDoors.ownProfile), whose hands earn no advancements.
     * Never mark a player's profile as her own: their advancements would stop.
     */
    static NpcHands lend(NpcHandle npc, GameProfile who, boolean own, ItemStack held, Vec3 lookingAt) {
        ServerLevel level = (ServerLevel) npc.entity().level();
        HandsPlayer player = PLAYERS.computeIfAbsent(new Key(level, who.getId()), key -> {
            HandsPlayer made = new HandsPlayer(level, who);
            if (own) {
                // Nobody's advancements: none is announced in her name, nor kept.
                made.getAdvancements().stopListening();
            }
            return made;
        });
        return new NpcHands(npc, player, held, lookingAt);
    }

    HandsPlayer player() {
        return player;
    }

    /**
     * Hands to hold her rod for as long as her hook is out (FishTask), in the asking player's name, as all
     * her hands are: protection mods judge her hook as theirs. One pair per NPC and asker, not shared, as a
     * hook belongs to one player and outlives a tick.
     */
    static HandsPlayer angler(NpcHandle npc, ServerPlayer asker) {
        ServerLevel level = (ServerLevel) npc.entity().level();
        return ANGLERS.computeIfAbsent(new AnglerKey(level, npc.id(), asker.getUUID()),
                key -> new HandsPlayer(level, new GameProfile(asker.getUUID(), asker.getGameProfile().getName())));
    }

    /** The hands holding her rod for this asker, if any were ever made. */
    static Optional<HandsPlayer> anglerIfAny(NpcHandle npc, ServerPlayer asker) {
        ServerLevel level = (ServerLevel) npc.entity().level();
        return Optional.ofNullable(ANGLERS.get(new AnglerKey(level, npc.id(), asker.getUUID())));
    }

    /** Runs an action and returns what it brought into the world: a hook's catch, a furnace's experience. */
    static Caught catching(Runnable action) {
        Caught caught = new Caught(new ArrayList<>(), new ArrayList<>());
        Caught outer = catching;
        catching = caught;
        try {
            action.run();
        } finally {
            catching = outer;
        }
        return caught;
    }

    /**
     * Experience the world gave out for her work (a catch, a furnace's), hers as a player's orbs would have
     * been; an NPC that does not earn it (MCA's villagers) leaves them for players.
     */
    static void earn(NpcHandle npc, List<ExperienceOrb> orbs) {
        if (!npc.earnsExperience()) {
            return;
        }
        for (ExperienceOrb orb : orbs) {
            if (orb.isAlive()) {
                // An orb stands for as many of its value as merged into it.
                npc.giveExperience(orb.getValue() * Math.max(1, orb.count));
                orb.discard();
            }
        }
    }

    /**
     * What a furnace kept for its cooking, hers as she takes her meal from it, as a player's taking pops it;
     * and then spent, as a player's taking spends it, so nobody is paid for it twice.
     */
    static void takeFurnaceExperience(NpcHandle npc, AbstractFurnaceBlockEntity furnace) {
        if (!(npc.entity().level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 at = npc.entity().position();
        earn(npc, catching(() -> furnace.getRecipesToAwardAndPopExperience(level, at)).orbs());
        furnace.recipesUsed.clear();
        furnace.setChanged();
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
        float spent = player.getFoodData().getExhaustionLevel();
        if (spent > 0.0f) {
            npc.tire(spent);
            player.getFoodData().setExhaustion(0.0f);
        }
        player.collectDrops(null);
        player.earnings(null);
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
            // Experience a break drops is hers, as a player's orbs would fly to them (ADR 027 §1).
            int points = event.getDroppedExperience();
            if (points > 0 && hands.earning()) {
                hands.earned(points);
                event.setDroppedExperience(0);
            }
        }
    }

    /** A server's world only: a client's unloading runs on its own thread, and was never here. */
    /** On a server's world only: a client's joining runs on its own thread. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void joined(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || catching == null || event.isCanceled()) {
            return;
        }
        if (event.getEntity() instanceof ItemEntity item) {
            catching.items().add(item);
        } else if (event.getEntity() instanceof ExperienceOrb orb) {
            catching.orbs().add(orb);
        }
    }

    @SubscribeEvent
    static void unloaded(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel) {
            PLAYERS.keySet().removeIf(key -> key.level() == event.getLevel());
            ANGLERS.keySet().removeIf(key -> key.level() == event.getLevel());
        }
    }

    /** Made again when they come back: the hands keep nothing of a player who has left. */
    @SubscribeEvent
    static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        PLAYERS.keySet().removeIf(key -> key.asker().equals(event.getEntity().getUUID()));
        ANGLERS.keySet().removeIf(key -> key.asker().equals(event.getEntity().getUUID()));
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        PLAYERS.clear();
        ANGLERS.clear();
    }
}
