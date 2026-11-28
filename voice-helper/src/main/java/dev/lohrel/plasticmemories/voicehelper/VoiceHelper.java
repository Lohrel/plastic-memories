package dev.lohrel.plasticmemories.voicehelper;

import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

/**
 * The speech-to-text program the mod starts while speech to text is on (ADR 030). Commands arrive on
 * standard input and events leave on standard output, one line each (see {@link Protocol}); it exits
 * when its input closes, which happens when the game does.
 */
public final class VoiceHelper {
    private final PrintStream events;
    private final OfflineRecognizer recognizer;
    private final Listener listener;
    // One phrase at a time, in the order they were said.
    private final ExecutorService transcriber = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "transcriber");
        thread.setDaemon(true);
        return thread;
    });
    private volatile boolean running = true;
    /** Raised by each FLUSH; a phrase heard before it is no longer wanted when its text is ready. */
    private final java.util.concurrent.atomic.AtomicInteger generation = new java.util.concurrent.atomic.AtomicInteger();

    private VoiceHelper(PrintStream events, OfflineRecognizer recognizer, Listener listener) {
        this.events = events;
        this.recognizer = recognizer;
        this.listener = listener;
    }

    public static void main(String[] args) throws IOException {
        // The protocol owns standard output; anything a library prints goes to the log instead.
        PrintStream events = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        System.setOut(System.err);
        if (args.length >= 3 && args[0].equals("--transcribe")) {
            transcribeFiles(Path.of(args[1]), List.of(args).subList(2, args.length), events);
            return;
        }
        if (args.length != 1) {
            System.err.println("usage: VoiceHelper <voice folder> | --transcribe <voice folder> <wav>...");
            System.exit(2);
        }
        Path folder = Path.of(args[0]);
        VoiceHelper helper;
        try {
            helper = new VoiceHelper(events, Models.recognizer(folder), new Listener(Models.detector(folder)));
        } catch (RuntimeException | UnsatisfiedLinkError failure) {
            System.err.println("could not load the models: " + failure);
            events.println(Protocol.ERROR_MODEL);
            System.exit(1);
            return;
        }
        helper.run();
    }

    private void run() throws IOException {
        Thread microphone = new Thread(this::listen, "microphone");
        microphone.setDaemon(true);
        microphone.start();
        emit(Protocol.READY);
        BufferedReader commands = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for (String line = commands.readLine(); line != null; line = commands.readLine()) {
            // Commands are single words; anything long is not from the mod.
            if (line.length() > 32) {
                continue;
            }
            Protocol.Command command = Protocol.command(line).orElse(null);
            if (command == Protocol.Command.QUIT) {
                break;
            }
            if (command != null) {
                handle(command);
            }
        }
        running = false;
        System.exit(0);
    }

    private void handle(Protocol.Command command) {
        switch (command) {
            case PUSH_START -> listener.pushStart();
            case PUSH_END -> {
                List<float[]> phrases = listener.pushEnd();
                if (phrases.isEmpty()) {
                    emit(Protocol.NOTHING);
                }
                phrases.forEach(this::transcribe);
            }
            case DETECT_ON -> listener.detectOn();
            case DETECT_OFF -> listener.detectOff();
            case FLUSH -> {
                generation.incrementAndGet();
                listener.flush();
                emit(Protocol.FLUSHED);
            }
            case QUIT -> {
                // Handled by the command loop, which stops reading.
            }
        }
    }

    /** Opens the microphone only while something is listening, and feeds it to the listener. */
    private void listen() {
        Microphone microphone = null;
        boolean wasHearing = false;
        while (running) {
            try {
                if (!listener.listening()) {
                    if (microphone != null) {
                        microphone.close();
                        microphone = null;
                        emit(Protocol.IDLE);
                    }
                    Thread.sleep(20);
                    continue;
                }
                if (microphone == null) {
                    try {
                        microphone = Microphone.open();
                    } catch (Exception unavailable) {
                        System.err.println("no microphone: " + unavailable);
                        emit(Protocol.ERROR_MICROPHONE);
                        listener.pushEnd();
                        listener.detectOff();
                        continue;
                    }
                    emit(Protocol.LISTENING);
                }
                float[] sound = microphone.read();
                if (sound.length == 0) {
                    // An unplugged device reads nothing at once; treat it as gone rather than spin.
                    throw new IllegalStateException("the microphone stopped giving sound");
                }
                listener.accept(sound).forEach(this::transcribe);
                boolean hearing = listener.hearing();
                if (hearing && !wasHearing) {
                    emit(Protocol.HEARING);
                }
                wasHearing = hearing;
            } catch (InterruptedException interrupted) {
                return;
            } catch (Throwable failure) {
                // Stop listening and say so once, instead of failing again thirty times a second.
                System.err.println("listening failed: " + failure);
                if (microphone != null) {
                    microphone.close();
                    microphone = null;
                    emit(Protocol.IDLE);
                }
                listener.pushEnd();
                listener.detectOff();
                emit(Protocol.ERROR_MICROPHONE);
                try {
                    Thread.sleep(500);
                } catch (InterruptedException interrupted) {
                    return;
                }
            }
        }
    }

    private void transcribe(float[] phrase) {
        int heardIn = generation.get();
        transcriber.execute(() -> {
            if (heardIn != generation.get()) {
                return;
            }
            emit(Protocol.WORKING);
            try {
                String text = Models.transcribe(recognizer, phrase);
                emit(heardIn == generation.get() ? Protocol.text(text) : Protocol.NOTHING);
            } catch (RuntimeException failure) {
                System.err.println("transcription failed: " + failure.getClass().getName());
                emit(Protocol.ERROR_FAILED);
            }
        });
    }

    private synchronized void emit(String event) {
        events.println(event);
    }

    /** For checking an install by hand: prints what each 16-bit PCM wav file says, and how long it took. */
    private static void transcribeFiles(Path folder, List<String> files, PrintStream out) {
        OfflineRecognizer recognizer = Models.recognizer(folder);
        for (String file : files) {
            try (AudioInputStream audio = AudioSystem.getAudioInputStream(new java.io.File(file))) {
                AudioFormat format = audio.getFormat();
                byte[] bytes = audio.readAllBytes();
                int channels = format.getChannels();
                float[] samples = new float[bytes.length / 2 / channels];
                for (int i = 0; i < samples.length; i++) {
                    int at = i * 2 * channels;
                    samples[i] = format.isBigEndian()
                            ? (short) ((bytes[at] << 8) | (bytes[at + 1] & 0xff)) / 32768f
                            : (short) ((bytes[at] & 0xff) | (bytes[at + 1] << 8)) / 32768f;
                }
                float rate = format.getSampleRate();
                float[] input = rate == Listener.SAMPLE_RATE ? samples : Microphone.resample(samples, rate);
                long start = System.nanoTime();
                String text = Models.transcribe(recognizer, input);
                out.printf("%s (%.1f s): %d ms -> %s%n", Path.of(file).getFileName(),
                        input.length / (float) Listener.SAMPLE_RATE, (System.nanoTime() - start) / 1_000_000,
                        Protocol.text(text));
            } catch (Exception failure) {
                out.println(file + ": " + failure);
            }
        }
    }
}
