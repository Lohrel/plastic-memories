package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class WeightedDecisionEngineTest {
    private static final List<SkillId> EVERY_SKILL = List.of(SkillId.COOK, SkillId.CHOP, SkillId.HARVEST);

    /**
     * Cooking and fetching are different jobs, and the built-in engine has to tell them apart from
     * phrases alone: only players with the model installed get real understanding.
     */
    @Test
    void askingForFoodIsNotTheSameAsAskingForCooking() {
        List<SkillId> both = List.of(SkillId.COOK, SkillId.GIVE_FOOD);

        assertEquals(SkillId.COOK, decide(
                state(60, NpcMood.HAPPY, 90, Optional.empty(), NpcDisposition.AGREEABLE),
                "cook dinner for me", both).intent().choice());
        assertEquals(SkillId.GIVE_FOOD, decide(
                state(60, NpcMood.HAPPY, 90, Optional.empty(), NpcDisposition.AGREEABLE),
                "bring me food", both).intent().choice());
        assertEquals(SkillId.GIVE_FOOD, decide(
                state(60, NpcMood.HAPPY, 90, Optional.empty(), NpcDisposition.AGREEABLE),
                "do you have something to eat", both).intent().choice());
    }

    @Test
    void afriendlyRestedNpcAgreesToAReasonableRequest() {
        DecisionResult result = decide(
                state(60, NpcMood.HAPPY, 90, Optional.empty(), NpcDisposition.AGREEABLE),
                "I'm starving, could you cook something?");

        assertEquals(Compliance.OBEY, result.compliance().choice());
        assertEquals(SkillId.COOK, result.intent().choice());
        assertTrue(result.compliance().probabilityOf(Compliance.OBEY) > 0.5,
                "expected a clear majority, got " + result.compliance().probabilities());
    }

    @Test
    void theAnnoyedDislikedFarmerMostlyRefuses() {
        // The example from the design discussion: hearts -30, annoyed, tired, already harvesting.
        DecisionResult result = decide(
                state(-30, NpcMood.ANNOYED, 22, Optional.of("HARVEST"), NpcDisposition.DIFFICULT),
                "We need wood, go to work.");

        assertEquals(SkillId.CHOP, result.intent().choice());
        double refuse = result.compliance().probabilityOf(Compliance.REFUSE);
        assertTrue(refuse > result.compliance().probabilityOf(Compliance.OBEY),
                "refusing should beat obeying, got " + result.compliance().probabilities());
        assertTrue(refuse > 0.4, "expected refusal to dominate, got " + refuse);
    }

    @Test
    void aWillingButBusyNpcAsksToDoItLater() {
        DecisionResult result = decide(
                state(70, NpcMood.CONTENT, 35, Optional.of("HARVEST"), NpcDisposition.AGREEABLE),
                "Could you chop some wood?");

        assertEquals(Compliance.DELAY, result.compliance().choice());
    }

    @Test
    void hatedPesteringCanBeIgnoredOutright() {
        DecisionResult result = decide(
                state(-95, NpcMood.MISERABLE, 10, Optional.of("HARVEST"), NpcDisposition.DIFFICULT),
                "Go chop wood, now.");

        assertTrue(result.compliance().probabilityOf(Compliance.IGNORE) > 0.15,
                "expected real weight on ignoring, got " + result.compliance().probabilities());
    }

    @Test
    void smallTalkAsksForNoSkill() {
        DecisionResult result = decide(
                state(40, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.NEUTRAL),
                "Good morning! Lovely weather today.");

        assertEquals(SkillId.NONE, result.intent().choice());
    }

    @Test
    void onlySkillsTheServerImplementsCanBeChosen() {
        DecisionResult result = new WeightedDecisionEngine(new Random(1)).decide(new DecisionRequest(
                state(40, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.NEUTRAL),
                "Chop me some wood please.",
                List.of(SkillId.COOK))).join();

        assertEquals(SkillId.NONE, result.intent().choice());
    }

    @Test
    void probabilitiesAreADistributionAndConfidenceIsTheMargin() {
        DecisionResult result = decide(
                state(0, NpcMood.NEUTRAL, 50, Optional.empty(), NpcDisposition.NEUTRAL), "Hello there.");

        double total = result.compliance().probabilities().values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(1.0, total, 1e-6);
        assertTrue(result.compliance().probabilities().values().stream().allMatch(value -> value >= 0));
        double top = result.compliance().probabilities().values().stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        assertTrue(result.compliance().confidence() <= top);
    }

    @Test
    void theSameSeedAndSituationGiveTheSameAnswer() {
        NpcState state = state(10, NpcMood.NEUTRAL, 60, Optional.empty(), NpcDisposition.NEUTRAL);

        assertEquals(
                new WeightedDecisionEngine(new Random(7)).decide(new DecisionRequest(state, "Cook please.", EVERY_SKILL)).join().compliance().choice(),
                new WeightedDecisionEngine(new Random(7)).decide(new DecisionRequest(state, "Cook please.", EVERY_SKILL)).join().compliance().choice());
    }

    @Test
    void outcomesVaryAcrossManyDrawsRoughlyFollowingTheProbabilities() {
        NpcState state = state(20, NpcMood.NEUTRAL, 60, Optional.empty(), NpcDisposition.NEUTRAL);
        WeightedDecisionEngine engine = new WeightedDecisionEngine(new Random(42));

        Set<Compliance> seen = new java.util.HashSet<>();
        for (int attempt = 0; attempt < 200; attempt++) {
            seen.add(engine.decide(new DecisionRequest(state, "Cook please.", EVERY_SKILL)).join().compliance().choice());
        }

        assertTrue(seen.size() > 1, "a middling NPC should not always answer the same way");
    }

    @Test
    void smallTalkIsNeverRefusedOrIgnored() {
        // Compliance is about skills. A greeting has nothing to refuse, so it must not roll one.
        for (String greeting : List.of("Good morning!", "Nice weather today.", "How is the village?")) {
            DecisionResult result = decide(
                    state(-80, NpcMood.MISERABLE, 20, Optional.of("HARVEST"), NpcDisposition.DIFFICULT), greeting);

            assertEquals(SkillId.NONE, result.intent().choice());
            assertEquals(Compliance.OBEY, result.compliance().choice(), "greeting was met with " + result.compliance().choice());
        }
    }

    @Test
    void talkingAboutViolenceIsNotAskingToBePunched() {
        DecisionResult result = decide(
                state(40, NpcMood.NEUTRAL, 80, Optional.empty(), NpcDisposition.NEUTRAL),
                "Did the zombie hit you? I had to fight three of them.");

        assertEquals(SkillId.NONE, result.intent().choice());
    }

    @Test
    void aHintIsNotAnOrder() {
        // docs/SKILLS.md: "I'm starving" is a hint. The NPC may talk about it; it triggers nothing.
        assertEquals(SkillId.NONE, decide(state(60, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.AGREEABLE),
                "I'm starving.").intent().choice());
        assertEquals(SkillId.COOK, decide(state(60, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.AGREEABLE),
                "I'm starving, could you cook something?").intent().choice());
    }

    @Test
    void anAmbiguousRequestAsksForNothingRatherThanGuessing() {
        // "Come here" fits both following and staying put; acting on a coin flip is worse than waiting.
        DecisionResult result = new WeightedDecisionEngine(new Random(1)).decide(new DecisionRequest(
                state(50, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.AGREEABLE),
                "Come here.", List.of(SkillId.FOLLOW, SkillId.WAIT))).join();

        assertEquals(SkillId.NONE, result.intent().choice());
    }

    @Test
    void affectionNeedsAffection() {
        DecisionRequest fromStranger = new DecisionRequest(
                state(0, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.AGREEABLE),
                "Kiss me.", List.of(SkillId.KISS, SkillId.COOK));
        DecisionRequest fromSweetheart = new DecisionRequest(
                state(90, NpcMood.HAPPY, 80, Optional.empty(), NpcDisposition.AGREEABLE),
                "Kiss me.", List.of(SkillId.KISS, SkillId.COOK));

        assertEquals(SkillId.NONE, new WeightedDecisionEngine(new Random(1)).decide(fromStranger).join().intent().choice());
        assertEquals(SkillId.KISS, new WeightedDecisionEngine(new Random(1)).decide(fromSweetheart).join().intent().choice());
    }

    @Test
    void multiWordTriggersWork() {
        DecisionResult result = new WeightedDecisionEngine(new Random(1)).decide(new DecisionRequest(
                state(40, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.NEUTRAL),
                "How are you today?", List.of(SkillId.SHOW_MOOD, SkillId.COOK))).join();

        assertEquals(SkillId.SHOW_MOOD, result.intent().choice());
    }

    @Test
    void toneFollowsTheRelationshipAndMood() {
        assertEquals(Tone.WARM, decide(state(80, NpcMood.HAPPY, 90, Optional.empty(), NpcDisposition.AGREEABLE),
                "Hello!").tone().choice());
        assertEquals(Tone.HOSTILE, decide(state(-90, NpcMood.MISERABLE, 30, Optional.empty(), NpcDisposition.DIFFICULT),
                "Hello!").tone().choice());
    }

    /**
     * Nought hearts is a stranger, not an enemy. A villager with a difficult temperament may be
     * plain-spoken, but a player who has done nothing has not earned coldness; the scale runs below
     * zero for those who have.
     */
    @Test
    void aStrangerIsMetNeutrally() {
        for (NpcDisposition disposition : NpcDisposition.values()) {
            Tone tone = decide(state(0, NpcMood.NEUTRAL, 80, Optional.empty(), disposition),
                    "good morning").tone().choice();

            assertTrue(tone == Tone.NEUTRAL || tone == Tone.WARM,
                    disposition + " met a stranger with " + tone);
        }
    }

    @Test
    void coldnessArrivesOnceItIsEarned() {
        assertEquals(Tone.HOSTILE, decide(state(-90, NpcMood.MISERABLE, 30, Optional.empty(),
                NpcDisposition.DIFFICULT), "cook for me").tone().choice());
        assertEquals(Tone.CURT, decide(state(-20, NpcMood.NEUTRAL, 40, Optional.empty(),
                NpcDisposition.DIFFICULT), "cook for me").tone().choice());
    }

    /** A foul mood is its own reason, even from someone who has nothing against the player. */
    @Test
    void aBadDayIsAlsoAReason() {
        Tone tone = decide(state(10, NpcMood.MISERABLE, 40, Optional.empty(), NpcDisposition.NEUTRAL),
                "cook for me").tone().choice();

        assertTrue(tone == Tone.CURT || tone == Tone.HOSTILE, "expected coldness, got " + tone);
    }

    private static DecisionResult decide(NpcState state, String message) {
        return decide(state, message, EVERY_SKILL);
    }

    private static DecisionResult decide(NpcState state, String message, List<SkillId> options) {
        return new WeightedDecisionEngine(new Random(1))
                .decide(new DecisionRequest(state, message, options))
                .join();
    }

    private static NpcState state(int relationship, NpcMood mood, int energy, Optional<String> activity, NpcDisposition disposition) {
        return new NpcState("farmer", relationship, mood, energy, activity, disposition, false);
    }

    /** The status command names the engine it is given; the rules engine must never claim to be the model. */
    @Test
    void theRulesEngineSaysWhatItIs() {
        assertEquals("the built-in rules", new WeightedDecisionEngine(new java.util.Random(0)).describe());
    }
}
