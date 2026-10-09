package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

/** What she holds for whom (ADR 027 §2): what she took for a player is theirs until handed over. */
final class HeldForTest {
    private final UUID asker = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    @Test
    void whatSheTookForSomeoneIsTheirsAndNoOneElses() {
        SimpleContainer pack = new SimpleContainer(new ItemStack(Items.IRON_INGOT, 6));
        HeldFor held = new HeldFor();
        held.took(asker, new ItemStack(Items.IRON_INGOT, 4), pack);

        assertEquals(4, held.allowance(asker, pack, false).total(stack -> true), "held for them");
        assertEquals(0, held.allowance(other, pack, false).total(stack -> true), "not for anyone else");
        assertEquals(6, held.allowance(asker, pack, true).total(stack -> true), "theirs, and her own two");
        assertEquals(2, held.allowance(other, pack, true).total(stack -> true), "only her own two");
    }

    /** Kinds, not stacks: a plain pickaxe held for them is not her own named one. */
    @Test
    void kindsAreToldApartByWhatTheyAre() {
        ItemStack hers = new ItemStack(Items.IRON_PICKAXE);
        hers.set(DataComponents.CUSTOM_NAME, Component.literal("Hers"));
        SimpleContainer pack = new SimpleContainer(hers, new ItemStack(Items.IRON_PICKAXE));
        HeldFor held = new HeldFor();
        held.took(asker, new ItemStack(Items.IRON_PICKAXE), pack);

        HeldFor.Allowance theirs = held.allowance(asker, pack, false);
        assertEquals(0, theirs.left(hers));
        assertEquals(1, theirs.left(pack.getItem(1)));
    }

    /** What she no longer carries cannot be handed over, whatever was held: the record never exceeds the pack. */
    @Test
    void neverMoreThanSheCarries() {
        SimpleContainer pack = new SimpleContainer(new ItemStack(Items.BREAD, 3));
        HeldFor held = new HeldFor();
        held.took(asker, new ItemStack(Items.BREAD, 5), pack);

        assertEquals(3, held.allowance(asker, pack, false).total(stack -> true));
    }

    /** Handed over, used up: what was held for them goes first, and then nothing is held. */
    @Test
    void whatIsGivenIsNoLongerHeld() {
        SimpleContainer pack = new SimpleContainer(new ItemStack(Items.BREAD, 3));
        HeldFor held = new HeldFor();
        held.took(asker, new ItemStack(Items.BREAD, 3), pack);
        pack.getItem(0).shrink(3);
        held.gave(asker, new ItemStack(Items.BREAD, 3));

        assertTrue(held.isEmpty());
    }

    /**
     * Where her record says more than she carries (something left her pack another way), whoever asks goes
     * short, never someone else: contested things go to nobody until it is settled (by time, at worst).
     */
    @Test
    void aStaleRecordFailsClosed() {
        SimpleContainer pack = new SimpleContainer(new ItemStack(Items.COD, 4));
        HeldFor held = new HeldFor();
        held.took(other, new ItemStack(Items.COD, 4), pack);
        held.took(asker, new ItemStack(Items.COD, 4), pack);

        assertEquals(0, held.allowance(asker, pack, false).total(stack -> true));
        assertEquals(0, held.allowance(other, pack, false).total(stack -> true));
        assertEquals(0, held.allowance(asker, pack, true).total(stack -> true), "nor as her own");
    }

    /**
     * What she holds for someone never lapses into hers: food held for one player is not shared with another,
     * however long they take to come back (review, round four).
     */
    @Test
    void whatSheHoldsNeverBecomesHersToShare() {
        SimpleContainer pack = new SimpleContainer(new ItemStack(Items.BREAD, 3));
        HeldFor held = new HeldFor();
        held.took(other, new ItemStack(Items.BREAD, 3), pack);

        assertEquals(0, held.allowance(asker, pack, true).total(stack -> true));
        assertEquals(3, held.allowance(other, pack, false).total(stack -> true), "still theirs");
    }

    @Test
    void itIsSavedWithHer() {
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        SimpleContainer pack = new SimpleContainer(new ItemStack(Items.IRON_INGOT, 4));
        HeldFor held = new HeldFor();
        held.took(asker, new ItemStack(Items.IRON_INGOT, 4), pack);

        HeldFor loaded = HeldFor.load(held.save(registries), registries);

        assertEquals(4, loaded.allowance(asker, pack, false).total(stack -> true));
        assertEquals(0, loaded.allowance(other, pack, false).total(stack -> true));
    }
}
