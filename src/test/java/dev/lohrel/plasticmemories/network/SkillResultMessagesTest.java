package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import org.junit.jupiter.api.Test;

final class SkillResultMessagesTest {
    @Test
    void explainsFailuresInPlainWords() {
        assertEquals("[Plastic Memories] No reachable food container was found nearby.",
                SkillResultMessages.message(SkillId.COOK, SkillResultCode.NO_CONTAINER));
        assertEquals("[Plastic Memories] The NPC has no room to carry anything.",
                SkillResultMessages.message(SkillId.COOK, SkillResultCode.NPC_INVENTORY_FULL));
    }

    @Test
    void saysWhatStartedAndWhatFinished() {
        assertTrue(SkillResultMessages.message(SkillId.FOLLOW, SkillResultCode.STARTED).contains("following you"));
        assertTrue(SkillResultMessages.message(SkillId.WAIT, SkillResultCode.SUCCESS).contains("staying here"));
        assertTrue(SkillResultMessages.message(SkillId.COOK, SkillResultCode.SUCCESS).contains("Food delivered"));
        assertTrue(SkillResultMessages.message(SkillId.FOLLOW, SkillResultCode.INTERRUPTED).contains("lost you"));
    }

    @Test
    void failureMessagesReadAsEnglishForEverySkill() {
        assertEquals("[Plastic Memories] No food: neither the NPC nor any container nearby has any.",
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
