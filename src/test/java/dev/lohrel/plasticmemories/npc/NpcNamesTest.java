package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

final class NpcNamesTest {
    @Test
    void aNameIsTrimmedAndKept() {
        assertEquals(Optional.of("Nadia Frost"), NpcNames.clean("  Nadia Frost "));
        assertEquals(Optional.of("Ísolde-Mae"), NpcNames.clean("Ísolde-Mae"));
    }

    /** Whatever a hostile client sends: nothing blank, nothing endless, no colour codes or line breaks. */
    @Test
    void whatCannotBeANameIsRefused() {
        assertEquals(Optional.empty(), NpcNames.clean("   "));
        assertEquals(Optional.empty(), NpcNames.clean(null));
        assertEquals(Optional.empty(), NpcNames.clean("x".repeat(NpcNames.MAX_LENGTH + 1)));
        assertEquals(Optional.empty(), NpcNames.clean("§cRed"));
        // Invisible characters that can make a name tag read as another name.
        assertEquals(Optional.empty(), NpcNames.clean("Nad\u202Eaid"));
        assertEquals(Optional.empty(), NpcNames.clean("Na\u200Bdia"));
        assertEquals(Optional.empty(), NpcNames.clean("two\nlines"));
    }
}
