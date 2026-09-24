package dev.lohrel.plasticmemories.decision;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Unpacks the decision model that the all-in-one jar carries into the config folder, so a player
 * who only installs the jar still gets the model.
 *
 * <p>The jar holds the model files and every supported platform's libraries under
 * {@code bundled/decision-model/}, with a manifest naming each file and its SHA-256. Only this
 * platform's libraries are unpacked, each checked against the manifest before it replaces anything.
 * The normal jar carries no manifest, and then nothing happens here.
 */
public final class BundledDecisionModel {
    /** Inside the jar, relative to {@link #ROOT}; also written last into the folder, as a receipt. */
    static final String MANIFEST = "bundle.properties";
    static final String ROOT = "/bundled/decision-model/";
    /** Present while unpacking: whatever an interrupted install left behind is ours to finish. */
    private static final String PENDING = MANIFEST + ".pending";
    private static final String NATIVE_PREFIX = DecisionModelFiles.NATIVE_DIRECTORY + "/";
    /** Held while unpacking, so two games sharing a config folder never write the same files at once. */
    private static final String LOCK = MANIFEST + ".lock";
    /**
     * One folder deep at most, and names that are ordinary files: no separators, and nothing starting
     * with a dot, which rules out "." and "..". Nothing in a manifest may point outside the folder.
     */
    private static final Pattern SAFE_NAME = Pattern.compile("(native/[a-z0-9-]+/)?[A-Za-z0-9_+-][A-Za-z0-9._+-]*");

    public enum Result {
        /** The normal jar: there is nothing to unpack. */
        NOT_BUNDLED,
        UP_TO_DATE,
        INSTALLED,
        /** A model is there that this jar did not put there, so it stays. */
        LEFT_ALONE,
        /** No libraries in the bundle for this platform, so there is nothing worth unpacking. */
        UNSUPPORTED_PLATFORM,
        /** Another game sharing this folder is unpacking right now; this one uses what it can. */
        BUSY,
        FAILED
    }

    private BundledDecisionModel() {
    }

    /** Unpacks from this mod's own jar into the given decision-model folder. */
    public static Result installFromJar(Path target) {
        return install(name -> BundledDecisionModel.class.getResourceAsStream(ROOT + name), target,
                platform(System.getProperty("os.name", ""), System.getProperty("os.arch", "")));
    }

    /**
     * @param resources opens a file from the bundle by its name in the manifest, or null if absent
     * @param platform  which {@code native/} subfolder to take, or null to take no libraries
     */
    static Result install(Function<String, InputStream> resources, Path target, String platform) {
        Properties manifest;
        String manifestText;
        try (InputStream stream = resources.apply(MANIFEST)) {
            if (stream == null) {
                return Result.NOT_BUNDLED;
            }
            manifestText = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            manifest = parse(manifestText);
        } catch (IOException failure) {
            return Result.FAILED;
        }
        if (platform == null) {
            return Result.UNSUPPORTED_PLATFORM;
        }
        Map<String, String> files = files(manifest);
        if (files == null) {
            return Result.FAILED;
        }
        try {
            Files.createDirectories(target);
            try (FileChannel channel = FileChannel.open(target.resolve(LOCK),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock lock = channel.tryLock()) {
                if (lock == null) {
                    return Result.BUSY;
                }
                return installLocked(resources, target, platform, manifestText, files);
            }
        } catch (OverlappingFileLockException | IOException failure) {
            return Result.FAILED;
        }
    }

    /** Whether an unpack began here and never finished: what is on disk is then not to be trusted. */
    public static boolean unfinished(Path target) {
        return Files.exists(target.resolve(PENDING));
    }

    private static Result installLocked(Function<String, InputStream> resources, Path target, String platform,
                                    String manifestText, Map<String, String> files) throws IOException {
        Path receipt = target.resolve(MANIFEST);
        Path pending = target.resolve(PENDING);
        if (Files.isRegularFile(receipt)) {
            // Up to date means the very same bundle, with every file it put here still here: a
            // bundle that only changes a library, or a library someone deleted, is unpacked again.
            if (manifestText.equals(Files.readString(receipt, StandardCharsets.UTF_8))
                    && allPresent(target, files, platform)) {
                return Result.UP_TO_DATE;
            }
        } else if (Files.exists(target.resolve(DecisionModelFiles.MODEL_FILE)) && !Files.exists(pending)) {
            return Result.LEFT_ALONE;
        }
        Files.createDirectories(target.resolve(DecisionModelFiles.NATIVE_DIRECTORY));
        // The receipt goes first and comes back last, so an install cut short never looks
        // finished; the pending mark says the pieces it left are ours to replace.
        Files.writeString(pending, "unpacking", StandardCharsets.UTF_8);
        Files.deleteIfExists(receipt);
        for (var file : files.entrySet()) {
            Path destination = destination(target, file.getKey(), platform);
            if (destination != null && !copyChecked(resources, file.getKey(), file.getValue(), destination)) {
                return Result.FAILED;
            }
        }
        Files.writeString(receipt, manifestText, StandardCharsets.UTF_8);
        Files.delete(pending);
        return Result.INSTALLED;
    }

    private static boolean allPresent(Path target, Map<String, String> files, String platform) {
        for (String name : files.keySet()) {
            Path destination = destination(target, name, platform);
            if (destination != null && !Files.isRegularFile(destination)) {
                return false;
            }
        }
        return true;
    }

    /** The platforms the bundle carries libraries for, named as its {@code native/} folders are. */
    static String platform(String osName, String arch) {
        String os = osName.toLowerCase(Locale.ROOT);
        boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
        if (!x64) {
            return null;
        }
        if (os.startsWith("windows")) {
            return "windows-x64";
        }
        return os.startsWith("linux") ? "linux-x64" : null;
    }

    /** name to SHA-256, or null if any name is one that could land outside the folder. */
    private static Map<String, String> files(Properties manifest) {
        Map<String, String> files = new TreeMap<>();
        for (String key : manifest.stringPropertyNames()) {
            if (!key.startsWith("file.")) {
                continue;
            }
            String name = key.substring("file.".length());
            if (!SAFE_NAME.matcher(name).matches()) {
                return null;
            }
            files.put(name, manifest.getProperty(key).trim().toLowerCase(Locale.ROOT));
        }
        return files;
    }

    /** Where a bundled file goes, or null if it is another platform's library. */
    private static Path destination(Path target, String name, String platform) {
        if (!name.startsWith(NATIVE_PREFIX)) {
            return target.resolve(name);
        }
        String rest = name.substring(NATIVE_PREFIX.length());
        String folder = rest.substring(0, rest.indexOf('/'));
        return folder.equals(platform)
                ? target.resolve(DecisionModelFiles.NATIVE_DIRECTORY).resolve(rest.substring(folder.length() + 1))
                : null;
    }

    /** Copies beside the destination, checks the digest, and only then moves it into place. */
    private static boolean copyChecked(Function<String, InputStream> resources, String name, String sha256,
                                       Path destination) throws IOException {
        // A name of its own beside the destination: the same directory, so the move is a rename.
        Path partial = Files.createTempFile(destination.getParent(), destination.getFileName() + ".", ".partial");
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
        try (InputStream source = resources.apply(name)) {
            if (source == null) {
                return false;
            }
            try (DigestInputStream checked = new DigestInputStream(source, digest);
                 OutputStream out = Files.newOutputStream(partial)) {
                checked.transferTo(out);
            }
        }
        if (!HexFormat.of().formatHex(digest.digest()).equals(sha256)) {
            Files.deleteIfExists(partial);
            return false;
        }
        // On Windows a library that a running game has loaded cannot be replaced: the move throws, the
        // install is left unfinished, and the loader falls back to the rules engine until next launch.
        try {
            Files.move(partial, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException failure) {
            Files.deleteIfExists(partial);
            throw failure;
        }
        return true;
    }

    private static Properties parse(String text) throws IOException {
        Properties properties = new Properties();
        properties.load(new StringReader(text));
        return properties;
    }
}
