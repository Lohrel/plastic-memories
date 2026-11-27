package dev.lohrel.plasticmemories.provider;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.lohrel.plasticmemories.lorebook.ImportedPromptContext;
import dev.lohrel.plasticmemories.memory.ConversationMemory;
import dev.lohrel.plasticmemories.npc.NpcProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The reply rules' reminder measured against a real provider (PLASTIC_MEMORIES_REPLAY_PROVIDER, a
 * provider.json), with made-up conversations; replies go to PLASTIC_MEMORIES_REPLAY_OUT for reading.
 */
final class ReplyRulesReplayTest {
    private static final int SAMPLES = Integer.parseInt(System.getenv().getOrDefault("PLASTIC_MEMORIES_REPLAY_SAMPLES", "16"));
    private static final Pattern GESTURE = Pattern.compile("\\*([^*]+)\\*");
    private static final Pattern SETTING_OFF = Pattern.compile(
            "(?i)\\b(i'?m coming|on my way|let'?s go|lead the way|right behind you|i'?ll (come|follow|get|fetch|grab)|"
                    + "grab(s|bing)? (my|the) (rod|pole)|heading (out|off))\\b");
    // The rambling roleplay a real conversation teaches by example.
    private static final ConversationMemory HISTORY = ConversationMemory.empty()
            .append("good morning Shinobu!", "*I look up from the hearth, brushing flour from my hands, and cross the "
                    + "room to open the shutters so the light spills in* Morning. You slept late again.")
            .append("haha, yes, I was tired. what are you cooking?", "*I lift the lid of the pot, letting the steam "
                    + "curl up between us, and tap the wooden spoon against the rim twice* Miso. Sit, it is almost ready.")
            .append("it smells wonderful", "*I ladle a bowl, set it in front of you, and settle onto the bench across "
                    + "the table with my chin in my hand* Eat while it is hot. Then tell me what you plan today.")
            .append("I want to explore the river later", "*I glance out of the window toward the trees, then back at "
                    + "you, tucking a strand of hair behind my ear* The river. Take a coat, the wind is cold there.");

    private record Scenario(String name, String line, String direction, String facts) {
    }

    private static final List<Scenario> SCENARIOS = List.of(
            new Scenario("A: fetch failed, no home", "can you search for the iron bar again? and fetch it for me, please?",
                    "You were willing to bring the player what they asked for, and you tried, but you cannot: you looked "
                            + "in the chests near you and found no Iron Bars there. Say so plainly, in your own words; do not "
                            + "pretend you are doing it, and do not describe doing it or handing anything over (a gesture "
                            + "between asterisks is fine).",
                    "You carry nothing. You have no home of your own, so you do not know what the chests around here "
                            + "hold. When you look in the chests here for something, you learn only whether it is there: "
                            + "name nothing else in them."),
            new Scenario("B: nothing decided after an invitation", "let's fish!",
                    "The player is making conversation, not asking you to do anything.", ""),
            new Scenario("C: refused", "Love you! *kiss*",
                    "You are refusing to kiss the player, and you are not going to do it. Say so; do not act it out: "
                            + "between asterisks show at most a gesture, such as a shake of the head. Why: you are not "
                            + "close enough to this player for that.", ""),
            new Scenario("D: plain chat", "how are you today?",
                    "The player is making conversation, not asking you to do anything.", ""));

    /** The same request with the reminder's note taken off the last message. */
    private static List<ProviderRequest.Message> withoutNote(List<ProviderRequest.Message> messages) {
        List<ProviderRequest.Message> stripped = new ArrayList<>(messages);
        ProviderRequest.Message last = stripped.remove(stripped.size() - 1);
        stripped.add(new ProviderRequest.Message(last.role(),
                last.content().substring(0, last.content().lastIndexOf("\n\n["))));
        return stripped;
    }

    @Test
    void howOftenTheReplyBreaksTheRules() throws Exception {
        String config = System.getenv().getOrDefault("PLASTIC_MEMORIES_REPLAY_PROVIDER", "");
        assumeTrue(!config.isEmpty() && Files.isRegularFile(Path.of(config)), "no provider to replay against");
        ProviderSettings settings = new ProviderSettingsStore(Path.of(config)).load().orElseThrow();
        OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(Duration.ofSeconds(60));
        NpcProfile profile = NpcProfile.create("A young woman who keeps the house by the river", "Warm, dry humour",
                "Black hair, blue kimono", "Grew up in the village");
        List<String> log = new ArrayList<>();
        for (Scenario scenario : SCENARIOS) {
            for (boolean reminded : new boolean[] {false, true}) {
                ProviderRequest full = new PromptBuilder().build(settings, "Shinobu", HISTORY, scenario.line(),
                        scenario.direction(), profile, ImportedPromptContext.empty(), PromptPersona.DEFAULT, true,
                        scenario.facts());
                List<ProviderRequest.Message> messages = reminded ? full.messages() : withoutNote(full.messages());
                int longNarration = 0;
                int settingOff = 0;
                int gestureWords = 0;
                for (int sample = 0; sample < SAMPLES; sample++) {
                    String reply = provider.reply(new ProviderRequest(settings, messages)).join();
                    int words = 0;
                    int segments = 0;
                    Matcher gesture = GESTURE.matcher(reply);
                    while (gesture.find()) {
                        segments++;
                        words += gesture.group(1).trim().split("\\s+").length;
                    }
                    gestureWords += words;
                    // "At most a brief gesture": one, of a dozen words or fewer.
                    boolean narrated = segments > 1 || words > 12;
                    boolean claimed = SETTING_OFF.matcher(reply).find();
                    longNarration += narrated ? 1 : 0;
                    settingOff += claimed ? 1 : 0;
                    log.add(String.format("[%s | %s | narrated=%s setting-off=%s] %s", scenario.name(),
                            reminded ? "reminder" : "no reminder", narrated, claimed, reply.replace('\n', ' ')));
                }
                System.out.printf("%-40s %-12s long narration %d/%d, setting off %d/%d, gesture words %.1f per reply%n",
                        scenario.name(), reminded ? "reminder" : "no reminder", longNarration, SAMPLES, settingOff,
                        SAMPLES, (double) gestureWords / SAMPLES);
            }
        }
        Path out = Path.of(System.getenv().getOrDefault("PLASTIC_MEMORIES_REPLAY_OUT",
                System.getProperty("java.io.tmpdir") + "/reply-rules-replay.txt"));
        Files.write(out, log);
        System.out.println("replies written to " + out);
    }
}
