package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import org.junit.jupiter.api.Test;

final class SkillResultMessagesTest {
    @Test
    void explainsFailuresInPlainWords() {
        assertEquals("[Plastic Memories] No chest where the NPC looked: her home's area, or near her without a home.",
                SkillResultMessages.message(SkillId.COOK, SkillResultCode.NO_CONTAINER));
        assertEquals("[Plastic Memories] The NPC has no home. Mark one with a Home Deed.",
                SkillResultMessages.message(SkillId.GIVE_FOOD, SkillResultCode.NO_HOME));
        assertEquals("[Plastic Memories] The NPC has no room to carry anything.",
                SkillResultMessages.message(SkillId.COOK, SkillResultCode.NPC_INVENTORY_FULL));
    }

    @Test
    void saysWhatStartedAndWhatFinished() {
        assertTrue(SkillResultMessages.message(SkillId.FOLLOW, SkillResultCode.STARTED).contains("following you"));
        assertTrue(SkillResultMessages.message(SkillId.WAIT, SkillResultCode.STARTED).contains("wait there"));
        assertTrue(SkillResultMessages.message(SkillId.COOK, SkillResultCode.SUCCESS).contains("Food delivered"));
        assertTrue(SkillResultMessages.message(SkillId.FOLLOW, SkillResultCode.INTERRUPTED).contains("lost you"));
    }

    @Test
    void failureMessagesReadAsEnglishForEverySkill() {
        assertEquals("[Plastic Memories] No food: neither the NPC nor where she looked has any.",
                SkillResultMessages.message(SkillId.COOK, SkillResultCode.NO_FOOD));
        for (SkillId skill : SkillId.values()) {
            for (SkillResultCode result : SkillResultCode.values()) {
                String message = SkillResultMessages.message(skill, result);

                // A raw constant in a sentence meant for a player is a bug; "wait" as a word is not.
                assertFalse(message.contains(skill.name()), message);
                assertFalse(message.contains(skill.name().toLowerCase(java.util.Locale.ROOT)
                        .replace('_', ' ')) && skill.name().contains("_"), message);
            }
        }
    }
}
