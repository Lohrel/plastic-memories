package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Since ADR 010 the model writes dialogue and nothing else, so this only has to tidy up what
 * models add out of habit.
 */
final class ModelReplyParserTest {
    /** ADR 029: the notes about the moment are for her to read, not to say; copied anyway, they go. */
    @Test
    void notesAboutTheMomentAreNotSaid() {
        assertEquals("*nods* Hello.", ModelReplyParser.dialogue("[Day 12, 08:15 morning · Rain] *nods* Hello."));
        assertEquals("*nods* Hello.", ModelReplyParser.dialogue("*nods* Hello.\n[Now reply as John: one short turn]"));
        assertEquals("[sighs] Fine.", ModelReplyParser.dialogue("[sighs] Fine."), "brackets of her own stay");
    }

    @Test
    void plainDialoguePassesThrough() {
        assertEquals("I'll bring you something to eat.",
                ModelReplyParser.dialogue("I'll bring you something to eat."));
    }

    @Test
    void stripsLabelsAndLeftoverProtocolLines() {
        assertEquals("Sure, I'll see to it.",
                ModelReplyParser.dialogue("REPLY: Sure, I'll see to it.\nSKILL: COOK"));
        assertEquals("Of course.", ModelReplyParser.dialogue("Dialogue: Of course."));
        assertEquals("Right away.", ModelReplyParser.dialogue("skill: NONE\nRight away."));
    }

    @Test
    void stripsQuotesAroundTheWholeLine() {
        assertEquals("Good morning to you.", ModelReplyParser.dialogue("\"Good morning to you.\""));
        assertEquals("She said \"hello\" to me.", ModelReplyParser.dialogue("She said \"hello\" to me."));
        assertEquals("\"Hello,\" she said, \"come in.\"",
                ModelReplyParser.dialogue("\"Hello,\" she said, \"come in.\""));
    }

    @Test
    void quotesAreStrippedLineByLine() {
        assertEquals("First thought.\nSecond thought.",
                ModelReplyParser.dialogue("\"First thought.\"\n\"Second thought.\""));
    }

    @Test
    void emptyOrBlankOutputBecomesAPause() {
        assertEquals("...", ModelReplyParser.dialogue(null));
        assertEquals("...", ModelReplyParser.dialogue("   "));
        assertEquals("...", ModelReplyParser.dialogue("SKILL: COOK"));
    }

    @Test
    void oversizedOutputIsCutToTheLimit() {
        String reply = ModelReplyParser.dialogue("x".repeat(ModelReplyParser.MAX_DIALOGUE_LENGTH * 2));

        assertEquals(ModelReplyParser.MAX_DIALOGUE_LENGTH, reply.length());
    }

    @Test
    void severalLinesAreKept() {
        String reply = ModelReplyParser.dialogue("Hello there.\nYou look tired.");

        assertTrue(reply.contains("Hello there."));
        assertTrue(reply.contains("You look tired."));
    }
}
