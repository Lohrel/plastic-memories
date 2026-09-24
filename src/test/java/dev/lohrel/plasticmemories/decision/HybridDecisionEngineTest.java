package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
            return new WeightedDecisionEngine(new java.util.Random(1)).decide(request);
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

    /** A stranger is not offered a kiss, whatever the models read: as with every other engine. */
    @Test
    void skillsTheRelationshipDoesNotAllowAreLeftOut() {
        List<SkillId> offered = offeredFor(answers(Map.of("AFFECTION", 0.9)), answers(Map.of("TOUCH", 0.9)), STRANGER);

        assertTrue(!offered.contains(SkillId.KISS));
        assertTrue(offered.contains(SkillId.PET_ANIMAL));
    }

    /** A built skill the server cannot run right now is not offered; one not built yet still is. */
    @Test
    void builtSkillsMustBeRunnable() {
        Skills skills = new Skills();
        new HybridDecisionEngine(answers(Map.of("WORK", 0.9)), answers(Map.of("FOOD", 0.9)), skills)
                .decide(new DecisionRequest(FRIEND, "anything", List.of(SkillId.GIVE_FOOD))).join();

        assertEquals(List.of(SkillId.GIVE_FOOD, SkillId.EAT), skills.offered);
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

    /** Talk ranked second does not stop the next group from being offered, as the models were measured. */
    @Test
    void widenedGroupsSkipTalkAndBeyond() {
        List<SkillId> offered = offeredFor(answers(Map.of("COMPANY", 0.9)),
                answers(Map.of("GOING", 0.45, "TALKING", 0.30, "RESTING", 0.15, "BEYOND", 0.10)), FRIEND);

        assertTrue(offered.contains(SkillId.FOLLOW));
        assertTrue(offered.contains(SkillId.SIT));
    }
}
