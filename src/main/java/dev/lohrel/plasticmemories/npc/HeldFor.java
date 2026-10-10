package dev.lohrel.plasticmemories.npc;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * What she holds for whom (ADR 027 §2): what she took from a chest or a furnace for a player is theirs
 * until she hands it over, on that request or a later one, and never goes to anyone else, however it got
 * into that chest. Her own things are what she carries beyond it. Counted by kind (an item with its
 * components), not by stack, so a stack moved or copied does not change whose it is. It never lapses into
 * hers: what nobody comes back for waits, until put away or taken out of her pack. Kept on the entity as a
 * data attachment ({@link NpcAttachments}), so any NPC keeps it and it is saved with her.
 */
public final class HeldFor {
    /** Far more than a pack's slots and a few players need; the oldest goes first past it. */
    static final int MAX_ENTRIES = 256;

    private final List<Entry> entries = new ArrayList<>();

    private static final class Entry {
        final UUID player;
        final ItemStack kind;
        int count;

        Entry(UUID player, ItemStack kind, int count) {
            this.player = player;
            this.kind = kind.copyWithCount(1);
            this.count = count;
        }
    }

    /** She took these for this player. */
    public void took(UUID player, ItemStack taken, Container pack) {
        if (taken.isEmpty()) {
            return;
        }
        release(pack);
        for (Entry entry : entries) {
            if (entry.player.equals(player) && ItemStack.isSameItemSameComponents(entry.kind, taken)) {
                entry.count += taken.getCount();
                return;
            }
        }
        entries.add(new Entry(player, taken, taken.getCount()));
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(0);
        }
    }

    /** She handed these to this player, or used them for them: what was held for them goes first. */
    public void gave(UUID player, ItemStack given) {
        int left = given.getCount();
        Iterator<Entry> iterator = entries.iterator();
        while (iterator.hasNext() && left > 0) {
            Entry entry = iterator.next();
            if (entry.player.equals(player) && ItemStack.isSameItemSameComponents(entry.kind, given)) {
                int used = Math.min(entry.count, left);
                entry.count -= used;
                left -= used;
                if (entry.count <= 0) {
                    iterator.remove();
                }
            }
        }
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** At her death everything she carried drops, and with it whose it was. */
    public void clear() {
        entries.clear();
    }

    /**
     * What she may hand to this player now, kind by kind: what she holds for them, and her own things too
     * when {@code ownToo}; never what she holds for anyone else, and never more than she carries. Others'
     * shares are counted first: where the record and her pack disagree, it is the asker who goes short.
     */
    public Allowance allowance(UUID player, Container pack, boolean ownToo) {
        release(pack);
        List<Kind> kinds = new ArrayList<>();
        for (int slot = 0; slot < pack.getContainerSize(); slot++) {
            ItemStack stack = pack.getItem(slot);
            if (stack.isEmpty() || kinds.stream().anyMatch(kind -> kind.is(stack))) {
                continue;
            }
            int carried = count(pack, stack);
            int others = Math.min(carried, held(stack, entry -> !entry.player.equals(player)));
            int theirs = Math.min(carried - others, held(stack, entry -> entry.player.equals(player)));
            int own = carried - others - theirs;
            kinds.add(new Kind(stack.copyWithCount(1), theirs + (ownToo ? own : 0)));
        }
        return new Allowance(kinds);
    }

    /**
     * Whether one of this kind is hers to wear or use up (ADR 027 §1): her axe to chop with, never the one
     * she fetched for someone. Others' shares are counted first, so where the record and her pack disagree
     * she goes without; one she holds for nobody (worn, in her off hand) is hers. Using one held for the
     * asker would lose their claim too: wear changes the kind it is counted by.
     */
    public boolean ownOne(ItemStack stack, Container pack) {
        int held = held(stack, entry -> true);
        return held == 0 || count(pack, stack) > held;
    }

    /** Whether nothing of this kind is held for anyone: hers to move out of her pack. */
    public boolean heldForNobody(ItemStack stack) {
        return held(stack, entry -> true) == 0;
    }

    /** Forgotten: kinds she no longer carries at all (handed over another way, or taken out of her pack). */
    private void release(Container pack) {
        entries.removeIf(entry -> count(pack, entry.kind) == 0);
    }

    private int held(ItemStack kind, Predicate<Entry> whose) {
        return entries.stream()
                .filter(entry -> whose.test(entry) && ItemStack.isSameItemSameComponents(entry.kind, kind))
                .mapToInt(entry -> entry.count)
                .sum();
    }

    private static int count(Container pack, ItemStack kind) {
        int count = 0;
        for (int slot = 0; slot < pack.getContainerSize(); slot++) {
            ItemStack stack = pack.getItem(slot);
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, kind)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    public ListTag save(HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Entry entry : entries) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Player", entry.player);
            tag.put("Item", entry.kind.save(registries));
            tag.putInt("Count", entry.count);
            list.add(tag);
        }
        return list;
    }

    /** An entry this game cannot read (an item from a mod since removed) holds nothing it could hand over. */
    public static HeldFor load(ListTag list, HolderLookup.Provider registries) {
        HeldFor held = new HeldFor();
        for (int index = 0; index < list.size() && held.entries.size() < MAX_ENTRIES; index++) {
            CompoundTag tag = list.getCompound(index);
            if (!tag.hasUUID("Player") || !tag.contains("Item", Tag.TAG_COMPOUND) || tag.getInt("Count") <= 0) {
                continue;
            }
            ItemStack.parse(registries, tag.getCompound("Item"))
                    .filter(kind -> !kind.isEmpty())
                    .ifPresent(kind -> held.entries.add(new Entry(tag.getUUID("Player"), kind, tag.getInt("Count"))));
        }
        return held;
    }

    private record Kind(ItemStack kind, int[] left) {
        Kind(ItemStack kind, int left) {
            this(kind, new int[] {left});
        }

        boolean is(ItemStack stack) {
            return ItemStack.isSameItemSameComponents(kind, stack);
        }
    }

    /** How many of each kind she may still hand over to one player, used up as she does. */
    public static final class Allowance {
        private final List<Kind> kinds;

        private Allowance(List<Kind> kinds) {
            this.kinds = kinds;
        }

        public int left(ItemStack stack) {
            return kinds.stream().filter(kind -> kind.is(stack)).mapToInt(kind -> kind.left()[0]).findFirst().orElse(0);
        }

        public void use(ItemStack stack, int count) {
            kinds.stream().filter(kind -> kind.is(stack)).findFirst()
                    .ifPresent(kind -> kind.left()[0] = Math.max(0, kind.left()[0] - count));
        }

        public int total(Predicate<ItemStack> wanted) {
            return kinds.stream().filter(kind -> wanted.test(kind.kind())).mapToInt(kind -> kind.left()[0]).sum();
        }
    }
}
