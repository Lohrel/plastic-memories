package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Runs the real model, so it only runs where the model is installed: point
 * {@code -Dplasticmemories.decisionModel=/path/to/dir} (or the environment variable
 * {@code PLASTIC_MEMORIES_DECISION_MODEL}) at a folder holding model.onnx and tokenizer.json.
 * Everywhere else, including CI, it is skipped.
 */
final class OnnxDecisionEngineTest {
    private static final double TOLERANCE = 0.02;

    private static Optional<Path> modelDirectory() {
        String configured = System.getProperty("plasticmemories.decisionModel",
                System.getenv("PLASTIC_MEMORIES_DECISION_MODEL"));
        return Optional.ofNullable(configured).map(Path::of).filter(path -> new DecisionModelFiles(path).installed());
    }

    @Test
    void answersMatchTheModelAsItWasMeasuredInPython() throws Exception {
        Optional<Path> directory = modelDirectory();
        assumeTrue(directory.isPresent(), "decision model not installed; set -Dplasticmemories.decisionModel");
        JsonObject golden = golden();

        try (DecisionEngine engine = OnnxDecisionEngine.open(
                new DecisionModelFiles(directory.orElseThrow()), rules())) {
            for (var element : golden.getAsJsonArray("cases")) {
                JsonObject expected = element.getAsJsonObject();
                List<SkillId> options = expected.getAsJsonObject("options").keySet().stream()
                        .map(SkillId::valueOf)
                        .filter(skill -> skill != SkillId.NONE)
                        .toList();

                DecisionResult result = engine.decide(new DecisionRequest(
                        state(), expected.get("text").getAsString(), options)).join();

                String message = expected.get("text").getAsString();
                assertEquals(SkillId.valueOf(expected.get("best").getAsString()), result.intent().choice(),
                        "different choice for: " + message);
                expected.getAsJsonObject("probabilities").entrySet().forEach(entry -> assertEquals(
                        entry.getValue().getAsDouble(),
                        result.intent().probabilityOf(SkillId.valueOf(entry.getKey())),
                        TOLERANCE,
                        "probability for " + entry.getKey() + " on: " + message));
            }
        }
    }

    @Test
    void understandsAskingForFoodInSeveralLanguages() throws Exception {
        Optional<Path> directory = modelDirectory();
        assumeTrue(directory.isPresent(), "decision model not installed");

        try (DecisionEngine engine = OnnxDecisionEngine.open(
                new DecisionModelFiles(directory.orElseThrow()), rules())) {
            for (String message : List.of(
                    "Could you cook something for me?",
                    "Pode cozinhar algo para mim?",
                    "Kannst du mir etwas kochen?",
                    "何か料理してくれる？")) {
                DecisionResult result = engine.decide(new DecisionRequest(
                        state(), message, SkillId.implemented())).join();

                assertEquals(SkillId.COOK, result.intent().choice(), "misread: " + message);
            }
            // Not pinned here: 何か作ってくれる ("make me something") sits between cooking and
            // fetching, and which one wins moves with the option list. Asking for nothing is the
            // right answer when neither leads clearly.
        }
    }

    /**
     * Which options are offered changes the question, and a request has to survive that: the same
     * message reads the same way whether or not skills the mod cannot run yet are on the list.
     */
    @Test
    void theSameRequestReadsTheSameWhicheverSkillsAreOffered() throws Exception {
        Optional<Path> directory = modelDirectory();
        assumeTrue(directory.isPresent(), "decision model not installed");

        try (DecisionEngine engine = OnnxDecisionEngine.open(
                new DecisionModelFiles(directory.orElseThrow()), rules())) {
            for (List<SkillId> options : List.of(
                    SkillId.implemented(),
                    List.of(SkillId.COOK, SkillId.CHOP, SkillId.GUARD),
                    List.of(SkillId.COOK, SkillId.HARVEST, SkillId.FISH, SkillId.HUNT, SkillId.GIVE_ITEM))) {
                DecisionResult result = engine.decide(new DecisionRequest(
                        state(), "何か料理してくれる？", options)).join();

                assertEquals(SkillId.COOK, result.intent().choice(), "misread among " + options);
            }
        }
    }

    /**
     * Asking for food is fetching, not cooking, but only when fetching is on offer: with no way to
     * hand food over, the nearest thing an NPC can do about hunger is cook. Both readings are
     * reasonable, and which one comes back depends on what the NPC can actually do.
     */
    @Test
    void askingForFoodFallsBackToCookingWhenNothingCanBeFetched() throws Exception {
        Optional<Path> directory = modelDirectory();
        assumeTrue(directory.isPresent(), "decision model not installed");

        try (DecisionEngine engine = OnnxDecisionEngine.open(
                new DecisionModelFiles(directory.orElseThrow()), rules())) {
            assertEquals(SkillId.GIVE_FOOD, engine.decide(new DecisionRequest(
                    state(), "bring me something to eat", SkillId.implemented())).join().intent().choice());
            assertEquals(SkillId.COOK, engine.decide(new DecisionRequest(
                    state(), "bring me something to eat",
                    List.of(SkillId.COOK, SkillId.CHOP, SkillId.GUARD))).join().intent().choice());
        }
    }

    /** What the player typed in game when an NPC followed them out of nowhere. */
    @Test
    void roleplayNarrationIsNotARequest() throws Exception {
        Optional<Path> directory = modelDirectory();
        assumeTrue(directory.isPresent(), "decision model not installed");

        try (DecisionEngine engine = OnnxDecisionEngine.open(
                new DecisionModelFiles(directory.orElseThrow()), rules())) {
            DecisionResult result = engine.decide(new DecisionRequest(state(),
                    "*Next day arrives, I'm giving food for the orphans that live nearby.\"",
                    SkillId.implemented())).join();

            assertEquals(SkillId.NONE, result.intent().choice(),
                    "narration must not start a task: " + result.intent().probabilities());
        }
    }

    /**
     * In game the model is opened on a background thread, whose context classloader is not the one
     * holding the mod's libraries. The tokenizer looks its own version up through that loader.
     */
    @Test
    void loadsFromAThreadThatKnowsNothingAboutTheMod() throws Exception {
        Optional<Path> directory = modelDirectory();
        assumeTrue(directory.isPresent(), "decision model not installed");

        DecisionResult result = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            Thread thread = Thread.currentThread();
            ClassLoader previous = thread.getContextClassLoader();
            // Restored: this is a shared pool thread, and the next test to land on it would
            // otherwise run with a classloader that knows nothing about anything.
            thread.setContextClassLoader(ClassLoader.getPlatformClassLoader());
            try (DecisionEngine engine = OnnxDecisionEngine.open(
                    new DecisionModelFiles(directory.orElseThrow()), rules())) {
                return engine.decide(new DecisionRequest(
                        state(), "could you cook something?", List.of(SkillId.COOK, SkillId.FOLLOW))).join();
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            } finally {
                thread.setContextClassLoader(previous);
            }
        }).join();

        assertEquals(SkillId.COOK, result.intent().choice());
    }

    @Test
    void aMissingFolderNeverLooksInstalled() {
        assertFalse(new DecisionModelFiles(Path.of("does", "not", "exist")).installed());
    }

    /** A model that breaks mid-sentence must cost the player nothing: the rules engine answers. */
    @Test
    void aBrokenModelStillGetsTheNpcToAnswer() throws Exception {
        Optional<Path> directory = modelDirectory();
        assumeTrue(directory.isPresent(), "decision model not installed");
        DecisionTokenizer broken = new DecisionTokenizer() {
            @Override
            public int[] encode(String text) {
                throw new IllegalStateException("the tokenizer is broken");
            }

            @Override
            public int clsToken() {
                return 1;
            }

            @Override
            public int sepToken() {
                return 2;
            }

            @Override
            public int maskToken() {
                return 3;
            }

            @Override
            public int padToken() {
                return 0;
            }
        };

        try (DecisionEngine engine = OnnxDecisionEngine.open(
                new DecisionModelFiles(directory.orElseThrow()).model(), broken, rules())) {
            DecisionResult result = engine.decide(new DecisionRequest(
                    state(), "could you cook something?", SkillId.implemented())).join();

            assertEquals(SkillId.COOK, result.intent().choice(), "the rules engine must still answer");
        }
    }

    private static DecisionEngine rules() {
        return new WeightedDecisionEngine(new Random(1));
    }

    private static NpcState state() {
        return new NpcState("farmer", 40, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.NEUTRAL, false);
    }

    private static JsonObject golden() throws Exception {
        try (var stream = OnnxDecisionEngineTest.class.getResourceAsStream("/decision/golden.json")) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
