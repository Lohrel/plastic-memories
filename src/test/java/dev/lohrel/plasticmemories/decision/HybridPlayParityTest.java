package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * The installed cascade, run by the mod itself on real play lines, must score what the training
 * project measured in Python (0.944 on 179 lines for the shipped gate v7, router v4 and skills v14;
 * the mod reads 0.950). Needs the model
 * ({@code -Dplasticmemories.decisionModel}) and the play set ({@code -Dplasticmemories.playSet}, the
 * training project's play-eval.jsonl, kept out of this repository: it is players' own chat).
 * Skipped otherwise.
 */
final class HybridPlayParityTest {
    /** A friend, so no skill is held back by the relationship: the Python measure offers them all. */
    private static final NpcState FRIEND = new NpcState("villager", 100, NpcMood.CONTENT, 100, Optional.empty(),
            NpcDisposition.NEUTRAL, false);

    @Test
    void theModScoresWhatPythonMeasured() throws Exception {
        String model = System.getProperty("plasticmemories.decisionModel", "");
        String set = System.getProperty("plasticmemories.playSet", "");
        assumeTrue(!model.isEmpty() && new DecisionModelFiles(Path.of(model)).hasRoute(), "no cascade model");
        assumeTrue(!set.isEmpty() && Files.isRegularFile(Path.of(set)), "no play set");

        Map<String, int[]> tally = new TreeMap<>();
        int disputed = 0;
        try (DecisionEngine engine = OnnxDecisionEngine.open(new DecisionModelFiles(Path.of(model)),
                new WeightedDecisionEngine())) {
            for (String line : Files.readAllLines(Path.of(set))) {
                if (line.isBlank()) {
                    continue;
                }
                JsonObject row = JsonParser.parseString(line).getAsJsonObject();
                if (row.get("arguable").getAsBoolean()) {
                    continue;
                }
                String expected = row.get("expected").getAsString();
                DecisionResult decided = engine.decide(new DecisionRequest(FRIEND, row.get("text").getAsString(),
                        SkillId.implemented())).join();
                SkillId read = decided.intent().choice();
                disputed += decided.disputed() ? 1 : 0;
                // Beyond her counts as right when she does nothing: she must not act on it.
                boolean right = read.name().equals(expected) || (expected.equals("BEYOND") && read == SkillId.NONE);
                String player = row.has("player") ? row.get("player").getAsString() : "lohrel";
                String kind = expected.equals("BEYOND") ? "beyond" : expected.equals("NONE") ? "talk" : "request";
                for (String bucket : List.of("all", "player " + player, kind)) {
                    int[] counts = tally.computeIfAbsent(bucket, key -> new int[2]);
                    counts[0] += right ? 1 : 0;
                    counts[1]++;
                }
                if (!right) {
                    System.out.println("  " + expected + " -> " + read + " | " + row.get("text").getAsString());
                }
            }
        }
        tally.forEach((bucket, counts) -> System.out.printf("%-14s %3d/%-3d = %.3f%n", bucket, counts[0], counts[1],
                (double) counts[0] / counts[1]));
        // The lines the reply LLM would be asked about (ADR 028); Python counted 26 of 179 on 2026-11-26.
        System.out.printf("disputed (ADR 028): %d%n", disputed);
        int[] all = tally.get("all");
        assertTrue((double) all[0] / all[1] >= 0.92, "the mod reads the play set worse than Python measured");
    }
}
