package dev.lohrel.plasticmemories.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The folders a player puts their own files into: character cards, and lorebooks to import. Made
 * as soon as the mod runs, so the instructions ("drop them into character-cards") point somewhere
 * that exists, rather than only after the screen that reads the folder was first opened.
 */
public final class PlayerFolders {
    public static final String CHARACTER_CARDS = "character-cards";
    public static final String LOREBOOK_INBOX = "lorebook-inbox";
    private static final Logger LOGGER = LoggerFactory.getLogger(PlayerFolders.class);

    private PlayerFolders() {
    }

    /** @param config this mod's config folder, {@code config/plastic_memories/} */
    public static void create(Path config) {
        for (String name : List.of(CHARACTER_CARDS, LOREBOOK_INBOX)) {
            try {
                Files.createDirectories(config.resolve(name));
            } catch (IOException failure) {
                // Not fatal: the screens that read these folders make them again, and say so if they cannot.
                LOGGER.warn("Plastic Memories: could not create {}.", config.resolve(name), failure);
            }
        }
    }
}
