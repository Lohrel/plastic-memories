package dev.lohrel.plasticmemories.client.parts;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.appearance.PartRequests;
import dev.lohrel.plasticmemories.network.NpcPartDataPayload;
import dev.lohrel.plasticmemories.network.NpcPartInbox;
import dev.lohrel.plasticmemories.network.NpcPartRequestPayload;
import dev.lohrel.plasticmemories.npc.PartPixels;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side: the drawn parts this client has (ADR 018), by name. Looked for in memory, then in the
 * cache folder, then asked of the server (one request per tick, see PartRequests); whatever arrives is
 * checked against its name before use, so a wrong or damaged copy is never drawn.
 */
public final class DrawnParts {
    private static final Logger LOGGER = LoggerFactory.getLogger(DrawnParts.class);
    /** 16 KB each: 8 MB at most in memory; the rest stay on disk. */
    private static final int KEPT = 512;
    /** The cache folder keeps this many parts (16 KB each: 32 MB), checked every so many writes. */
    private static final int CACHE_FILES = 2048;
    private static final int PRUNE_EVERY = 64;

    private static final Map<String, byte[]> KNOWN = new LinkedHashMap<>(16, 0.75f, true);
    private static final PartRequests REQUESTS = new PartRequests();
    /** Parts looked for in the cache folder and not found: not looked for again every frame. */
    private static final Set<String> NOT_ON_DISK = new HashSet<>();
    private static int writes;

    private DrawnParts() {
    }

    /** The part's pixels if this client has them; if not, asks the server and says empty for now. */
    public static synchronized Optional<byte[]> pixels(String id) {
        byte[] known = KNOWN.get(id);
        if (known != null) {
            return Optional.of(known);
        }
        byte[] cached = NOT_ON_DISK.contains(id) ? null : readCache(id);
        if (cached != null) {
            keep(id, cached);
            return Optional.of(cached);
        }
        NOT_ON_DISK.add(id);
        if (PartPixels.isDrawnId(id)) {
            REQUESTS.want(id, System.nanoTime());
        }
        return Optional.empty();
    }

    /** Only what is already here, without asking anyone: for uploading a part before a save. */
    public static synchronized Optional<byte[]> local(String id) {
        byte[] known = KNOWN.get(id);
        return Optional.ofNullable(known != null ? known : NOT_ON_DISK.contains(id) ? null : readCache(id));
    }

    /** Adds a part this client made or read from its own folder; returns its name. */
    public static synchronized String remember(byte[] rgba) {
        byte[] pixels = PartPixels.canonical(rgba);
        String id = PartPixels.idOf(pixels);
        if (!KNOWN.containsKey(id)) {
            keep(id, pixels);
            writeCache(id, pixels);
        }
        return id;
    }

    /** Each client tick: takes in the parts the server sent, and asks for the next one wanted. */
    public static synchronized void takeDelivered() {
        for (NpcPartDataPayload part : NpcPartInbox.drain()) {
            if (part.pixels().length == 0) {
                // The world does not have it; asking again will not help until something changes.
                REQUESTS.absent(part.id());
                continue;
            }
            if (!PartPixels.isDrawnId(part.id()) || !part.id().equals(PartPixels.idOf(part.pixels()))) {
                LOGGER.warn("Plastic Memories: a drawn part from the server did not match its name; ignored.");
                continue;
            }
            byte[] pixels = PartPixels.canonical(part.pixels());
            keep(part.id(), pixels);
            writeCache(part.id(), pixels);
            NOT_ON_DISK.remove(part.id());
            REQUESTS.arrived(part.id());
        }
        if (Minecraft.getInstance().getConnection() != null) {
            String next = REQUESTS.next(System.nanoTime());
            if (next != null) {
                PacketDistributor.sendToServer(new NpcPartRequestPayload(next));
            }
        }
    }

    /** On leaving a world: a new world may have the parts this one lacked. */
    public static synchronized void forgetAsked() {
        REQUESTS.clear();
        NOT_ON_DISK.clear();
        NpcPartInbox.clear();
    }

    /**
     * Keeps the cache folder to the most recently written parts. Parts of the player's own drawings
     * live in their own folder and are never touched here; anything removed is fetched again if needed.
     */
    private static void prune() throws IOException {
        List<Path> files;
        try (Stream<Path> listing = Files.list(cacheFolder())) {
            files = listing.filter(file -> file.toString().endsWith(".rgba")).collect(Collectors.toList());
        }
        if (files.size() <= CACHE_FILES) {
            return;
        }
        files.sort(Comparator.comparing(DrawnParts::modified));
        for (Path old : files.subList(0, files.size() - CACHE_FILES)) {
            Files.deleteIfExists(old);
            NOT_ON_DISK.add(PartPixels.PREFIX + old.getFileName().toString().replace(".rgba", ""));
        }
    }

    private static long modified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException gone) {
            return 0;
        }
    }

    private static void keep(String id, byte[] pixels) {
        KNOWN.put(id, pixels);
        while (KNOWN.size() > KEPT) {
            KNOWN.remove(KNOWN.keySet().iterator().next());
        }
    }

    static Path cacheFolder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(PlasticMemories.MOD_ID)
                .resolve("appearance").resolve("cache");
    }

    /** Named without the "c:" so the file name works everywhere. */
    private static Path cacheFile(String id) {
        return cacheFolder().resolve(id.substring(PartPixels.PREFIX.length()) + ".rgba");
    }

    private static byte[] readCache(String id) {
        if (!PartPixels.isDrawnId(id)) {
            return null;
        }
        Path file = cacheFile(id);
        try {
            if (!Files.isRegularFile(file) || Files.size(file) != PartPixels.BYTES) {
                return null;
            }
            byte[] pixels = Files.readAllBytes(file);
            return id.equals(PartPixels.idOf(pixels)) ? PartPixels.canonical(pixels) : null;
        } catch (IOException | IllegalArgumentException unreadable) {
            return null;
        }
    }

    private static void writeCache(String id, byte[] pixels) {
        try {
            Files.createDirectories(cacheFolder());
            Files.write(cacheFile(id), pixels);
            NOT_ON_DISK.remove(id);
            if (++writes % PRUNE_EVERY == 0) {
                prune();
            }
        } catch (IOException failure) {
            LOGGER.warn("Plastic Memories: could not cache a drawn part: {}", failure.getMessage());
        }
    }
}
