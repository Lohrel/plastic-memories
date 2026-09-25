package dev.lohrel.plasticmemories.client.parts;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class PartFilesTest {
    @TempDir
    Path folder;

    private Path part(String name, int content) throws IOException {
        return Files.write(folder.resolve(name + ".png"), new byte[] {(byte) content});
    }

    /** Deleting takes the file by its exact name: "hat " (dropped in by hand) is not "hat". */
    @Test
    void deletingTakesExactlyThatFile() throws IOException {
        part("hat ", 1);
        part("hat", 2);
        part("my hat (1)", 3);

        PartFiles.delete(folder, "hat ");
        PartFiles.delete(folder, "my hat (1)");

        assertFalse(Files.exists(folder.resolve("hat .png")));
        assertFalse(Files.exists(folder.resolve("my hat (1).png")));
        assertTrue(Files.exists(folder.resolve("hat.png")));
    }

    @Test
    void nothingOutsideTheFolderCanBeNamed() throws IOException {
        Files.write(folder.resolveSibling("outside.png"), new byte[] {1});
        assertThrows(IllegalArgumentException.class, () -> PartFiles.delete(folder, "../outside"));
        assertThrows(IllegalArgumentException.class, () -> PartFiles.delete(folder, ""));
        assertTrue(Files.exists(folder.resolveSibling("outside.png")));
    }

    @Test
    void renamingMovesThePartUnderAProperName() throws IOException {
        part("Shinobu Clothing", 7);

        PartFiles.rename(folder, "Shinobu Clothing", "Shinobu dress");

        assertFalse(Files.exists(folder.resolve("Shinobu Clothing.png")));
        assertArrayEquals(new byte[] {7}, Files.readAllBytes(folder.resolve("Shinobu dress.png")));
    }

    @Test
    void renamingNeverOverwritesAnotherPart() throws IOException {
        part("a", 1);
        part("b", 2);

        assertThrows(IllegalArgumentException.class, () -> PartFiles.rename(folder, "a", "b"));
        assertThrows(IllegalArgumentException.class, () -> PartFiles.rename(folder, "a", "bad/name"));
        assertArrayEquals(new byte[] {2}, Files.readAllBytes(folder.resolve("b.png")));
        assertTrue(Files.exists(folder.resolve("a.png")));
    }

    /** "hat" to "Hat": through a name in between, since on Windows and macOS they are one file. */
    @Test
    void renamingCanChangeOnlyTheCase() throws IOException {
        part("hat", 5);

        PartFiles.rename(folder, "hat", "Hat");

        try (var files = Files.list(folder)) {
            assertEquals(List.of("Hat.png"), files.map(file -> file.getFileName().toString()).toList());
        }
    }

    @Test
    void aPartThatIsGoneSaysSoPlainly() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> PartFiles.rename(folder, "missing", "found"));
        assertEquals("\"missing\" is not there any more.", failure.getMessage());
    }

    /** Where "hat" and "Hat" are two parts, renaming one onto the other is refused, and both stay. */
    @Test
    void aCaseOnlyRenameNeverTakesAnotherPart() throws IOException {
        part("hat", 1);
        part("Hat", 2);

        assertThrows(IllegalArgumentException.class, () -> PartFiles.rename(folder, "hat", "Hat"));
        assertArrayEquals(new byte[] {1}, Files.readAllBytes(folder.resolve("hat.png")));
        assertArrayEquals(new byte[] {2}, Files.readAllBytes(folder.resolve("Hat.png")));
    }
}
