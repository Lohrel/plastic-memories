package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.memory.ConversationTurn;
import dev.lohrel.plasticmemories.memory.TurnTime;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.provider.AiProvider;
import dev.lohrel.plasticmemories.provider.Moment;
import dev.lohrel.plasticmemories.provider.OpenAiCompatibleProvider;
import dev.lohrel.plasticmemories.provider.ProviderRequest;
import dev.lohrel.plasticmemories.provider.ProviderSettings;
import dev.lohrel.plasticmemories.provider.SamplingParameter;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The reply LLM's choice of skill, asked for only when the decision models disagree whether anything
 * was asked at all (ADR 028). Its answer is hostile input: a catalogue ID in the asked shape, or none.
 */
public final class SkillChoice {
    /** What the LLM chose: a skill, NONE for nothing asked, or (NONE, beyond) for what she cannot do. */
    public record Chosen(SkillId skill, boolean beyond) {
        /** As the LLM said it: a skill's name, NONE, or BEYOND. */
        public String label() {
            return beyond ? BEYOND : skill.name();
        }
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(SkillChoice.class);
    /** As measured on the play set (training project, benchmarks/abstain-and-llm-escalation.md). */
    private static final Map<SamplingParameter, Double> SAMPLING =
            Map.of(SamplingParameter.TEMPERATURE, 0.0, SamplingParameter.MAX_TOKENS, 300.0);
    private static final int RECENT_TURNS = 3;
    private static final int MAX_CONTEXT_LINE = 160;
    /** The asked answer is a few tokens; a long reply is not an answer to this question. */
    private static final int MAX_REPLY_LENGTH = 2_000;
    private static final Pattern ANSWER = Pattern.compile("\"skill\"\\s*:\\s*\"([A-Z_]+)\"");
    private static final String BEYOND = "BEYOND";
    private static final String BEYOND_DESCRIPTION = "asked for something no villager could or would do: hurt a "
            + "person or villager, steal, destroy someone's things, build, fly, travel to other worlds, change weather "
            + "or time, make things appear";
    // The labelling rules the decision models are trained on (training project, LABELS.md), with
    // examples of our own: none may resemble a play-set line, which is the ruler.
    private static final List<String> RULES = List.of(
            "Any form of asking counts: an order, a question, a wish or a suggestion that she should (\"you ought to get some sleep\" is SLEEP).",
            "Doing it together counts as asking her (\"we could go pick some wheat\" is HARVEST).",
            "Affection given to her is one she returns (\"*squeezes her hand*\" is HOLD_HANDS).",
            "Fighting monsters is DEFEND_ME; hurting a person or villager is BEYOND.",
            "Two asks in one line: the one she would do now.",
            "Items asked for are fetched: food is GIVE_FOOD, materials are FETCH_ITEM. CHOP, PROSPECT and HUNT only when chopping, mining or hunting is said outright.",
            "NONE when the player only describes their own doings or plans (\"I'll go water the garden\"), hints at a need (\"I'm thirsty\"), asks about her or the world, comments on a task already going, thanks, greets, reacts, sets a scene, or asks for a gesture such as a wave or a bow.");
    private static final String SYSTEM = system();

    /** The turn's decision, and what the LLM chose when it was asked and answered. */
    public record Outcome(DecisionResult decision, Optional<Chosen> chosen) {
    }

    private SkillChoice() {
    }

    /**
     * The models' decision when they agree; when they disputed it, the LLM's choice if it gives one in
     * time. Any failure, late or malformed answer leaves the models' decision: she does as before.
     */
    public static CompletableFuture<Outcome> settle(DecisionResult models, AiProvider provider, ProviderSettings settings,
                                                    List<ConversationTurn> recent, String playerMessage,
                                                    Optional<TurnTime> said, NpcState state, List<SkillId> available,
                                                    Duration timeout) {
        Outcome unchanged = new Outcome(models, Optional.empty());
        if (!models.disputed()) {
            return CompletableFuture.completedFuture(unchanged);
        }
        CompletableFuture<String> reply;
        try {
            reply = provider.reply(request(settings, recent, playerMessage, said));
        } catch (RuntimeException failure) {
            LOGGER.debug("Plastic Memories: the skill choice failed: {}", OpenAiCompatibleProvider.describeFailure(failure));
            return CompletableFuture.completedFuture(unchanged);
        }
        // A late answer is dropped here; the request itself runs on until the provider's own timeout.
        return reply.orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS)
                .handle((text, failure) -> {
                    if (failure != null) {
                        LOGGER.debug("Plastic Memories: the skill choice failed: {}",
                                OpenAiCompatibleProvider.describeFailure(failure));
                        return Optional.<Chosen>empty();
                    }
                    Optional<Chosen> chosen = parse(text);
                    if (chosen.isEmpty()) {
                        LOGGER.debug("Plastic Memories: the skill choice was not a catalogue answer");
                    }
                    return chosen;
                })
                .thenApply(chosen -> chosen.map(choice -> taken(models, choice, state, available)).orElse(unchanged));
    }

    /** The outcome of a valid choice; one apply() did not take is not reported as chosen. */
    private static Outcome taken(DecisionResult models, Chosen choice, NpcState state, List<SkillId> available) {
        DecisionResult decided = apply(models, choice, state, available);
        return decided == models ? new Outcome(models, Optional.empty()) : new Outcome(decided, Optional.of(choice));
    }

    /** The question, with her last few turns for context; sent to the provider that writes her replies. */
    public static ProviderRequest request(ProviderSettings settings, List<ConversationTurn> recent, String playerMessage) {
        return request(settings, recent, playerMessage, Optional.empty());
    }

    /** @param said when the new line was said: stamped like the turns before it, to tell a repeat from a new ask */
    public static ProviderRequest request(ProviderSettings settings, List<ConversationTurn> recent, String playerMessage,
                                          Optional<TurnTime> said) {
        StringBuilder asked = new StringBuilder();
        List<ConversationTurn> last = recent.subList(Math.max(0, recent.size() - RECENT_TURNS), recent.size());
        if (!last.isEmpty()) {
            asked.append("Recent conversation, for context only:\n");
            for (ConversationTurn turn : last) {
                // When it was said (ADR 029): the same words a while ago are a new request, not insistence.
                String when = turn.time().map(time -> " [" + Moment.stamp(time.dayTime()) + "]").orElse("");
                // Nobody spoke (ADR 036 §2): what happened, not a line of the player's.
                asked.append(turn.world() ? "Happened" : "Player").append(when).append(": ")
                        .append(cut(turn.playerMessage())).append('\n')
                        .append("Her: ").append(cut(turn.npcReply())).append('\n');
            }
            asked.append("\nThe player's new line")
                    .append(said.map(time -> " [" + Moment.stamp(time.dayTime()) + "]").orElse(""))
                    .append(", to decide on:\n");
        }
        asked.append(playerMessage);
        return new ProviderRequest(settings.withSampling(SAMPLING), List.of(
                new ProviderRequest.Message("system", SYSTEM),
                new ProviderRequest.Message("user", asked.toString())));
    }

    /** A catalogue ID in the asked shape, exactly once; anything else is no answer. */
    public static Optional<Chosen> parse(String reply) {
        if (reply == null || reply.length() > MAX_REPLY_LENGTH) {
            return Optional.empty();
        }
        Matcher answer = ANSWER.matcher(reply);
        if (!answer.find()) {
            return Optional.empty();
        }
        String id = answer.group(1);
        if (answer.find()) {
            // Two answers are no answer: it is not ours to pick between them.
            return Optional.empty();
        }
        if (id.equals(BEYOND)) {
            return Optional.of(new Chosen(SkillId.NONE, true));
        }
        for (SkillId skill : SkillId.values()) {
            if (skill.name().equals(id)) {
                return Optional.of(new Chosen(skill, false));
            }
        }
        return Optional.empty();
    }

    /**
     * The LLM's choice taken as hers, decided on as a model's choice is: whether she agrees from her
     * state (Willingness), the tone from the models. A built skill she cannot run now leaves the
     * models' answer: offering it was never the LLM's to do.
     *
     * @param available the built skills the models were offered for this line
     */
    public static DecisionResult apply(DecisionResult models, Chosen chosen, NpcState state, List<SkillId> available) {
        SkillId skill = chosen.skill();
        if (SkillId.implemented().contains(skill) && !available.contains(skill)) {
            return models;
        }
        DecisionAnswer<SkillId> intent = new DecisionAnswer<>(skill, Map.of(skill, 1.0), 1.0);
        return new DecisionResult(Willingness.of(state, skill), intent, models.tone(),
                skill == SkillId.NONE && chosen.beyond(), true);
    }

    private static String cut(String line) {
        String flat = line.replace('\n', ' ').strip();
        return flat.length() <= MAX_CONTEXT_LINE ? flat : flat.substring(0, MAX_CONTEXT_LINE) + "...";
    }

    /** Every skill in the order the models are trained on (group by group), then nothing, then beyond her. */
    private static String system() {
        StringBuilder options = new StringBuilder();
        for (SkillGroup group : SkillGroup.values()) {
            for (SkillId skill : group.skills()) {
                options.append(skill.name()).append(": ").append(skill.description()).append('\n');
            }
        }
        options.append(SkillId.NONE.name()).append(": ").append(SkillId.NONE.description()).append('\n')
                .append(BEYOND).append(": ").append(BEYOND_DESCRIPTION).append('\n');
        return "You read one chat line a Minecraft player wrote to their NPC companion and decide what, if anything, "
                + "the player is asking HER to do. Choose exactly one option ID.\n\nRules:\n- "
                + String.join("\n- ", RULES)
                + "\n\nOptions:\n" + options
                + "\nAnswer with only JSON: {\"skill\": \"<ID>\"}";
    }
}
