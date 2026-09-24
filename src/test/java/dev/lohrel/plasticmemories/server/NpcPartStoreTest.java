package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.PartPixels;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.Test;

final class NpcPartStoreTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private static byte[] part(int shade) {
        byte[] pixels = new byte[PartPixels.BYTES];
        pixels[0] = (byte) shade;
        pixels[1] = (byte) (shade >> 8);
        pixels[3] = (byte) 255;
        return pixels;
    }

    @Test
    void aStoredPartCanBeFetchedByItsName() {
        NpcPartStore store = new NpcPartStore();
        NpcPartStore.Stored stored = store.put(part(1), ALICE, 100);

        assertEquals(NpcPartStore.Result.STORED, stored.result());
        assertEquals(PartPixels.idOf(part(1)), stored.id());
        assertArrayEquals(part(1), store.get(stored.id()).orElseThrow());
    }

    @Test
    void theSamePartTwiceIsStoredOnce() {
        NpcPartStore store = new NpcPartStore();
        store.put(part(1), ALICE, 100);

        assertEquals(NpcPartStore.Result.ALREADY_STORED, store.put(part(1), BOB, 200).result());
        assertEquals(1, store.size());
    }

    @Test
    void eachPlayerHasALimitAndSoDoesTheWorld() {
        NpcPartStore store = new NpcPartStore(2, 3);
        UUID npc = UUID.randomUUID();
        store.wear(npc, List.of(store.put(part(1), ALICE, 0).id(), store.put(part(2), ALICE, 0).id()));

        assertEquals(NpcPartStore.Result.PLAYER_LIMIT, store.put(part(3), ALICE, 0).result());
        store.wear(UUID.randomUUID(), List.of(store.put(part(4), BOB, 0).id()));
        assertEquals(NpcPartStore.Result.WORLD_LIMIT, store.put(part(5), BOB, 0).result());
        // A part already there costs nothing, even at the limit.
        assertEquals(NpcPartStore.Result.ALREADY_STORED, store.put(part(1), ALICE, 0).result());
    }

    @Test
    void partsSurviveASave() {
        NpcPartStore store = new NpcPartStore();
        String id = store.put(part(7), ALICE, 100).id();
        store.wear(MIA, List.of(id));

        NpcPartStore loaded = NpcPartStore.load(store.save());

        assertArrayEquals(part(7), loaded.get(id).orElseThrow());
        assertEquals(NpcPartStore.Result.PLAYER_LIMIT,
                new NpcPartStore(1, 10).withAll(loaded).put(part(8), ALICE, 0).result());
    }

    /** A part whose pixels do not match its name is not served, but it is not deleted either. */
    @Test
    void aDamagedPartIsKeptButNeverServed() throws Exception {
        CompoundTag saved = new NpcPartStore().save();
        CompoundTag bad = new CompoundTag();
        bad.putByteArray("Pixels", part(9));
        String wrongName = "c:" + "0".repeat(32);
        saved.getCompound("Parts").put(wrongName, bad);

        NpcPartStore loaded = NpcPartStore.load(saved);

        assertFalse(loaded.has(wrongName));
        assertTrue(loaded.save().getCompound("Parts").contains(wrongName));
    }

    @Test
    void fieldsFromANewerBuildAreKept() throws Exception {
        NpcPartStore store = new NpcPartStore();
        String id = store.put(part(3), ALICE, 5).id();
        CompoundTag saved = store.save();
        saved.getCompound("Parts").getCompound(id).putString("Tag", "hat");
        saved.putString("Extra", "kept");

        CompoundTag again = NpcPartStore.load(saved).save();

        assertEquals("hat", again.getCompound("Parts").getCompound(id).getString("Tag"));
        assertEquals("kept", again.getString("Extra"));
    }

    @Test
    void aStoreFromANewerFormatIsReadOnlyAndKeptAsItWas() throws Exception {
        CompoundTag future = TagParser.parseTag("{Version: 99, Parts: {}, Whatever: 1b}");

        NpcPartStore loaded = NpcPartStore.load(future);

        assertEquals(NpcPartStore.Result.READ_ONLY, loaded.put(part(1), ALICE, 0).result());
        assertEquals(future, loaded.save());
    }

    /** Frozen: a store written by the first release must load forever (AGENTS.md). */
    @Test
    void theFirstFormatStillLoads() throws Exception {
        String text = new String(NpcPartStoreTest.class.getResourceAsStream("/compat/npc_parts_v1.snbt").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        CompoundTag saved = TagParser.parseTag(text);
        String id = saved.getCompound("Parts").getAllKeys().iterator().next();

        NpcPartStore loaded = NpcPartStore.load(saved);

        assertTrue(loaded.has(id));
        assertEquals((byte) 200, loaded.get(id).orElseThrow()[0]);
        assertEquals(saved, loaded.save());
    }

    /** Past the grace a just-uploaded part has (NEW_PART_GRACE_TICKS). */
    private static final long LATER = NpcPartStore.NEW_PART_GRACE_TICKS + 1;
    private static final UUID MIA = UUID.fromString("00000000-0000-0000-0000-0000000000f1");
    private static final UUID RIN = UUID.fromString("00000000-0000-0000-0000-0000000000f2");

    /** At the limit, a part no NPC wears gives up its place; a worn one never does. */
    @Test
    void aPlayerAtTheLimitReusesTheSlotOfAPartNobodyWears() {
        NpcPartStore store = new NpcPartStore(2, 10);
        String worn = store.put(part(1), ALICE, 0).id();
        String unworn = store.put(part(2), ALICE, 0).id();
        store.wear(MIA, List.of(worn));

        NpcPartStore.Stored third = store.put(part(3), ALICE, LATER);

        assertEquals(NpcPartStore.Result.STORED, third.result());
        assertTrue(store.has(worn));
        assertFalse(store.has(unworn));
    }

    @Test
    void whenEveryPartIsWornTheLimitHolds() {
        NpcPartStore store = new NpcPartStore(1, 10);
        store.wear(MIA, List.of(store.put(part(1), ALICE, 0).id()));

        assertEquals(NpcPartStore.Result.PLAYER_LIMIT, store.put(part(2), ALICE, 0).result());
    }

    @Test
    void theWorldLimitFreesTheOldestUnwornPart() {
        NpcPartStore store = new NpcPartStore(10, 2);
        String oldest = store.put(part(1), ALICE, 0).id();
        String newer = store.put(part(2), BOB, 0).id();

        assertEquals(NpcPartStore.Result.STORED, store.put(part(3), BOB, LATER).result());
        assertFalse(store.has(oldest));
        assertTrue(store.has(newer));
    }

    /** Changing clothes, or the NPC dying, stops it wearing the old parts. */
    @Test
    void wearingFollowsTheNpc() {
        NpcPartStore store = new NpcPartStore(1, 10);
        String first = store.put(part(1), ALICE, 0).id();
        store.wear(MIA, List.of(first));
        store.wear(RIN, List.of(first));
        store.wear(MIA, List.of());
        assertEquals(NpcPartStore.Result.PLAYER_LIMIT, store.put(part(2), ALICE, 0).result());

        store.unwear(RIN);

        assertEquals(NpcPartStore.Result.STORED, store.put(part(2), ALICE, LATER).result());
    }

    @Test
    void whoWearsAPartSurvivesASave() {
        NpcPartStore store = new NpcPartStore();
        String id = store.put(part(1), ALICE, 0).id();
        store.wear(MIA, List.of(id));

        NpcPartStore loaded = new NpcPartStore(1, 10).withAll(NpcPartStore.load(store.save()));

        assertEquals(NpcPartStore.Result.PLAYER_LIMIT, loaded.put(part(2), ALICE, 0).result());
    }

    @Test
    void anOperatorCanClearEveryUnwornPart() {
        NpcPartStore store = new NpcPartStore();
        String worn = store.put(part(1), ALICE, 0).id();
        store.put(part(2), ALICE, 0);
        store.put(part(3), BOB, 0);
        store.wear(MIA, List.of(worn));

        assertEquals(2, store.removeUnworn());
        assertEquals(1, store.size());
    }

    /** An older build still shows what it can check: every part is named by its own pixels. */
    @Test
    void aNewerStoreStillServesItsParts() {
        NpcPartStore store = new NpcPartStore();
        String id = store.put(part(4), ALICE, 0).id();
        CompoundTag future = store.save();
        future.putInt("Version", 99);

        NpcPartStore loaded = NpcPartStore.load(future);

        assertArrayEquals(part(4), loaded.get(id).orElseThrow());
        assertEquals(NpcPartStore.Result.READ_ONLY, loaded.put(part(5), ALICE, 0).result());
        assertEquals(future, loaded.save());
    }

    /**
     * A look with two new parts uploads them one after the other, before the look claims them: the
     * second must not push out the first, however full the player's limit.
     */
    @Test
    void aPartJustUploadedIsNotFreedForTheNextOne() {
        NpcPartStore store = new NpcPartStore(2, 10);
        store.wear(MIA, List.of(store.put(part(1), ALICE, 0).id()));
        String first = store.put(part(2), ALICE, 1000).id();

        assertEquals(NpcPartStore.Result.PLAYER_LIMIT, store.put(part(3), ALICE, 1005).result());
        assertTrue(store.has(first));
        // Long after, a part still nobody wears gives up its place.
        assertEquals(NpcPartStore.Result.STORED,
                store.put(part(3), ALICE, 1000 + NpcPartStore.NEW_PART_GRACE_TICKS + 1).result());
    }

    /** An NPC seen again (loaded, or copied under a new id) is recorded as wearing its parts, once. */
    @Test
    void wearingTheSamePartsAgainChangesNothing() {
        NpcPartStore store = new NpcPartStore(1, 10);
        String id = store.put(part(1), ALICE, 0).id();
        store.wear(MIA, List.of(id));
        store.wear(MIA, List.of(id));
        store.unwear(MIA);

        assertEquals(1, store.removeUnworn());
    }

    /** Only a real change needs the world's parts file written again (it can be megabytes). */
    @Test
    void wearingSaysWhetherAnythingChanged() {
        NpcPartStore store = new NpcPartStore();
        String id = store.put(part(1), ALICE, 0).id();

        assertTrue(store.wear(MIA, List.of(id)));
        assertFalse(store.wear(MIA, List.of(id)));
        assertTrue(store.unwear(MIA));
        assertFalse(store.unwear(MIA));
    }
}
