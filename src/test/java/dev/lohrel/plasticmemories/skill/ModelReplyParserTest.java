package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.MomentGesture;
import java.util.Optional;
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
        // ADR 031: the note now ends with what she decided, which may hold brackets of its own.
        assertEquals("Fine.", ModelReplyParser.dialogue(
                "[Now reply as John: one short turn. What you have decided: you found no [Iron Bars].]\nFine."));
    }

    /** ADR 031: one gesture tag, at the end or the start, is taken out of her words and kept as her gesture. */
    @Test
    void aGestureTagIsTakenOutOfHerWords() {
        ModelReplyParser.Reply end = ModelReplyParser.parse("Fine. Just one. {nod}");
        assertEquals("Fine. Just one.", end.dialogue());
        assertEquals(Optional.of(MomentGesture.NOD), end.gesture());

        ModelReplyParser.Reply start = ModelReplyParser.parse("{sigh} Fine, fine.");
        assertEquals("Fine, fine.", start.dialogue());
        assertEquals(Optional.of(MomentGesture.SIGH), start.gesture());

        assertEquals(Optional.of(MomentGesture.SHAKE_HEAD), ModelReplyParser.parse("No. {Shake Head}").gesture());
        assertEquals("No.", ModelReplyParser.dialogue("No. {shake-head}"));
        assertEquals("Fine.", ModelReplyParser.dialogue("\"Fine.\" {nod}"), "quotes hidden by the tag still go");
        assertEquals("Fine.", ModelReplyParser.dialogue("Fine.\n{nod}"), "a tag on a line of its own");
        assertEquals("Sure.", ModelReplyParser.dialogue("Sure. {nod}."), "stray punctuation after the tag");
    }

    /** Review, 2026-11-29: tags at both ends, or several, all come off; her gesture is the first on the list. */
    @Test
    void severalTagsAllComeOffAndTheFirstOnTheListIsHerGesture() {
        ModelReplyParser.Reply both = ModelReplyParser.parse("{nod} Okay, I'll come. {wave}");
        assertEquals("Okay, I'll come.", both.dialogue());
        assertEquals(Optional.of(MomentGesture.NOD), both.gesture());
        assertEquals(java.util.List.of("nod", "wave"), both.tags());

        ModelReplyParser.Reply offList = ModelReplyParser.parse("{grin} Okay. {smile} {shrug}");
        assertEquals("Okay.", offList.dialogue());
        assertEquals(Optional.of(MomentGesture.SHRUG), offList.gesture());
    }

    /** A tag off the list, or one that would start a task, is not said and is no gesture. */
    @Test
    void aTagOffTheListIsDroppedWithoutAGesture() {
        ModelReplyParser.Reply hug = ModelReplyParser.parse("Come here, then. {hug}");
        assertEquals("Come here, then.", hug.dialogue());
        assertEquals(Optional.empty(), hug.gesture());
        assertEquals(java.util.List.of("hug"), hug.tags(), "what she wrote is kept for the recording");
        assertEquals(Optional.empty(), ModelReplyParser.parse("Sure.").gesture());
        assertEquals("I said {nod} once.", ModelReplyParser.dialogue("I said {nod} once."), "only at an end");
    }

    @Test
    void aGestureAloneIsAWordlessReply() {
        ModelReplyParser.Reply reply = ModelReplyParser.parse("{shrug}");
        assertEquals("...", reply.dialogue());
        assertEquals(Optional.of(MomentGesture.SHRUG), reply.gesture());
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
