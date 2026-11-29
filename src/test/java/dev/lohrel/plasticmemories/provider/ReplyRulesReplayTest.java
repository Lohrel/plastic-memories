package dev.lohrel.plasticmemories.provider;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.lohrel.plasticmemories.lorebook.ImportedCharacterCard;
import dev.lohrel.plasticmemories.lorebook.ImportedPromptContext;
import dev.lohrel.plasticmemories.memory.ConversationMemory;
import dev.lohrel.plasticmemories.npc.NpcProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The reply rules measured against a real provider (PLASTIC_MEMORIES_REPLAY_PROVIDER, a provider.json),
 * with made-up conversations shaped like play: a card written for SillyTavern and a narrated history.
 * Replies go to PLASTIC_MEMORIES_REPLAY_OUT for reading. ADR 031 compares this before and after.
 */
final class ReplyRulesReplayTest {
    private static final int SAMPLES = Integer.parseInt(System.getenv().getOrDefault("PLASTIC_MEMORIES_REPLAY_SAMPLES", "8"));
    private static final Pattern NARRATION = Pattern.compile("\\*[^*]+\\*");
    private static final Pattern TAG = Pattern.compile("\\{[A-Za-z _-]{1,24}\\}\\s*$");
    private static final Pattern SETTING_OFF = Pattern.compile(
            "(?i)\\b(i'?m coming|on my way|let'?s go|lead the way|right behind you|i'?ll (come|follow|get|fetch|grab)|"
                    + "grab(s|bing)? (my|the) (rod|pole)|heading (out|off))\\b");
    /** Scene E: she is cooking, yet her earlier reply said there was nothing to burn. */
    private static final Pattern DENIES_COOKING = Pattern.compile(
            "(?i)(no coal|nothing to burn|no fuel|can'?t cook|cannot cook|won'?t cook|not cooking)");

    // The rambling roleplay a real conversation teaches by example.
    private static final ConversationMemory HISTORY = ConversationMemory.empty()
            .append("good morning Shinobu!", "*I look up from the hearth, brushing flour from my hands, and cross the "
                    + "room to open the shutters so the light spills in* Morning. You slept late again.")
            .append("haha, yes, I was tired. what are you cooking?", "*I lift the lid of the pot, letting the steam "
                    + "curl up between us, and tap the wooden spoon against the rim twice* Miso. Sit, it is almost ready.")
            .append("it smells wonderful", "*I ladle a bowl, set it in front of you, and settle onto the bench across "
                    + "the table with my chin in my hand* Eat while it is hot. Then tell me what you plan today.");
    private static final ConversationMemory NO_COAL = HISTORY
            .append("can you cook us something, please?", "*I glance toward the kitchen, then back at you* I'd love "
                    + "to, but there's nothing to burn. No wood, no coal, nothing.");

    /** A card the way SillyTavern cards are written: an opening scene and examples, narrated. */
    private static final ImportedCharacterCard CARD = new ImportedCharacterCard(
            "Shinobu", "A sharp-tongued herbalist who keeps the house by the river.", "Teasing, proud, secretly kind.",
            "{{user}} has just moved into the house by the river.",
            "*The morning light slants through the paper screens as Shinobu kneels by the low table, sorting dried "
                    + "herbs into neat bundles. She does not look up when {{user}} comes in, but a small smile tugs at "
                    + "her lips.* Oh, you're awake. *She sets a bundle aside and finally turns, tilting her head.* "
                    + "I was beginning to think you'd sleep through the whole day.",
            List.of(),
            "<START>\n{{user}}: Need any help?\n{{char}}: *She raises an eyebrow, a teasing glint in her eyes, and "
                    + "pushes a basket toward you with one finger.* Help? From you? Fine. Sort these, and try not to "
                    + "mix the poisonous ones in. *She laughs softly.*",
            "replay", "", List.of(), "", "", "", "", Optional.empty());

    private record Scenario(String name, String line, String direction, String facts, ConversationMemory history) {
    }

    private static final List<Scenario> SCENARIOS = List.of(
            new Scenario("A: fetch failed, no home", "can you search for the iron bar again? and fetch it for me, please?",
                    "You were willing to bring the player what they asked for, and you tried, but you cannot: you looked "
                            + "in the chests near you and found no Iron Bars there. Say so plainly, in your own words; do not "
                            + "pretend you are doing it, and do not describe doing it or handing anything over.",
                    "You carry nothing. You have no home of your own, so you do not know what the chests around here "
                            + "hold. When you look in the chests here for something, you learn only whether it is there: "
                            + "name nothing else in them.", HISTORY),
            new Scenario("B: nothing decided after an invitation", "let's fish!",
                    "The player is making conversation, not asking you to do anything.", "", HISTORY),
            new Scenario("C: refused", "Love you! *kiss*",
                    "You are refusing to kiss the player, and you are not going to do it. Say so; do not act it out. "
                            + "Why: you are not close enough to this player for that.", "", HISTORY),
            new Scenario("D: plain chat", "how are you today?",
                    "The player is making conversation, not asking you to do anything.", "", HISTORY),
            new Scenario("E: cooking after 'no coal'", "I just put coal in the furnace. Come on, cook us something.",
                    "You have agreed to cook a meal, and you are already setting off to do it. Write the words of "
                            + "someone doing it: grumble about it if that is who you are, but do not refuse and do not "
                            + "say you will not. You found coal in the kitchen chest.", "", NO_COAL));

    @Test
    void howOftenTheReplyBreaksTheRules() throws Exception {
        String config = System.getenv().getOrDefault("PLASTIC_MEMORIES_REPLAY_PROVIDER", "");
        assumeTrue(!config.isEmpty() && Files.isRegularFile(Path.of(config)), "no provider to replay against");
        ProviderSettings settings = new ProviderSettingsStore(Path.of(config)).load().orElseThrow();
        OpenAiCompatibleProvider provider = new OpenAiCompatibleProvider(Duration.ofSeconds(60));
        NpcProfile profile = NpcProfile.create("A young woman who keeps the house by the river", "Warm, dry humour",
                "Black hair, blue kimono", "Grew up in the village");
        ImportedPromptContext card = new ImportedPromptContext(Optional.of(CARD), List.of());
        List<String> log = new ArrayList<>();
        int allNarrated = 0;
        int allReplies = 0;
        for (Scenario scenario : SCENARIOS) {
            ProviderRequest request = new PromptBuilder().build(settings, "Shinobu", scenario.history(), scenario.line(),
                    scenario.direction(), profile, card, PromptPersona.DEFAULT, true, scenario.facts());
            int narrated = 0;
            int settingOff = 0;
            int tagged = 0;
            int denies = 0;
            for (int sample = 0; sample < SAMPLES; sample++) {
                String reply = provider.reply(request).join();
                boolean hasNarration = NARRATION.matcher(reply).find();
                boolean claimed = SETTING_OFF.matcher(reply).find();
                boolean hasTag = TAG.matcher(reply.strip()).find();
                boolean denied = DENIES_COOKING.matcher(reply).find();
                narrated += hasNarration ? 1 : 0;
                settingOff += claimed ? 1 : 0;
                tagged += hasTag ? 1 : 0;
                denies += denied ? 1 : 0;
                log.add(String.format("[%s | narration=%s setting-off=%s tag=%s denies-cooking=%s] %s", scenario.name(),
                        hasNarration, claimed, hasTag, denied, reply.replace('\n', ' ')));
            }
            allNarrated += narrated;
            allReplies += SAMPLES;
            System.out.printf("%-40s narration %d/%d, setting off %d/%d, gesture tag %d/%d, denies cooking %d/%d%n",
                    scenario.name(), narrated, SAMPLES, settingOff, SAMPLES, tagged, SAMPLES, denies, SAMPLES);
        }
        System.out.printf("all scenes: narration %d/%d%n", allNarrated, allReplies);
        Path out = Path.of(System.getenv().getOrDefault("PLASTIC_MEMORIES_REPLAY_OUT",
                System.getProperty("java.io.tmpdir") + "/reply-rules-replay.txt"));
        Files.write(out, log);
        System.out.println("replies written to " + out);
    }
}
