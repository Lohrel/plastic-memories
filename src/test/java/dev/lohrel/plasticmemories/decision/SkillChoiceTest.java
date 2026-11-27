package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.memory.ConversationTurn;
import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.provider.ProviderRequest;
import dev.lohrel.plasticmemories.provider.ProviderSettings;
import dev.lohrel.plasticmemories.provider.SamplingParameter;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** ADR 028: when the models disagree, the reply LLM chooses; its answer is hostile input. */
final class SkillChoiceTest {
    private static final NpcState FRIEND = new NpcState("villager", 60, NpcMood.CONTENT, 100, Optional.empty(),
            NpcDisposition.NEUTRAL, false);
    private static final ProviderSettings SETTINGS = ProviderSettings.create("https://example.com/v1", "test-model", "test-key")
            .withSampling(Map.of(SamplingParameter.TEMPERATURE, 1.2, SamplingParameter.TOP_P, 0.9));

    private static DecisionResult modelsSaidNothing() {
        return new WeightedDecisionEngine()
                .decide(new DecisionRequest(FRIEND, "hmm", List.of())).join().disputedByModels();
    }

    // The request

    /** The same answer every time, and short: the player's own sampling is for her replies. */
    @Test
    void theChoiceIsAskedForDeterministicallyAndBriefly() {
        ProviderRequest request = SkillChoice.request(SETTINGS, List.of(), "let's sit down");

        assertEquals(Map.of(SamplingParameter.TEMPERATURE, 0.0, SamplingParameter.MAX_TOKENS, 300.0),
                request.settings().sampling());
        assertEquals("test-model", request.settings().model());
    }

    /**
     * The prompt measured on the play set, byte for byte (training project,
     * benchmarks/abstain-and-llm-escalation.md): a change to it is measured again before it ships.
     */
    @Test
    void thePromptIsTheOneMeasured() throws Exception {
        String measured;
        try (var in = SkillChoiceTest.class.getResourceAsStream("/decision/skill_choice_system_v14.txt")) {
            measured = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }

        assertEquals(measured, SkillChoice.request(SETTINGS, List.of(), "sit").messages().get(0).content());
    }

    @Test
    void everySkillIsOfferedWithNothingAndBeyondHer() {
        String system = SkillChoice.request(SETTINGS, List.of(), "let's sit down").messages().get(0).content();

        for (SkillId skill : SkillId.values()) {
            assertTrue(system.contains(skill.name() + ": " + skill.description()), skill.name());
        }
        assertTrue(system.contains("BEYOND: "), system);
        assertTrue(system.contains("{\"skill\": \"<ID>\"}"), system);
    }

    /** Her last few turns give the line its meaning; older ones only cost time. */
    @Test
    void theLineComesLastWithOnlyTheRecentTurnsBeforeIt() {
        List<ConversationTurn> turns = List.of(
                new ConversationTurn("first line", "first reply"),
                new ConversationTurn("second line", "second reply"),
                new ConversationTurn("third line", "third reply"),
                new ConversationTurn("fourth line", "fourth reply"));

        List<ProviderRequest.Message> messages = SkillChoice.request(SETTINGS, turns, "let's sit down").messages();
        String asked = messages.get(messages.size() - 1).content();

        assertEquals(2, messages.size());
        assertEquals("user", messages.get(1).role());
        assertTrue(asked.endsWith("let's sit down"), asked);
        assertFalse(asked.contains("first line"), asked);
        assertTrue(asked.contains("second line") && asked.contains("fourth reply"), asked);
    }

    /** ADR 029: her recent turns carry their moments here too, so a fresh request is not taken for a repeat. */
    @Test
    void recentTurnsCarryTheirMoments() {
        ConversationTurn earlier = new ConversationTurn("fetch me 3 apples", "Right away.",
                Optional.of(new dev.lohrel.plasticmemories.memory.TurnTime(11 * 24_000L + 2_167, 100L, 1_000L)));
        Optional<dev.lohrel.plasticmemories.memory.TurnTime> now =
                Optional.of(new dev.lohrel.plasticmemories.memory.TurnTime(12 * 24_000L + 2_167, 24_100L, 2_000_000L));

        String asked = SkillChoice.request(SETTINGS, List.of(earlier), "fetch me 3 apples", now).messages().get(1).content();

        assertTrue(asked.contains("Player [Day 12, 08:10]: fetch me 3 apples"), asked);
        assertTrue(asked.contains("The player's new line [Day 13, 08:10], to decide on:"), asked);
    }

    @Test
    void aLongReplyInTheContextIsCut() {
        String rambling = "a".repeat(ConversationTurn.MAX_NPC_REPLY_LENGTH);
        String asked = SkillChoice.request(SETTINGS, List.of(new ConversationTurn("hi", rambling)), "sit")
                .messages().get(1).content();

        assertTrue(asked.length() < 1_000, "the context grew to " + asked.length());
    }

    // The answer

    @Test
    void aSkillIdInTheAskedShapeIsRead() {
        assertEquals(Optional.of(new SkillChoice.Chosen(SkillId.SIT, false)), SkillChoice.parse("{\"skill\": \"SIT\"}"));
        assertEquals(Optional.of(new SkillChoice.Chosen(SkillId.SIT, false)),
                SkillChoice.parse("```json\n{ \"skill\":\"SIT\" }\n```"));
        assertEquals(Optional.of(new SkillChoice.Chosen(SkillId.NONE, false)), SkillChoice.parse("{\"skill\": \"NONE\"}"));
        assertEquals(Optional.of(new SkillChoice.Chosen(SkillId.NONE, true)), SkillChoice.parse("{\"skill\": \"BEYOND\"}"));
    }

    /** Fail closed: anything but a catalogue ID in the asked shape is no answer. */
    @Test
    void anythingElseIsNoAnswer() {
        for (String reply : List.of("", "SIT", "{\"skill\": \"sit\"}", "{\"skill\": \"FLY\"}", "{\"skill\": SIT}",
                "{\"choice\": \"SIT\"}", "{\"skill\": \"SIT\"} or {\"skill\": \"KISS\"}",
                "{\"skill\": \"SIT\"}{\"skill\": \"SIT\"}",
                "{\"skill\": \"SIT\"}" + " ".repeat(5_000))) {
            assertEquals(Optional.empty(), SkillChoice.parse(reply), reply.strip());
        }
    }

    /** The shape is what counts, wherever it sits: a model that explains itself first still answered. */
    @Test
    void anAnswerAmidWordsIsStillRead() {
        assertEquals(Optional.of(new SkillChoice.Chosen(SkillId.SIT, false)),
                SkillChoice.parse("She is being asked to sit. {\"skill\": \"SIT\"}"));
        assertEquals(Optional.empty(), SkillChoice.parse(null));
    }

    // What it becomes

    /** The models read beyond her; the LLM reads a skill: beyond her no longer holds. */
    @Test
    void aSkillChosenOverBeyondHerClearsIt() {
        DecisionResult decided = SkillChoice.apply(modelsSaidNothing().beyondHer(),
                new SkillChoice.Chosen(SkillId.SIT, false), FRIEND, SkillId.implemented());

        assertFalse(decided.beyond());
        assertEquals(SkillId.SIT, decided.intent().choice());
    }

    @Test
    void aBuiltSkillSheCanDoNowIsTakenAsHerDecision() {
        DecisionResult decided = SkillChoice.apply(modelsSaidNothing(), new SkillChoice.Chosen(SkillId.SIT, false),
                FRIEND, SkillId.implemented());

        assertEquals(SkillId.SIT, decided.intent().choice());
        assertEquals(Compliance.OBEY, decided.compliance().choice());
        assertTrue(decided.actsOnSkill());
        assertTrue(decided.disputed());
    }

    /** The relationship still decides whether she agrees (Willingness), as for a model's choice. */
    @Test
    void whetherSheAgreesIsStillHerOwn() {
        NpcState stranger = new NpcState("villager", 0, NpcMood.CONTENT, 100, Optional.empty(),
                NpcDisposition.NEUTRAL, false);
        DecisionResult decided = SkillChoice.apply(modelsSaidNothing(), new SkillChoice.Chosen(SkillId.KISS, false),
                stranger, SkillId.implemented());

        assertEquals(Willingness.of(stranger, SkillId.KISS), decided.compliance());
    }

    /** A built skill the server cannot run now is not the LLM's to start: the models' answer stands. */
    @Test
    void aBuiltSkillThatCannotRunNowLeavesTheModelsAnswer() {
        DecisionResult models = modelsSaidNothing();
        DecisionResult decided = SkillChoice.apply(models, new SkillChoice.Chosen(SkillId.SIT, false), FRIEND,
                List.of(SkillId.FOLLOW));

        assertSame(models, decided);
    }

    /** One not built yet is recognised, then answered "not yet", as when a model reads it. */
    @Test
    void aSkillNotBuiltYetIsRecognised() {
        DecisionResult decided = SkillChoice.apply(modelsSaidNothing(), new SkillChoice.Chosen(SkillId.TRADE, false),
                FRIEND, SkillId.implemented());

        assertEquals(SkillId.TRADE, decided.intent().choice());
    }

    @Test
    void beyondHerAndNothingAskedAreTakenToo() {
        DecisionResult beyond = SkillChoice.apply(modelsSaidNothing(), new SkillChoice.Chosen(SkillId.NONE, true),
                FRIEND, SkillId.implemented());
        DecisionResult nothing = SkillChoice.apply(modelsSaidNothing().beyondHer(),
                new SkillChoice.Chosen(SkillId.NONE, false), FRIEND, SkillId.implemented());

        assertTrue(beyond.beyond());
        assertEquals(SkillId.NONE, beyond.intent().choice());
        assertFalse(nothing.beyond());
        assertEquals(SkillId.NONE, nothing.intent().choice());
        assertFalse(nothing.actsOnSkill());
    }

    // Settling the turn

    private static final java.time.Duration SOON = java.time.Duration.ofMillis(200);

    /** Counts its calls and answers as told. */
    private static final class Provider implements dev.lohrel.plasticmemories.provider.AiProvider {
        final java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        final java.util.function.Supplier<java.util.concurrent.CompletableFuture<String>> answer;

        Provider(java.util.function.Supplier<java.util.concurrent.CompletableFuture<String>> answer) {
            this.answer = answer;
        }

        @Override
        public java.util.concurrent.CompletableFuture<String> reply(ProviderRequest request) {
            calls.incrementAndGet();
            return answer.get();
        }
    }

    private static SkillChoice.Outcome settle(DecisionResult models, Provider provider) {
        return SkillChoice.settle(models, provider, SETTINGS, List.of(), "let's sit down", Optional.empty(), FRIEND,
                SkillId.implemented(), SOON).join();
    }

    @Test
    void whenTheModelsAgreeNothingIsAsked() {
        DecisionResult agreed = new WeightedDecisionEngine().decide(new DecisionRequest(FRIEND, "hmm", List.of())).join();
        Provider provider = new Provider(() -> java.util.concurrent.CompletableFuture.completedFuture("{\"skill\": \"SIT\"}"));

        SkillChoice.Outcome outcome = settle(agreed, provider);

        assertSame(agreed, outcome.decision());
        assertEquals(0, provider.calls.get());
    }

    @Test
    void whenTheyDisagreeTheLlmsAnswerIsTaken() {
        Provider provider = new Provider(() -> java.util.concurrent.CompletableFuture.completedFuture("{\"skill\": \"SIT\"}"));

        SkillChoice.Outcome outcome = settle(modelsSaidNothing(), provider);

        assertEquals(SkillId.SIT, outcome.decision().intent().choice());
        assertEquals(Optional.of(new SkillChoice.Chosen(SkillId.SIT, false)), outcome.chosen());
        assertEquals(1, provider.calls.get());
    }

    /**
     * A choice that is not taken (a built skill the models were not offered) is not reported as
     * chosen: the developer message and the recording would claim what she did not do.
     */
    @Test
    void aChoiceNotTakenIsNotReportedAsChosen() {
        DecisionResult models = modelsSaidNothing();
        SkillChoice.Outcome outcome = SkillChoice.settle(models,
                new Provider(() -> java.util.concurrent.CompletableFuture.completedFuture("{\"skill\": \"SIT\"}")),
                SETTINGS, List.of(), "sit", Optional.empty(), FRIEND, List.of(SkillId.FOLLOW), SOON).join();

        assertSame(models, outcome.decision());
        assertEquals(Optional.empty(), outcome.chosen());
    }

    @Test
    void aProviderThatThrowsLeavesTheModelsDecision() {
        DecisionResult models = modelsSaidNothing();
        Provider throwing = new Provider(() -> {
            throw new IllegalStateException("not configured");
        });

        assertSame(models, settle(models, throwing).decision());
    }

    /** No answer, a failure, a late answer or nonsense: she does as she would have without it. */
    @Test
    void anythingButAnAnswerLeavesTheModelsDecision() {
        List<java.util.function.Supplier<java.util.concurrent.CompletableFuture<String>>> failures = List.of(
                () -> java.util.concurrent.CompletableFuture.completedFuture("I think she should sit."),
                () -> java.util.concurrent.CompletableFuture.completedFuture(null),
                () -> java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException("HTTP_500")),
                java.util.concurrent.CompletableFuture::new);
        for (var failure : failures) {
            DecisionResult models = modelsSaidNothing();

            SkillChoice.Outcome outcome = settle(models, new Provider(failure));

            assertSame(models, outcome.decision());
            assertEquals(Optional.empty(), outcome.chosen());
        }
    }
}
