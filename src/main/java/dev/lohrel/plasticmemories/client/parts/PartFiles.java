package dev.lohrel.plasticmemories.client.parts;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Renaming and deleting the player's own part files, within one layer's folder and nothing outside
 * it. A part is named exactly as its file is, so a file dropped in by hand ("hat (1).png") can be
 * tidied up too; a new name must be one the editor would write.
 */
final class PartFiles {
    private PartFiles() {
    }

    static void delete(Path folder, String name) throws IOException {
        Files.deleteIfExists(inFolder(folder, name));
    }

    /** Never over another part: the player chooses what goes, by deleting it first. */
    static void rename(Path folder, String from, String to) throws IOException {
        if (!LocalParts.savedName(to)) {
            throw new IllegalArgumentException("A part name is 1 to " + LocalParts.MAX_NAME
                    + " letters, digits, spaces, - or _.");
        }
        Path source = inFolder(folder, from);
        Path target = inFolder(folder, to);
        if (!Files.exists(source)) {
            throw new IllegalArgumentException("\"" + from + "\" is not there any more.");
        }
        // Another part, not this one under another case (on Linux "hat" and "Hat" are two files).
        if (Files.exists(target) && !Files.isSameFile(source, target)) {
            throw new IllegalArgumentException("\"" + to + "\" exists already.");
        }
        if (from.equalsIgnoreCase(to)) {
            // "hat" to "Hat": one file on Windows and macOS, where a move onto itself does nothing.
            Path between = folder.resolve(".renaming-" + UUID.randomUUID() + ".png");
            Files.move(source, between);
            Files.move(between, target);
            return;
        }
        Files.move(source, target);
    }

    private static Path inFolder(Path folder, String name) {
        if (name == null || name.isEmpty() || name.contains("/") || name.contains(File.separator)) {
            throw new IllegalArgumentException("Not a part name: " + name);
        }
        Path file = folder.resolve(name + ".png").normalize();
        if (!folder.normalize().equals(file.getParent())) {
            throw new IllegalArgumentException("Not a part name: " + name);
        }
        return file;
    }
}
