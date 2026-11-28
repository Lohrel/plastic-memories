package dev.lohrel.plasticmemories.client.voice;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** The speech program as a child process of the game, started with the game's own Java (ADR 030). */
public final class VoiceHelperProcess implements VoiceInput.Helper {
    static final String MAIN_CLASS = "dev.lohrel.plasticmemories.voicehelper.VoiceHelper";
    /** Where the mod jar carries the program. */
    public static final String RESOURCE = "/voice/voice-helper.jar";
    /** Events the game has not read yet; a game that stops ticking must not grow this without end. */
    private static final int MAX_QUEUED = 64;

    private final Process process;
    private final Writer commands;
    private final ConcurrentLinkedQueue<String> events = new ConcurrentLinkedQueue<>();
    /** Set when the program's output closed, which is after its last line was queued. */
    private volatile boolean outputClosed;

    private VoiceHelperProcess(Process process) {
        this.process = process;
        this.commands = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
        Thread reader = new Thread(this::readEvents, "Plastic Memories speech to text");
        reader.setDaemon(true);
        reader.start();
    }

    /** Checks the files, unpacks the program if it changed, and starts it. The model loads in there. */
    public static VoiceHelperProcess start(VoiceFiles files, Supplier<InputStream> program) throws VoiceInput.Unavailable {
        List<String> missing = files.missing();
        if (!missing.isEmpty()) {
            throw new VoiceInput.Unavailable("Speech to text needs these files in config/plastic_memories/voice/: "
                    + String.join(", ", missing));
        }
        try {
            Path jar = unpack(program, files.folder());
            ProcessBuilder builder = new ProcessBuilder(command(files, jar));
            builder.redirectError(files.log().toFile());
            return new VoiceHelperProcess(builder.start());
        } catch (IOException failure) {
            throw new VoiceInput.Unavailable("Speech to text could not start: " + failure.getClass().getSimpleName());
        }
    }

    static List<String> command(VoiceFiles files, Path jar) {
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
        // javaw on Windows, so no console window opens beside the game.
        Path java = Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java");
        List<String> command = new ArrayList<>();
        command.add(java.toString());
        // The models live outside the Java heap; the program itself needs very little.
        command.add("-Xmx64m");
        command.add("-XX:+UseSerialGC");
        command.add("-Djava.awt.headless=true");
        command.add("-Dsherpa_onnx.native.path=" + files.nativeDirectory().toAbsolutePath());
        command.add("-cp");
        command.add(jar.toAbsolutePath().toString());
        command.add(MAIN_CLASS);
        command.add(files.folder().toAbsolutePath().toString());
        return command;
    }

    /**
     * Writes the program as {@code voice-helper-<hash>.jar}, so a copy another game is running (and
     * Windows keeps locked) is never overwritten, and returns that file. Older versions are removed
     * when nothing holds them.
     */
    static Path unpack(Supplier<InputStream> program, Path folder) throws IOException {
        byte[] bytes;
        try (InputStream in = program.get()) {
            if (in == null) {
                throw new IOException("the mod jar has no speech program");
            }
            bytes = in.readAllBytes();
        }
        String hash = sha256(bytes);
        Path target = folder.resolve("voice-helper-" + hash.substring(0, 16) + ".jar");
        Files.createDirectories(folder);
        if (!Files.isRegularFile(target) || !sha256(Files.readAllBytes(target)).equals(hash)) {
            // A temporary file of its own, so two games unpacking at once never share half a jar.
            Path temporary = Files.createTempFile(folder, "voice-helper", ".tmp");
            try {
                Files.write(temporary, bytes);
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException failure) {
                // Another game unpacked the same version first and Windows holds it open: use theirs.
                if (!Files.isRegularFile(target) || !sha256(Files.readAllBytes(target)).equals(hash)) {
                    throw failure;
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        long aDayAgo = System.currentTimeMillis() - 86_400_000L;
        try (var old = Files.newDirectoryStream(folder, "voice-helper*.{jar,tmp}")) {
            for (Path file : old) {
                boolean staleTemporary = file.toString().endsWith(".tmp")
                        && Files.getLastModifiedTime(file).toMillis() < aDayAgo;
                if (staleTemporary || (!file.equals(target) && file.toString().endsWith(".jar"))) {
                    try {
                        Files.deleteIfExists(file);
                    } catch (IOException inUse) {
                        // Another game is still running that version; the next start clears it.
                    }
                }
            }
        }
        return target;
    }

    private static String sha256(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Override
    public synchronized void send(String command) {
        try {
            commands.write(command);
            commands.write('\n');
            commands.flush();
        } catch (IOException gone) {
            // The program has exited; alive() reports it on the next tick.
        }
    }

    @Override
    public List<String> drainEvents() {
        List<String> drained = new ArrayList<>();
        for (String event = events.poll(); event != null; event = events.poll()) {
            drained.add(event);
        }
        return drained;
    }

    @Override
    public boolean alive() {
        // Alive until its last words have been read too: an error printed just before exiting is not lost.
        return process.isAlive() || !outputClosed;
    }

    @Override
    public void stop() {
        send("QUIT");
        try {
            commands.close();
        } catch (IOException ignored) {
            // Already closed: the program is on its way out.
        }
        // Off the game thread: waiting for the program to exit could take a moment.
        Thread.ofVirtual().start(() -> {
            try {
                if (!process.waitFor(2, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                }
            } catch (InterruptedException interrupted) {
                process.destroyForcibly();
            }
        });
    }

    /** Reads lines by hand so one endless line can't eat memory; lines too long to be events are dropped. */
    private void readEvents() {
        try (Reader in = new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)) {
            StringBuilder line = new StringBuilder();
            boolean overlong = false;
            for (int c = in.read(); c != -1; c = in.read()) {
                if (c == '\n') {
                    if (!overlong) {
                        queue(line.toString());
                    }
                    line.setLength(0);
                    overlong = false;
                } else if (line.length() < HelperEvent.MAX_LINE) {
                    line.append((char) c);
                } else {
                    overlong = true;
                }
            }
        } catch (IOException closed) {
            // The program exited.
        } finally {
            outputClosed = true;
        }
    }

    private void queue(String line) {
        events.add(line);
        while (events.size() > MAX_QUEUED) {
            events.poll();
        }
    }
}
