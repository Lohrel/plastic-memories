package dev.lohrel.plasticmemories.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Living alongside FallingTree (ADR 021, 027). FallingTree fells a whole tree when a player breaks one
 * log: it listens to the break event. Her own break, made by her hands (Digging), is such an event, so
 * FallingTree brings the tree down for her as for a player, with her axe. Asking first whether the
 * player may break each log (BreakPermission) must not fell anything, so it is asked in FallingTree's
 * own kind of event, which FallingTree raises to ask protection mods and ignores itself. Found by name,
 * so the mod runs the same without FallingTree installed; if a FallingTree version changes the event,
 * the questions fall back to ordinary break events, and FallingTree may fell a tree on a question.
 */
final class FallingTreeCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger(FallingTreeCompat.class);
    private static final String MOD_ID = "fallingtree";
    private static final String EVENT = "fr.rakambda.fallingtree.neoforge.event.FallingTreeBlockBreakEvent";
    /** Warned once: a tree is up to 256 checks, and one line says it. */
    private static final AtomicBoolean WARNED = new AtomicBoolean();
    private static final AtomicBoolean SETTINGS_WARNED = new AtomicBoolean();
    private static final String SETTINGS_FILE = "fallingtree.json";
    /** FallingTree's own default: it leaves a tree of more logs than this standing. */
    private static final int DEFAULT_MAX_SIZE = 100;

    private FallingTreeCompat() {
    }

    /** Whether FallingTree is installed: then breaking one log may bring a whole tree down for her, as for a player. */
    static boolean loaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    /**
     * Whether FallingTree, as it is set up here, brings this tree down whole when she breaks its first log
     * with this tool: her hands never sneak, carry no player tags, and play in survival. Its settings file is
     * read again when it changes; where it cannot be read, or reads oddly, FallingTree's defaults are assumed.
     */
    static boolean fellsWhole(TreeShape.Tree tree, BlockState log, ItemStack tool) {
        if (!loaded()) {
            return false;
        }
        Predicate<String> isLog = entry -> entry.startsWith("#")
                ? log.is(TagKey.create(Registries.BLOCK, ResourceLocation.parse(entry.substring(1))))
                : BuiltInRegistries.BLOCK.getKey(log.getBlock()).toString().equals(entry);
        Predicate<String> isTool = entry -> entry.startsWith("#")
                ? tool.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(entry.substring(1))))
                : BuiltInRegistries.ITEM.getKey(tool.getItem()).toString().equals(entry);
        try {
            return fells(Settings.current(), tree.logs().size(), isLog, isTool);
        } catch (RuntimeException odd) {
            warnOnce(odd);
            return fells(new JsonObject(), tree.logs().size(), isLog, isTool);
        }
    }

    /**
     * Whether these settings fell a tree of this many logs for her: package-private for its unit test.
     *
     * @param isLog  whether a block entry of the settings (an id, or a #tag) is the tree's wood
     * @param isTool whether a tool entry is the tool she cuts with
     */
    static boolean fells(JsonObject settings, int logs, Predicate<String> isLog, Predicate<String> isTool) {
        JsonObject trees = object(settings, "trees");
        JsonObject tools = object(settings, "tools");
        if (!bool(trees, "treeBreaking", true) || logs > integer(trees, "maxSize", DEFAULT_MAX_SIZE)
                // Shifting down takes a log off the top for each one cut at the bottom: never the whole tree.
                || "SHIFT_DOWN".equals(string(trees, "breakMode", "INSTANTANEOUS"))
                || strings(trees, "deniedLogs").stream().anyMatch(isLog)) {
            return false;
        }
        // Felling only for players who sneak, or who carry a tag, or with a chopper enchantment: her hands
        // never sneak and carry no tags, and her axe is enchanted as it is.
        if ("SNEAK_ENABLE".equals(string(settings, "sneakMode", "SNEAK_DISABLE"))
                || !strings(object(settings, "player"), "allowedTags").isEmpty()
                || bool(object(settings, "enchantment"), "requireEnchantment", false)) {
            return false;
        }
        List<String> allowed = strings(tools, "allowed");
        return strings(tools, "denied").stream().noneMatch(isTool)
                && (bool(tools, "ignoreTools", false) || allowed.isEmpty() || allowed.stream().anyMatch(isTool));
    }

    private static JsonObject object(JsonObject parent, String key) {
        return parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
    }

    private static boolean bool(JsonObject parent, String key, boolean otherwise) {
        return parent.has(key) ? parent.get(key).getAsBoolean() : otherwise;
    }

    private static int integer(JsonObject parent, String key, int otherwise) {
        return parent.has(key) ? parent.get(key).getAsInt() : otherwise;
    }

    private static String string(JsonObject parent, String key, String otherwise) {
        return parent.has(key) ? parent.get(key).getAsString() : otherwise;
    }

    /** The list's entries that say something: a blank one names nothing. */
    private static List<String> strings(JsonObject parent, String key) {
        if (!parent.has(key) || !parent.get(key).isJsonArray()) {
            return List.of();
        }
        return parent.getAsJsonArray(key).asList().stream()
                .map(JsonElement::getAsString)
                .filter(entry -> !entry.isBlank())
                .toList();
    }

    private static void warnOnce(Exception unreadable) {
        if (!SETTINGS_WARNED.getAndSet(true)) {
            LOGGER.warn("Plastic Memories: could not read FallingTree's settings ({}); its defaults are assumed.",
                    unreadable.toString());
        }
    }

    /** FallingTree's settings file, read again when it changes. */
    private static final class Settings {
        private static long readAt = Long.MIN_VALUE;
        private static JsonObject read = new JsonObject();

        static synchronized JsonObject current() {
            Path file = FMLPaths.CONFIGDIR.get().resolve(SETTINGS_FILE);
            try {
                long changed = Files.isRegularFile(file) ? Files.getLastModifiedTime(file).toMillis() : 0L;
                if (changed != readAt) {
                    readAt = changed;
                    read = changed == 0L ? new JsonObject() : parse(file);
                }
            } catch (IOException | RuntimeException unreadable) {
                warnOnce(unreadable);
                read = new JsonObject();
            }
            return read;
        }

        private static JsonObject parse(Path file) throws IOException {
            try (Reader reader = Files.newBufferedReader(file)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }

    /** A break event FallingTree will leave alone, when FallingTree is installed; otherwise empty. */
    static Optional<BlockEvent.BreakEvent> breakEvent(Level level, BlockPos pos, BlockState state, Player player) {
        return Holder.CONSTRUCTOR.flatMap(constructor -> {
            try {
                return Optional.of(constructor.newInstance(level, pos, state, player));
            } catch (ReflectiveOperationException failure) {
                if (!WARNED.getAndSet(true)) {
                    LOGGER.warn("Plastic Memories: could not ask in FallingTree's terms ({}); FallingTree may "
                            + "fell trees in the player's name when an NPC chops.", failure.toString());
                }
                return Optional.empty();
            }
        });
    }

    /** Looked up once, the first time anything is felled: by then every mod is loaded. */
    private static final class Holder {
        private static final Optional<Constructor<? extends BlockEvent.BreakEvent>> CONSTRUCTOR = find();

        private static Optional<Constructor<? extends BlockEvent.BreakEvent>> find() {
            if (!ModList.get().isLoaded(MOD_ID)) {
                return Optional.empty();
            }
            try {
                return Optional.of(Class.forName(EVENT).asSubclass(BlockEvent.BreakEvent.class)
                        .getConstructor(Level.class, BlockPos.class, BlockState.class, Player.class));
            } catch (ReflectiveOperationException | ClassCastException | LinkageError changed) {
                // A FallingTree version that changed its event: felling still works; FallingTree may
                // then react to her first log as a player's.
                LOGGER.warn("Plastic Memories: FallingTree is installed but its break event was not found ({}); "
                        + "NPC wood-cutting may trigger it.", changed.toString());
                return Optional.empty();
            }
        }
    }
}
