package dev.lohrel.plasticmemories.home;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.Test;

final class HomesSavedDataTest {
    private static final UUID HOME = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MEMBER = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private static Home home() {
        return Home.create(HOME, OWNER, "minecraft:overworld", HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(20, 70, 20)))
                .withMember(MEMBER)
                .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(4, 63, 4)));
    }

    @Test
    void roundTripsHomes() {
        HomesSavedData data = HomesSavedData.load(new CompoundTag(), null);

        assertTrue(data.put(home()));
        HomesSavedData reloaded = HomesSavedData.load(data.save(new CompoundTag(), null), null);

        assertEquals(Optional.of(home()), reloaded.home(HOME));
        assertEquals(List.of(home()), reloaded.ownedBy(OWNER));
    }

    /** ADR 034 §3: the shower spot is kept with its home. */
    @Test
    void theShowerIsKept() {
        HomesSavedData data = HomesSavedData.load(new CompoundTag(), null);
        Home showered = home().withArea(HomeArea.BATHROOM, HomeBox.of(new BlockPos(10, 61, 10), new BlockPos(12, 63, 12)))
                .withShower(new BlockPos(11, 62, 11));
        assertTrue(data.put(showered));
        HomesSavedData reloaded = HomesSavedData.load(data.save(new CompoundTag(), null), null);
        assertEquals(Optional.of(new BlockPos(11, 62, 11)), reloaded.home(HOME).orElseThrow().shower());
    }

    @Test
    void aRemovedHomeIsGone() {
        HomesSavedData data = HomesSavedData.load(new CompoundTag(), null);
        data.put(home());

        assertTrue(data.remove(HOME));
        assertEquals(Optional.empty(), HomesSavedData.load(data.save(new CompoundTag(), null), null).home(HOME));
    }

    @Test
    void worldSavedByANewerVersionIsWrittenBackUntouchedAndRejectsEdits() {
        CompoundTag future = new CompoundTag();
        future.putInt("Version", 99);
        future.putString("SomethingNew", "keep me");

        HomesSavedData data = HomesSavedData.load(future.copy(), null);

        assertFalse(data.put(home()));
        assertEquals(future, data.save(new CompoundTag(), null));
    }

    @Test
    void entriesThatFailValidationAndUnknownAreasAreKeptOnSave() throws Exception {
        CompoundTag saved = TagParser.parseTag("""
                {Version: 1, Homes: {
                  "not-a-uuid": {Owner: "x"},
                  "00000000-0000-0000-0000-00000000000a": {Owner: "00000000-0000-0000-0000-000000000001", Members: [],
                    Dimension: "minecraft:overworld", Bounds: {Min: [I; 0, 60, 0], Max: [I; 20, 70, 20]},
                    Areas: {GARDEN: [{Min: [I; 1, 60, 1], Max: [I; 2, 61, 2]}]}, Colour: "blue"}}}""");

        HomesSavedData data = HomesSavedData.load(saved.copy(), null);
        data.put(data.home(HOME).orElseThrow().withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(5, 60, 5), new BlockPos(6, 61, 6))));
        CompoundTag written = data.save(new CompoundTag(), null).getCompound("Homes");

        assertTrue(written.contains("not-a-uuid"));
        CompoundTag entry = written.getCompound(HOME.toString());
        assertEquals("blue", entry.getString("Colour"));
        assertTrue(entry.getCompound("Areas").contains("GARDEN"), "an area this build does not know survives");
        assertTrue(entry.getCompound("Areas").contains("KITCHEN"));
    }

    /**
     * Frozen copy of the v1 save format. Never edit the fixture: if this test breaks, the change
     * needs a migration, not a new fixture.
     */
    @Test
    void version1SavesStillLoad() throws Exception {
        HomesSavedData data = HomesSavedData.load(fixture("/compat/homes_v1.snbt"), null);

        Home home = data.home(HOME).orElseThrow();
        assertEquals(OWNER, home.owner());
        assertTrue(home.belongs(MEMBER));
        assertEquals(Optional.of(HomeArea.KITCHEN), home.areaAt(new BlockPos(2, 61, 2)));
        assertEquals(Optional.of(HomeArea.STORAGE), home.areaAt(new BlockPos(17, 61, 17)));
        assertTrue(data.put(home), "a current-format save must be editable");
    }

    private static CompoundTag fixture(String resource) throws Exception {
        try (var stream = HomesSavedDataTest.class.getResourceAsStream(resource)) {
            return TagParser.parseTag(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
