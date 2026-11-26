package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

final class HybridDecisionEngineTest {
    private static final NpcState FRIEND = new NpcState("villager", 60, NpcMood.CONTENT, 100, Optional.empty(),
            NpcDisposition.NEUTRAL, false);
    private static final NpcState STRANGER = new NpcState("villager", 0, NpcMood.CONTENT, 100, Optional.empty(),
            NpcDisposition.NEUTRAL, false);

    /** Remembers what it was offered, and answers nothing in particular. */
    private static final class Skills implements DecisionEngine {
        List<SkillId> offered;

        @Override
        public CompletableFuture<DecisionResult> decide(DecisionRequest request) {
            offered = request.availableSkills();
            return new WeightedDecisionEngine().decide(request);
        }
    }

    /** A stage that always gives the same answer, with these probabilities. */
    private static OptionScorer answers(Map<String, Double> probabilities) {
        return (text, options) -> probabilities;
    }

    private static List<SkillId> offeredFor(OptionScorer gate, OptionScorer route, NpcState state) {
        Skills skills = new Skills();
        new HybridDecisionEngine(gate, route, skills)
                .decide(new DecisionRequest(state, "anything", SkillId.implemented())).join();
        return skills.offered;
    }

    @Test
    void talkOffersNothing() {
        List<SkillId> offered = offeredFor(answers(Map.of("TALKING", 0.9)), answers(Map.of("FOOD", 0.9)), FRIEND);

        assertEquals(List.of(), offered);
    }

    /** The gate says it is a request; if the router says it is talk, both must agree before she acts. */
    @Test
    void theRoutersSecondOpinionCanStillSayItIsTalk() {
        List<SkillId> offered = offeredFor(answers(Map.of("WORK", 0.9)),
                answers(Map.of("TALKING", 0.7, "FOOD", 0.3)), FRIEND);

        assertEquals(List.of(), offered);
    }

    @Test
    void beyondHerOffersNothing() {
        assertEquals(List.of(), offeredFor(answers(Map.of("BEYOND", 0.9)), answers(Map.of("FOOD", 0.9)), FRIEND));
    }

    /** A clear group: its skills, built or not; one not built is recognised, then answered "not yet". */
    @Test
    void aRequestOffersTheRoutersGroup() {
        List<SkillId> offered = offeredFor(answers(Map.of("WORK", 0.9)), answers(Map.of("FOOD", 0.9)), FRIEND);

        assertEquals(List.of(SkillId.COOK, SkillId.GIVE_FOOD, SkillId.SHARE_MEAL, SkillId.EAT), offered);
    }

    @Test
    void anUnsureRouterOffersTwoGroups() {
        List<SkillId> offered = offeredFor(answers(Map.of("COMPANY", 0.9)),
                answers(Map.of("GOING", 0.5, "RESTING", 0.4, "FOOD", 0.1)), FRIEND);

        assertTrue(offered.contains(SkillId.FOLLOW));
        assertTrue(offered.contains(SkillId.SIT));
        assertTrue(!offered.contains(SkillId.COOK));
    }

    /** A stranger's "kiss me" is read as a kiss, and refused as one, not mistaken for a hug. */
    @Test
    void skillsTheRelationshipDoesNotAllowAreStillReadAndRefused() {
        List<SkillId> offered = offeredFor(answers(Map.of("AFFECTION", 0.9)), answers(Map.of("TOUCH", 0.9)), STRANGER);

        assertTrue(offered.contains(SkillId.KISS));
        assertEquals(Compliance.REFUSE, Willingness.of(STRANGER, SkillId.KISS).choice());
    }

    /** "Build me a house": beyond her, and the reply must say so, not treat it as small talk. */
    @Test
    void beyondHerIsCarriedToTheReply() {
        assertTrue(decided(answers(Map.of("BEYOND", 0.9)), answers(Map.of("FOOD", 0.9))).beyond());
        assertTrue(decided(answers(Map.of("WORK", 0.9)), answers(Map.of("BEYOND", 0.8, "FOOD", 0.2))).beyond());
        assertFalse(decided(answers(Map.of("TALKING", 0.9)), answers(Map.of("FOOD", 0.9))).beyond());
    }

    private static DecisionResult decided(OptionScorer gate, OptionScorer route) {
        return new HybridDecisionEngine(gate, route, new Skills())
                .decide(new DecisionRequest(FRIEND, "anything", SkillId.implemented())).join();
    }

    /** A built skill the server cannot run right now is not offered; one not built yet still is. */
    @Test
    void builtSkillsMustBeRunnable() {
        Skills skills = new Skills();
        new HybridDecisionEngine(answers(Map.of("COMPANY", 0.9)), answers(Map.of("RESTING", 0.9)), skills)
                .decide(new DecisionRequest(FRIEND, "anything", List.of(SkillId.SIT))).join();

        assertEquals(List.of(SkillId.SIT, SkillId.SLEEP), skills.offered);
    }

    /** A stage that fails must not cost the player an answer: the skill model decides alone. */
    @Test
    void aFailingStageFallsBackToTheSkillModel() {
        OptionScorer broken = (text, options) -> {
            throw new IllegalStateException("model gone");
        };
        List<SkillId> offered = offeredFor(broken, answers(Map.of("FOOD", 0.9)), FRIEND);

        assertEquals(SkillId.implemented(), offered);
    }

    // ADR 028: where the gate and the router disagree whether anything is asked, the reply LLM chooses.

    @Test
    void theGateHearingTalkAndTheRouterARequestIsADispute() {
        DecisionResult decided = decided(answers(Map.of("TALKING", 0.9)), answers(Map.of("GOING", 0.9)));

        assertTrue(decided.disputed());
        assertEquals(SkillId.NONE, decided.intent().choice());
    }

    @Test
    void theGateHearingARequestAndTheRouterTalkIsADispute() {
        assertTrue(decided(answers(Map.of("WORK", 0.9)), answers(Map.of("TALKING", 0.7, "FOOD", 0.3))).disputed());
        assertTrue(decided(answers(Map.of("WORK", 0.9)), answers(Map.of("BEYOND", 0.8, "FOOD", 0.2))).disputed());
    }

    /** Still read as beyond her, as before; the LLM may say otherwise. */
    @Test
    void theGateHearingBeyondHerAndTheRouterARequestIsADispute() {
        DecisionResult decided = decided(answers(Map.of("BEYOND", 0.9)), answers(Map.of("FOOD", 0.9)));

        assertTrue(decided.disputed());
        assertTrue(decided.beyond());
    }

    @Test
    void whenTheyAgreeThereIsNoDispute() {
        assertFalse(decided(answers(Map.of("WORK", 0.9)), answers(Map.of("FOOD", 0.9))).disputed());
        assertFalse(decided(answers(Map.of("TALKING", 0.9)), answers(Map.of("TALKING", 0.9))).disputed());
        assertFalse(decided(answers(Map.of("TALKING", 0.9)), answers(Map.of("BEYOND", 0.9))).disputed());
        assertFalse(decided(answers(Map.of("BEYOND", 0.9)), answers(Map.of("TALKING", 0.9))).disputed());
    }

    /** The router now reads talk too; failing there leaves talk as talk, not every skill offered. */
    @Test
    void aRouterFailingOnTalkLeavesItTalk() {
        OptionScorer broken = (text, options) -> {
            throw new IllegalStateException("model gone");
        };
        Skills skills = new Skills();
        DecisionResult decided = new HybridDecisionEngine(answers(Map.of("TALKING", 0.9)), broken, skills)
                .decide(new DecisionRequest(FRIEND, "anything", SkillId.implemented())).join();

        assertEquals(List.of(), skills.offered);
        assertFalse(decided.disputed());
    }

    /** Talk ranked second does not stop the next group from being offered, as the models were measured. */
    @Test
    void widenedGroupsSkipTalkAndBeyond() {
        List<SkillId> offered = offeredFor(answers(Map.of("COMPANY", 0.9)),
                answers(Map.of("GOING", 0.45, "TALKING", 0.30, "RESTING", 0.15, "BEYOND", 0.10)), FRIEND);

        assertTrue(offered.contains(SkillId.FOLLOW));
        assertTrue(offered.contains(SkillId.SIT));
    }
}
