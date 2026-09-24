package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;

/**
 * The models read the mod's words as their options, so those words must be exactly the ones they were
 * trained on. The fixture is exported from the training project (taxonomy.py, catalogue.py) for the
 * models the mod ships; a change on either side breaks this test instead of the NPC's judgement.
 */
final class CatalogueContractTest {
    private static JsonObject catalogue() throws Exception {
        try (var reader = new InputStreamReader(
                CatalogueContractTest.class.getResourceAsStream("/decision/catalogue_v12.json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static Map<String, String> strings(JsonObject object) {
        Map<String, String> map = new LinkedHashMap<>();
        object.entrySet().forEach(entry -> map.put(entry.getKey(), entry.getValue().getAsString()));
        return map;
    }

    @Test
    void everySkillIsDescribedAsTrainedAndInItsGroup() throws Exception {
        JsonObject skills = catalogue().getAsJsonObject("skills");
        assertEquals(skills.size(), SkillId.values().length, "the mod and the catalogue know different skills");
        // Every difference at once: fixing them one run at a time is slow.
        StringBuilder differences = new StringBuilder();
        for (var entry : skills.entrySet()) {
            SkillId skill = SkillId.valueOf(entry.getKey());
            JsonObject trained = entry.getValue().getAsJsonObject();
            if (!trained.get("description").getAsString().equals(skill.description())) {
                differences.append("\n").append(skill).append(": trained \"")
                        .append(trained.get("description").getAsString()).append("\", mod \"")
                        .append(skill.description()).append('"');
            }
            String group = trained.get("group").isJsonNull() ? null : trained.get("group").getAsString();
            String modGroup = SkillGroup.of(skill) == null ? null : SkillGroup.of(skill).name();
            if (!Objects.equals(group, modGroup)) {
                differences.append("\n").append(skill).append(": trained in ").append(group).append(", mod in ")
                        .append(modGroup);
            }
        }
        assertEquals("", differences.toString());
    }

    @Test
    void theCategoriesAreDescribedAsTrained() throws Exception {
        // In order too: the models read the options in the order they were trained with.
        assertEquals(List.copyOf(strings(catalogue().getAsJsonObject("categories")).entrySet()),
                List.copyOf(SkillCategory.criteria().entrySet()));
    }

    @Test
    void theGroupsAreDescribedAsTrainedAndInTheirCategories() throws Exception {
        JsonObject groups = catalogue().getAsJsonObject("groups");
        assertEquals(groups.size(), SkillGroup.values().length);
        for (var entry : groups.entrySet()) {
            SkillGroup group = SkillGroup.valueOf(entry.getKey());
            JsonObject trained = entry.getValue().getAsJsonObject();
            assertEquals(trained.get("description").getAsString(), group.description(), group.name());
            assertEquals(trained.get("category").getAsString(), group.category().name(), group.name());
        }
    }

    @Test
    void theRoutesAreDescribedAsTrained() throws Exception {
        assertEquals(List.copyOf(strings(catalogue().getAsJsonObject("routes")).entrySet()),
                List.copyOf(HybridDecisionEngine.routes().entrySet()));
    }

    @Test
    void theQuestionIsTheOneTrainedWith() throws Exception {
        assertEquals(catalogue().get("instructions").getAsString(), HybridDecisionEngine.INSTRUCTIONS);
    }
}
