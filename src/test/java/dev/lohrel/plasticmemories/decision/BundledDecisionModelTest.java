package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.decision.BundledDecisionModel.Result;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class BundledDecisionModelTest {
    @TempDir
    Path target;

    @Test
    void unpacksTheModelAndOnlyThisPlatformsLibraries() throws Exception {
        Result result = BundledDecisionModel.install(jar("v9", files()), target, "linux-x64");

        assertEquals(Result.INSTALLED, result);
        assertEquals("skills", Files.readString(target.resolve("model.onnx")));
        assertEquals("linux", Files.readString(target.resolve("native/libtokenizers.so")));
        assertFalse(Files.exists(target.resolve("native/tokenizers.dll")), "another platform's library");
        assertTrue(Files.exists(target.resolve("bundle.properties")));
    }

    @Test
    void anUnchangedBundleIsLeftAsItIs() throws Exception {
        BundledDecisionModel.install(jar("v9", files()), target, "linux-x64");

        assertEquals(Result.UP_TO_DATE, BundledDecisionModel.install(jar("v9", files()), target, "linux-x64"));
    }

    @Test
    void aNewerBundleReplacesTheOneItUnpacked() throws Exception {
        BundledDecisionModel.install(jar("v9", files()), target, "linux-x64");
        Map<String, String> newer = files();
        newer.put("model.onnx", "better skills");

        assertEquals(Result.INSTALLED, BundledDecisionModel.install(jar("v10", newer), target, "linux-x64"));
        assertEquals("better skills", Files.readString(target.resolve("model.onnx")));
    }

    /** Someone who put a model there by hand is testing it; the jar does not get to overwrite it. */
    @Test
    void aModelInstalledByHandIsNeverOverwritten() throws Exception {
        Files.writeString(target.resolve("model.onnx"), "my own model");

        assertEquals(Result.LEFT_ALONE, BundledDecisionModel.install(jar("v9", files()), target, "linux-x64"));
        assertEquals("my own model", Files.readString(target.resolve("model.onnx")));
    }

    @Test
    void aFileThatDoesNotMatchItsChecksumIsNotInstalled() throws Exception {
        Map<String, String> contents = files();
        Function<String, InputStream> jar = jar("v9", contents);
        Function<String, InputStream> corrupt = name -> name.equals("model.onnx")
                ? stream("truncated") : jar.apply(name);

        assertEquals(Result.FAILED, BundledDecisionModel.install(corrupt, target, "linux-x64"));
        assertFalse(Files.exists(target.resolve("bundle.properties")), "a half install must not look finished");
    }

    /** A crash or a bad file half way leaves pieces behind; the next launch must finish the job. */
    @Test
    void anInstallCutShortIsFinishedNextTime() throws Exception {
        Function<String, InputStream> jar = jar("v9", files());
        Function<String, InputStream> failsLate = name -> name.startsWith("native/") ? null : jar.apply(name);
        assertEquals(Result.FAILED, BundledDecisionModel.install(failsLate, target, "linux-x64"));
        assertTrue(Files.exists(target.resolve("model.onnx")), "the model got unpacked before the failure");

        assertEquals(Result.INSTALLED, BundledDecisionModel.install(jar, target, "linux-x64"));
    }

    @Test
    void namesThatCouldEscapeTheFolderAreRefused() throws Exception {
        Map<String, String> contents = files();
        contents.put("../../mods/evil.jar", "x");

        assertEquals(Result.FAILED, BundledDecisionModel.install(jar("v9", contents), target, "linux-x64"));
        assertFalse(Files.exists(target.resolveSibling("mods")));
    }

    /** A bundle that only changes a library must still install; so must one whose files were deleted. */
    @Test
    void upToDateMeansTheSameFilesNotJustTheSameName() throws Exception {
        BundledDecisionModel.install(jar("v9", files()), target, "linux-x64");
        Map<String, String> newerLibrary = files();
        newerLibrary.put("native/linux-x64/libtokenizers.so", "linux, rebuilt");

        assertEquals(Result.INSTALLED, BundledDecisionModel.install(jar("v9", newerLibrary), target, "linux-x64"));
        assertEquals("linux, rebuilt", Files.readString(target.resolve("native/libtokenizers.so")));

        Files.delete(target.resolve("native/libtokenizers.so"));
        assertEquals(Result.INSTALLED, BundledDecisionModel.install(jar("v9", newerLibrary), target, "linux-x64"));
    }

    @Test
    void aPlatformWithoutLibrariesUnpacksNothing() throws Exception {
        assertEquals(Result.UNSUPPORTED_PLATFORM, BundledDecisionModel.install(jar("v9", files()), target, null));
        assertFalse(Files.exists(target.resolve("model.onnx")), "135 MB of models nobody can run");
    }

    @Test
    void dotSegmentsAreRefusedToo() throws Exception {
        Map<String, String> contents = files();
        contents.put("native/linux-x64/..", "x");

        assertEquals(Result.FAILED, BundledDecisionModel.install(jar("v9", contents), target, "linux-x64"));
    }

    /** What the loader asks before trusting the folder: an unfinished install is not a model. */
    @Test
    void anUnfinishedInstallIsReportedAsSuch() throws Exception {
        Function<String, InputStream> jar = jar("v9", files());
        BundledDecisionModel.install(name -> name.startsWith("native/") ? null : jar.apply(name), target, "linux-x64");

        assertTrue(BundledDecisionModel.unfinished(target));
        BundledDecisionModel.install(jar, target, "linux-x64");
        assertFalse(BundledDecisionModel.unfinished(target));
    }

    @Test
    void theNormalJarHasNothingToInstall() throws Exception {
        assertEquals(Result.NOT_BUNDLED, BundledDecisionModel.install(name -> null, target, "linux-x64"));
    }

    @Test
    void platformsTheBundleCarries() {
        assertEquals("linux-x64", BundledDecisionModel.platform("Linux", "amd64"));
        assertEquals("windows-x64", BundledDecisionModel.platform("Windows 11", "amd64"));
        assertEquals(null, BundledDecisionModel.platform("Mac OS X", "aarch64"));
        assertEquals(null, BundledDecisionModel.platform("Linux", "aarch64"));
    }

    private static Map<String, String> files() {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("model.onnx", "skills");
        files.put("coarse.onnx", "categories");
        files.put("tokenizer.json", "{}");
        files.put("native/linux-x64/libtokenizers.so", "linux");
        files.put("native/windows-x64/tokenizers.dll", "windows");
        return files;
    }

    /** A jar's bundled/decision-model/ folder, with its manifest, as the resource lookup sees it. */
    private static Function<String, InputStream> jar(String id, Map<String, String> files) throws Exception {
        StringBuilder manifest = new StringBuilder("id=" + id + "\n");
        for (var file : files.entrySet()) {
            manifest.append("file.").append(file.getKey()).append('=').append(sha256(file.getValue())).append('\n');
        }
        String text = manifest.toString();
        return name -> name.equals(BundledDecisionModel.MANIFEST) ? stream(text)
                : files.containsKey(name) ? stream(files.get(name)) : null;
    }

    private static InputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256(String text) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}
