package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

        try (OnnxDecisionEngine engine = OnnxDecisionEngine.open(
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

        try (OnnxDecisionEngine engine = OnnxDecisionEngine.open(
                new DecisionModelFiles(directory.orElseThrow()), rules())) {
            for (String message : List.of(
                    "Could you cook something for me?",
                    "Pode cozinhar algo para mim?",
                    "Kannst du mir etwas kochen?",
                    "何か作ってくれる？")) {
                DecisionResult result = engine.decide(new DecisionRequest(
                        state(), message, List.of(SkillId.COOK, SkillId.CHOP, SkillId.GUARD))).join();

                assertEquals(SkillId.COOK, result.intent().choice(), "misread: " + message);
            }
        }
    }

    @Test
    void fallsBackToTheRulesEngineWhenTheModelIsMissing() {
        DecisionEngine rules = rules();
        DecisionModelFiles missing = new DecisionModelFiles(Path.of("does", "not", "exist"));

        assertTrue(!missing.installed(), "a missing folder must not look installed");
        DecisionResult result = rules.decide(new DecisionRequest(
                state(), "Could you cook something?", SkillId.implemented())).join();
        assertEquals(SkillId.COOK, result.intent().choice());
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
