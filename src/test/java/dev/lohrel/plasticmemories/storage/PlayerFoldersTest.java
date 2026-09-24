package dev.lohrel.plasticmemories.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class PlayerFoldersTest {
    @TempDir
    Path config;

    /** A player told to "drop cards into character-cards" has to find that folder already there. */
    @Test
    void theFoldersPlayersDropFilesIntoExistFromTheStart() {
        PlayerFolders.create(config);

        assertTrue(Files.isDirectory(config.resolve("character-cards")));
        assertTrue(Files.isDirectory(config.resolve("lorebook-inbox")));
    }

    @Test
    void whatIsAlreadyThereIsKept() throws Exception {
        Files.createDirectories(config.resolve("character-cards"));
        Files.writeString(config.resolve("character-cards/Hilary.png"), "card");

        PlayerFolders.create(config);

        assertEquals("card", Files.readString(config.resolve("character-cards/Hilary.png")));
    }
}
