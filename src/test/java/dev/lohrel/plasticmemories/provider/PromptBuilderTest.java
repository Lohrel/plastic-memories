package dev.lohrel.plasticmemories.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.lorebook.ImportedPromptContext;
import dev.lohrel.plasticmemories.memory.ConversationMemory;
import dev.lohrel.plasticmemories.npc.NpcProfile;
import org.junit.jupiter.api.Test;

final class PromptBuilderTest {
    private final ProviderSettings settings = ProviderSettings.create(
            "https://example.com/v1", "test-model", "test-key");
    private final PromptBuilder builder = new PromptBuilder();

    @Test
    void exposesOnlyTheBuildPathWithExplicitImportedContext() {
        assertThrows(NoSuchMethodException.class, () -> PromptBuilder.class.getMethod(
                "build",
                ProviderSettings.class,
                String.class,
                ConversationMemory.class,
                String.class,
                String.class,
                NpcProfile.class));
    }

    @Test
    void buildsASystemMessageWithTheCharacterProfileAndSkillRules() {
        ProviderRequest request = builder.build(
                settings,
                "John",
                ConversationMemory.empty(),
                "Hello",
                "You have agreed to cook a meal, and you are setting off to do it now.",
                NpcProfile.create("Village healer", "Warm", "Red coat", "From the old mine"),
                ImportedPromptContext.empty());

        String system = request.messages().get(0).content();
        assertTrue(system.startsWith("You are John."));
        assertTrue(system.contains("Description: Village healer"));
        assertTrue(system.contains("Personality: Warm"));
        assertTrue(system.contains("Appearance: Red coat"));
        assertTrue(system.contains("Backstory: From the old mine"));
        assertTrue(system.contains("What you have decided"), system);
        assertTrue(system.contains("You have agreed to cook a meal"), system);
        assertTrue(system.contains("Write only the words John says out loud"));
        assertFalse(system.contains("SKILL:"), "the model must not be taught a protocol it could copy");
        assertEquals("system", request.messages().get(0).role());
    }

    /** ADR 036 §2: what she spoke up about is told as the world, never quoted as the player. */
    @Test
    void whatSheSpokeUpAboutIsNotThePlayersLine() {
        ConversationMemory memory = ConversationMemory.empty()
                .appendWorld("You were starving and ate raw beef.", "Ugh. Never again.", java.util.Optional.empty());
        ProviderRequest request = builder.build(settings, "John", memory, "Are you all right?", "",
                NpcProfile.empty(), ImportedPromptContext.empty());

        ProviderRequest.Message happened = request.messages().get(1);
        assertEquals("system", happened.role());
        assertTrue(happened.content().contains("Nobody spoke. You were starving and ate raw beef."), happened.content());
        assertEquals("assistant", request.messages().get(2).role());
    }

    /** ADR 031: she writes only what she says; the game shows what she does. A gesture is one tag from a list. */
    @Test
    void asksOnlyForHerSpokenWordsAndAGestureTag() {
        ProviderRequest request = builder.build(
                settings,
                "John",
                ConversationMemory.empty(),
                "Hello",
                "The player is making conversation, not asking you to do anything.",
                NpcProfile.create("Village healer", "Warm", "Red coat", "From the old mine"),
                ImportedPromptContext.empty());

        String system = request.messages().get(0).content();
        assertTrue(system.contains("Write only the words John says out loud"), system);
        assertTrue(system.contains("The game shows what you do"), system);
        assertFalse(system.contains("between asterisks"), "narration is no longer invited: " + system);
        assertTrue(system.contains("{nod}") && system.contains("{shake-head}"), system);
        assertTrue(system.contains("you really do it"), system);
        // Without a list of what she can start now, no action is offered at all.
        assertFalse(system.contains("{hug}") || system.contains("{dance}"), system);
        assertTrue(system.contains("Never describe handing something over, or a task already done"), system);
        // Play, 2026-11-26: after a search for iron came up empty she invented what the chests held.
        assertTrue(system.contains("Never say what a chest, a room or your pack holds beyond what you know as fact"),
                system);
        assertFalse(system.contains("no stage directions"), system);
        assertTrue(system.contains("never write the player's lines"), system);
    }

    /** The owner, 2026-11-29: she may start actions herself; the tags offered are the ones she could start now. */
    @Test
    void theTagsOfferedAreTheOnesGiven() {
        java.util.List<dev.lohrel.plasticmemories.npc.ReplyGesture> offered = java.util.List.of(dev.lohrel.plasticmemories.npc.ReplyGesture.NOD, dev.lohrel.plasticmemories.npc.ReplyGesture.HUG);
        String system = builder.build(settings, "John", ConversationMemory.empty(), "Hi",
                "The player is making conversation, not asking you to do anything.", NpcProfile.empty(),
                ImportedPromptContext.empty(), PromptPersona.DEFAULT, true, "", java.util.Optional.empty(), offered)
                .messages().get(0).content();

        assertTrue(system.contains("{nod} {hug}."), system);
        assertFalse(system.contains("{kiss}") || system.contains("{shrug}"), system);
    }

    /** The owner, 2026-11-29: empty profile fields are not sent as empty labels; an empty profile not at all. */
    @Test
    void emptyProfileFieldsAreLeftOut() {
        String partial = builder.build(settings, "John", ConversationMemory.empty(), "Hi",
                "The player is making conversation, not asking you to do anything.",
                NpcProfile.create("Village healer", "", "  ", ""), ImportedPromptContext.empty())
                .messages().get(0).content();
        assertTrue(partial.contains("Description: Village healer\nEnd character profile."), partial);
        assertFalse(partial.contains("Personality:") || partial.contains("Appearance:")
                || partial.contains("Backstory:"), partial);

        String none = builder.build(settings, "John", ConversationMemory.empty(), "Hi",
                "The player is making conversation, not asking you to do anything.", NpcProfile.empty(),
                ImportedPromptContext.empty()).messages().get(0).content();
        assertFalse(none.contains("Character profile") || none.contains("Description:"), none);
    }

    /** ADR 025: what her home holds is told as fact, apart from the decision's direction. */
    @Test
    void whatSheKnowsOfHerHomeIsToldAsFact() {
        ProviderRequest request = builder.build(settings, "John", ConversationMemory.empty(), "Is there food?",
                "The player is making conversation, not asking you to do anything.",
                NpcProfile.create("", "", "", ""), ImportedPromptContext.empty(), PromptPersona.DEFAULT, true,
                "In your kitchen: 12 Apple.");

        String system = request.messages().get(0).content();
        assertTrue(system.contains("In your kitchen: 12 Apple."), system);
        assertTrue(system.indexOf("In your kitchen") < system.indexOf("Write only the words John says out loud"), system);
    }

    /** Facts past their budget are cut at a sentence, not dropped: the first ones are the essentials. */
    @Test
    void longFactsAreCutAtASentenceNotDropped() {
        String facts = "You carry 2 Bread. " + "In your storage: " + "64 Oak Planks, ".repeat(200) + "64 Stone.";
        ProviderRequest request = builder.build(settings, "John", ConversationMemory.empty(), "Hi",
                "The player is making conversation, not asking you to do anything.",
                NpcProfile.create("", "", "", ""), ImportedPromptContext.empty(), PromptPersona.DEFAULT, true, facts);

        String system = request.messages().get(0).content();
        assertTrue(system.contains("You carry 2 Bread."), system);
        assertFalse(system.contains("64 Stone."), "the part past the budget is cut");
    }

    /** ADR 029: each line carries its moment, so a request asked again minutes later is not insistence. */
    @Test
    void eachLineCarriesItsMoment() {
        long day12at0810 = 11 * 24_000L + 2_167;
        ConversationMemory memory = ConversationMemory.empty()
                .append("an old line", "an old reply")
                .append("fetch me 3 apples", "Right away.",
                        java.util.Optional.of(new dev.lohrel.plasticmemories.memory.TurnTime(day12at0810, 5_000L, 1_000_000L)));
        Moment now = new Moment(day12at0810 + 83, 5_083L, "Rain", java.util.Optional.of("following you"), 1_120_000L);

        java.util.List<ProviderRequest.Message> messages = builder.build(settings, "John", memory, "fetch me 3 apples",
                "The player is making conversation, not asking you to do anything.", NpcProfile.empty(),
                ImportedPromptContext.empty(), PromptPersona.DEFAULT, true, "", java.util.Optional.of(now)).messages();

        assertEquals("an old line", messages.get(1).content(), "a turn from before has no time");
        assertEquals("[Day 12, 08:10] fetch me 3 apples", messages.get(3).content());
        assertTrue(messages.get(5).content().startsWith("[Day 12, 08:15 morning · Rain · She is: following you]\nfetch me 3 apples"),
                messages.get(5).content());
        assertTrue(messages.get(0).content().contains("Text in square brackets is a note to you"), messages.get(0).content());
    }

    /** Play, 2026-11-26/27: rules only ahead of the remembered turns were ignored; the reminder is read last. */
    @Test
    void theReplyRulesAreRepeatedAfterTheConversation() {
        ConversationMemory memory = ConversationMemory.empty().append("First", "First reply");

        ProviderRequest request = builder.build(settings, "John", memory, "Second",
                "The player is making conversation, not asking you to do anything.", NpcProfile.empty(),
                ImportedPromptContext.empty());
        java.util.List<ProviderRequest.Message> messages = request.messages();
        ProviderRequest.Message last = messages.get(messages.size() - 1);

        // A note on the player's line, not a message of its own: some backends refuse a system message last.
        assertEquals("user", last.role());
        String decided = "The player is making conversation, not asking you to do anything.";
        assertEquals("Second\n\n[" + PromptBuilder.reminder("John", decided) + "]", last.content());
        assertTrue(last.content().contains("only the words John says out loud"), last.content());
        assertTrue(PromptBuilder.reminder("John", "").length() < 500, "the reminder grew");
        assertTrue(messages.get(0).content().contains("square brackets"), "the system prompt says what the note is");
    }

    /**
     * ADR 031, play 2026-11-28: told she was cooking, she said there was no coal, as her earlier replies had.
     * What she has decided is read last too, so the conversation cannot overrule it.
     */
    @Test
    void whatSheHasDecidedIsRepeatedLast() {
        ConversationMemory memory = ConversationMemory.empty().append("Cook us something", "There's no coal.");
        String decided = "You have agreed to cook a meal, and you are already setting off to do it.";

        java.util.List<ProviderRequest.Message> messages = builder.build(settings, "John", memory,
                "There is coal now", decided, NpcProfile.empty(), ImportedPromptContext.empty()).messages();

        String last = messages.get(messages.size() - 1).content();
        assertTrue(last.endsWith("What you have decided: " + decided + "]"), last);
    }

    /**
     * ADR 031: her old replies go back without their narration, or each narrated reply teaches the next one.
     * The player's own lines are theirs and go back as written.
     */
    @Test
    void herRememberedRepliesGoBackWithoutNarration() {
        ConversationMemory memory = ConversationMemory.empty()
                .append("*waves* Hi!", "*I smile and wave back, brushing my hair aside* Hello there. *I tilt my head*")
                .append("Ready?", "*I nod slowly*");

        java.util.List<ProviderRequest.Message> messages = builder.build(settings, "John", memory, "Good",
                "The player is making conversation, not asking you to do anything.", NpcProfile.empty(),
                ImportedPromptContext.empty()).messages();

        assertEquals("*waves* Hi!", messages.get(1).content());
        assertEquals("Hello there.", messages.get(2).content());
        assertEquals("...", messages.get(4).content(), "a reply that was all narration says nothing");
    }

    /** Review, 2026-11-29: bold is emphasis in speech, and a stray asterisk must not eat the next line. */
    @Test
    void boldWordsAndStrayAsterisksAreNotNarration() {
        assertEquals("I really missed you.", PromptBuilder.formatRememberedReply("I **really** missed you. *I smile*"));
        assertEquals("2*3 is six. And 4*5?", PromptBuilder.formatRememberedReply("2*3 is six.\nAnd 4*5?"));
    }

    @Test
    void appendsRememberedHistoryThenThePlayerMessageInOrder() {
        ConversationMemory memory = ConversationMemory.empty()
                .append("First", "First reply")
                .append("Second", "Second reply");

        ProviderRequest request = builder.build(
                settings,
                "John",
                memory,
                "Third",
                "You are refusing to cook a meal. Why: you have nothing to cook.",
                NpcProfile.empty(),
                ImportedPromptContext.empty());

        assertEquals(6, request.messages().size());
        assertEquals("user", request.messages().get(1).role());
        assertEquals("First", request.messages().get(1).content());
        assertEquals("assistant", request.messages().get(2).role());
        assertEquals("First reply", request.messages().get(2).content());
        assertEquals("user", request.messages().get(3).role());
        assertEquals("Second", request.messages().get(3).content());
        assertEquals("assistant", request.messages().get(4).role());
        assertEquals("Second reply", request.messages().get(4).content());
        assertEquals("user", request.messages().get(5).role());
        assertTrue(request.messages().get(5).content().startsWith("Third\n\n["));
    }

    @Test
    void playerMessageRoleIsUserAndCarriesThePrivateMessage() {
        ProviderRequest request = builder.build(
                settings,
                "John",
                ConversationMemory.empty(),
                "This is private",
                "The player is making conversation, not asking you to do anything.",
                NpcProfile.empty(),
                ImportedPromptContext.empty());

        ProviderRequest.Message last = request.messages().get(request.messages().size() - 1);
        assertEquals("user", last.role());
        assertTrue(last.content().startsWith("This is private\n\n["), last.content());
    }

    @Test
    void rejectsAnOversizedPlayerMessage() {
        String huge = "x".repeat(513);
        assertThrows(IllegalArgumentException.class, () -> builder.build(
                settings,
                "John",
                ConversationMemory.empty(),
                huge,
                "You have agreed to cook a meal, and you are setting off to do it now.",
                NpcProfile.empty(),
                ImportedPromptContext.empty()));
    }
}
