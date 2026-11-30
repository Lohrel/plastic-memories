package dev.lohrel.plasticmemories.client;

import com.mojang.logging.LogUtils;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.card.CardBindingStore;
import dev.lohrel.plasticmemories.card.CharacterCardFolder;
import dev.lohrel.plasticmemories.card.CharacterCards;
import dev.lohrel.plasticmemories.conversation.ConversationState;
import dev.lohrel.plasticmemories.conversation.Earshot;
import dev.lohrel.plasticmemories.conversation.ConversationTarget;
import dev.lohrel.plasticmemories.conversation.NpcCandidate;
import dev.lohrel.plasticmemories.conversation.NpcTargetResolver;
import dev.lohrel.plasticmemories.decision.BundledDecisionModel;
import dev.lohrel.plasticmemories.decision.Compliance;
import dev.lohrel.plasticmemories.decision.DecisionAnswer;
import dev.lohrel.plasticmemories.decision.DecisionDirection;
import dev.lohrel.plasticmemories.decision.DecisionEngine;
import dev.lohrel.plasticmemories.decision.DecisionModelFiles;
import dev.lohrel.plasticmemories.decision.DecisionOptions;
import dev.lohrel.plasticmemories.decision.DecisionRequest;
import dev.lohrel.plasticmemories.decision.DecisionResult;
import dev.lohrel.plasticmemories.decision.ReplyAction;
import dev.lohrel.plasticmemories.decision.ServerAnswer;
import dev.lohrel.plasticmemories.decision.SkillChoice;
import dev.lohrel.plasticmemories.decision.OnnxDecisionEngine;
import dev.lohrel.plasticmemories.decision.WeightedDecisionEngine;
import dev.lohrel.plasticmemories.decision.Willingness;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.lorebook.ClientLorebookInbox;
import dev.lohrel.plasticmemories.lorebook.ClientLorebookLibraryStore;
import dev.lohrel.plasticmemories.lorebook.ClientLorebookRequestContextLoader;
import dev.lohrel.plasticmemories.lorebook.ImportedPromptContext;
import dev.lohrel.plasticmemories.lorebook.LocalLorebookBindingKey;
import dev.lohrel.plasticmemories.memory.ConversationMemory;
import dev.lohrel.plasticmemories.memory.ConversationMemoryKey;
import dev.lohrel.plasticmemories.memory.ConversationMemoryStore;
import dev.lohrel.plasticmemories.memory.SessionRecording;
import dev.lohrel.plasticmemories.memory.TurnTime;
import dev.lohrel.plasticmemories.network.DeveloperMode;
import dev.lohrel.plasticmemories.network.DirectRequests;
import dev.lohrel.plasticmemories.network.NpcAppearanceRequestPayload;
import dev.lohrel.plasticmemories.network.NpcAppearanceUpdatePayload;
import dev.lohrel.plasticmemories.network.NpcExpressionRequestPayload;
import dev.lohrel.plasticmemories.network.NpcMomentPayload;
import dev.lohrel.plasticmemories.network.SkillAftermath;
import dev.lohrel.plasticmemories.network.SkillOutcomes;
import dev.lohrel.plasticmemories.network.NpcPartUploadPayload;
import dev.lohrel.plasticmemories.network.NpcProfileRequestPayload;
import dev.lohrel.plasticmemories.network.NpcProfileResponse;
import dev.lohrel.plasticmemories.network.NpcProfileResultCode;
import dev.lohrel.plasticmemories.network.NpcProfileUpdatePayload;
import dev.lohrel.plasticmemories.network.NpcStateRequestPayload;
import dev.lohrel.plasticmemories.network.PendingNpcRequests;
import dev.lohrel.plasticmemories.network.SkillRequestPayload;
import dev.lohrel.plasticmemories.client.parts.ClientWardrobe;
import dev.lohrel.plasticmemories.client.parts.DrawnParts;
import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.ReplyGesture;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcProfile;
import dev.lohrel.plasticmemories.npc.NpcNames;
import dev.lohrel.plasticmemories.npc.HomeContents;
import dev.lohrel.plasticmemories.npc.HomeFacts;
import dev.lohrel.plasticmemories.npc.NpcSnapshot;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.persona.PersonaStore;
import dev.lohrel.plasticmemories.provider.AiProvider;
import dev.lohrel.plasticmemories.provider.Moment;
import dev.lohrel.plasticmemories.provider.OpenAiCompatibleProvider;
import dev.lohrel.plasticmemories.provider.PromptBuilder;
import dev.lohrel.plasticmemories.provider.PromptPersona;
import dev.lohrel.plasticmemories.provider.ProviderSettingsStore;
import dev.lohrel.plasticmemories.skill.Fetching;
import dev.lohrel.plasticmemories.skill.HurryWords;
import dev.lohrel.plasticmemories.skill.ItemOrders;
import dev.lohrel.plasticmemories.skill.ModelReplyParser;
import dev.lohrel.plasticmemories.skill.Place;
import dev.lohrel.plasticmemories.skill.SkillId;
import dev.lohrel.plasticmemories.storage.PlayerFolders;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.OptionalDouble;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

/**
 * Client-side hub: runs every /plasticmemories command and the full private-message flow
 * (ask server for context -> build prompt -> call provider -> show reply -> save memory -> maybe request a skill).
 */
public final class ConversationOrchestrator {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final double TARGET_RANGE = Earshot.RANGE;

    private final ConversationState conversation = new ConversationState();
    /** Decides what the NPC does; the language model only writes the line (ADR 010). */
    private CompletableFuture<DecisionEngine> decisions;
    private final AiProvider provider;
    private final PromptBuilder promptBuilder;
    private final PendingNpcRequests<NpcSnapshot> stateInbox;
    private final PendingNpcRequests<NpcProfileResponse> profileInbox;
    private final AtomicLong nextRequestId = new AtomicLong(1);
    private ClientLorebookLibraryStore lorebookLibrary;
    private ClientLorebookRequestContextLoader lorebookContextLoader;
    // One instance, so the folder's parsed-card cache survives between messages.
    private CharacterCards characterCards;
    private boolean requestPending;
    /** Made on first use: the game directory is not known when the client starts. */
    private SessionRecording recording;
    /** One reaction a minute at most: the world can be exciting without emptying the player's wallet. */
    private static final long DANGER_QUIET_MILLIS = 60_000;
    /** How long a disputed line waits for the reply LLM's choice (ADR 028); measured: 2.4 s for 9 in 10. */
    private static final java.time.Duration CHOICE_TIMEOUT = java.time.Duration.ofSeconds(5);
    private long lastDangerReaction;
    /** When she may speak up about a moment, and what she has yet to say (ADR 036 §2). */
    private final SpeakingUp speakingUp = new SpeakingUp();

    public ConversationOrchestrator() {
        this.provider = new OpenAiCompatibleProvider(Duration.ofSeconds(30));
        this.promptBuilder = new PromptBuilder();
        this.stateInbox = PendingNpcRequests.NPC_STATE;
        this.profileInbox = PendingNpcRequests.PROFILES;
    }

    public ConversationOrchestrator(
            AiProvider provider,
            PromptBuilder promptBuilder,
            PendingNpcRequests<NpcSnapshot> stateInbox,
            PendingNpcRequests<NpcProfileResponse> profileInbox) {
        this.provider = provider;
        this.promptBuilder = promptBuilder;
        this.stateInbox = stateInbox;
        this.profileInbox = profileInbox;
    }

    public ConversationState conversation() {
        return conversation;
    }

    public boolean requestPending() {
        return requestPending;
    }

    public void clearOnDisconnect() {
        conversation.leave();
        speakingUp.clear();
        stateInbox.clear();
        profileInbox.clear();
        PendingNpcRequests.SKILL_RESULTS.clear();
        if (lorebookContextLoader != null) {
            lorebookContextLoader.clear();
        }
    }

    public int enter(String requestedName) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            showLocal(Component.literal("[Plastic Memories] Join a world before selecting an NPC."));
            return 0;
        }

        List<NpcCandidate> candidates = minecraft.level
                .getEntities(minecraft.player, minecraft.player.getBoundingBox().inflate(TARGET_RANGE))
                .stream()
                .filter(entity -> NpcTargetResolver.talkable(
                        BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString()))
                .map(entity -> new NpcCandidate(
                        entity.getUUID(),
                        entity.getName().getString(),
                        namespaceOf(entity),
                        minecraft.player.distanceToSqr(entity)))
                .toList();

        var resolution = NpcTargetResolver.resolve(requestedName, candidates, TARGET_RANGE);
        return switch (resolution.status()) {
            case FOUND -> {
                var target = resolution.target().orElseThrow();
                conversation.enter(target);
                int rememberedTurns = currentMemoryKey()
                        .map(key -> memoryStore().load(key).turns().size())
                        .orElse(0);
                showLocal(Component.literal("[Plastic Memories] Private conversation with " + target.name()
                        + " started with " + rememberedTurns
                        + " remembered turns. Use /plasticmemories leave to exit."));
                yield 1;
            }
            case NOT_FOUND -> {
                showLocal(Component.literal("[Plastic Memories] No nearby MCA NPC named \"" + requestedName + "\"."));
                yield 0;
            }
            case AMBIGUOUS -> {
                showLocal(Component.literal("[Plastic Memories] More than one nearby MCA NPC is named \""
                        + requestedName + "\"."));
                yield 0;
            }
        };
    }

    public void sendPrivateMessage(String message) {
        var target = conversation.target();
        if (target.isEmpty()) {
            return;
        }
        var convTarget = target.orElseThrow();
        showLocal(Component.literal("[You -> " + convTarget.name() + "] ").append(message));
        // Out of earshot the line goes no further, not even to the provider; the conversation stays open.
        if (!Earshot.hears(distanceSquaredTo(convTarget.npcId()))) {
            showLocal(Component.literal("[Plastic Memories] " + Earshot.tooFar(convTarget.name())));
            return;
        }
        if (requestPending) {
            showLocal(Component.literal("[Plastic Memories] Wait for the current reply before sending another message."));
            return;
        }

        var settings = providerSettingsStore().load();
        if (settings.isEmpty()) {
            showLocal(Component.literal("[Plastic Memories] Configure a provider with /plasticmemories provider."));
            return;
        }
        var memoryKey = currentMemoryKey();
        if (memoryKey.isEmpty()) {
            showLocal(Component.literal("[Plastic Memories] Private memory is unavailable in this world."));
            return;
        }

        ConversationMemoryStore store = memoryStore();
        var memory = store.load(memoryKey.orElseThrow());
        // Now, while the player is still looking at whatever they are talking about.
        ClientScene scene = ClientScene.capture(Minecraft.getInstance(), convTarget.npcId());
        // The moment it was said (ADR 029): kept with the turn, and marked on the line.
        Minecraft game = Minecraft.getInstance();
        boolean inWorld = game.level != null && game.player != null;
        TurnTime said = new TurnTime(inWorld ? Math.max(0, game.level.getDayTime()) : 0,
                inWorld ? Math.max(0, game.level.getGameTime()) : 0, System.currentTimeMillis());
        String weather = inWorld ? ClientScene.weather(game.level, game.player.blockPosition()) : "Clear";
        requestPending = true;
        if (DeveloperMode.enabled()) {
            showLocal(Component.literal("[Plastic Memories] " + convTarget.name() + " is thinking..."));
        }
        // Ask the server how the NPC is doing and for its shared profile, in parallel. If the server
        // is slow, carry on after 3 s with safe defaults rather than holding up the chat.
        long stateRequestId = nextRequestId.getAndIncrement();
        long profileRequestId = nextRequestId.getAndIncrement();
        var snapshot = stateInbox.expect(convTarget.npcId(), stateRequestId)
                .completeOnTimeout(NpcSnapshot.unknown(), 3, TimeUnit.SECONDS);
        var profile = profileInbox.expect(convTarget.npcId(), profileRequestId)
                .completeOnTimeout(
                        new NpcProfileResponse(NpcProfileResultCode.RATE_LIMITED, NpcProfile.empty(), false),
                        3,
                        TimeUnit.SECONDS);
        PacketDistributor.sendToServer(new NpcStateRequestPayload(convTarget.npcId(), stateRequestId));
        PacketDistributor.sendToServer(new NpcProfileRequestPayload(convTarget.npcId(), profileRequestId));
        PromptPersona persona = currentPersona();
        ImportedPromptContext importedLore;
        try {
            importedLore = loadImportedLorebookContext(memoryKey.orElseThrow(), memory, message);
        } catch (RuntimeException exception) {
            // Without this, requestPending would stay true and every later message would be refused.
            requestPending = false;
            showLocal(Component.literal("[Plastic Memories] Could not load this NPC's card or lorebooks."));
            return;
        }
        snapshot.thenCombine(profile, ProviderContext::new)
                // Where the models disagree whether anything was asked, the reply LLM chooses (ADR 028).
                .thenCompose(context -> decide(context, message)
                        .thenCompose(models -> SkillChoice.settle(models, provider, settings.orElseThrow(),
                                memory.turns(), message, Optional.of(said), context.snapshot().state(), offeredSkills(),
                                CHOICE_TIMEOUT))
                        .thenApply(settled -> new DecidedTurn(context, settled.decision(), Optional.empty(),
                                settled.chosen())))
                .thenApply(turn -> {
                    if (DeveloperMode.enabled()) {
                        tellPlayer(describeDecision(turn.decision(), turn.context().snapshot().state())
                                + describeDispute(turn.decision(), turn.chosen()));
                    }
                    return turn;
                })
                // The server answers first (ADR 014): the skill is asked for now, and the reply waits
                // for what the server did with it, so she never says she is doing something she is
                // not. The wait is a tick or two; she is already walking while she finds the words.
                .thenCompose(turn -> requestSkillFor(turn, convTarget.npcId(), message)
                        .thenApply(server -> new DecidedTurn(turn.context(), turn.decision(), server, turn.chosen())))
                // Item names come from the client's game, read on its own thread (ADR 025).
                .thenCompose(turn -> CompletableFuture.supplyAsync(
                                () -> HomeFacts.describe(turn.context().snapshot().home(), ClientItemNames::name),
                                Minecraft.getInstance())
                        .thenCompose(facts -> {
                            if (turn.decision().compliance().choice() == Compliance.IGNORE) {
                                // Being ignored costs nothing: no request is made at all (ADR 011).
                                return CompletableFuture.completedFuture(new Turn(turn, null));
                            }
                            var providerRequest = promptBuilder.build(
                                    settings.orElseThrow(),
                                    convTarget.name(),
                                    memory,
                                    message,
                                    sinceLastTurn(convTarget.npcId(),
                                            SkillOutcomes.Where.of(turn.context().snapshot().home().access()))
                                            + DecisionDirection.describe(
                                            turn.decision(), turn.context().snapshot().state(),
                                            SkillId.implemented().contains(turn.decision().intent().choice()),
                                            scene.forSkill(turn.decision().intent().choice(), message),
                                            turn.server()),
                                    turn.context().profileResponse().result() == NpcProfileResultCode.SUCCESS
                                            ? turn.context().profileResponse().profile()
                                            : NpcProfile.empty(),
                                    importedLore,
                                    persona,
                                    true,
                                    facts,
                                    Optional.of(new Moment(said.dayTime(), said.ticks(), weather,
                                            turn.context().snapshot().state().currentActivity().map(Moment::doing),
                                            said.realMillis())),
                                    ReplyAction.offered(turn.context().snapshot().state(), turn.server()));
                            return provider.reply(providerRequest).thenApply(reply -> new Turn(turn, reply));
                        }))
                // Back to the main thread: chat, memory and packets must not be touched from the HTTP thread.
                .whenComplete((turn, error) -> Minecraft.getInstance().execute(() -> {
                    requestPending = false;
                    // The player may have left or switched NPC while waiting. Still save the memory, but stay quiet.
                    boolean targetStillActive = conversation.target()
                            .map(active -> active.npcId().equals(convTarget.npcId()))
                            .orElse(false);
                    if (error != null) {
                        // The chat line has to stay vague; the log is the only place that can say
                        // what actually went wrong, and without it a failure is undiagnosable.
                        LOGGER.warn("Plastic Memories: the private message failed: {}",
                                OpenAiCompatibleProvider.describeFailure(error));
                        if (targetStillActive) {
                            showLocal(Component.literal("[Plastic Memories] "
                                    + OpenAiCompatibleProvider.safeFailureMessage(error)));
                        }
                        return;
                    }
                    if (turn.reply() == null) {
                        if (targetStillActive) {
                            showLocal(Component.literal("[Plastic Memories] " + convTarget.name()
                                    + " carries on as if you had not spoken."));
                        }
                        return;
                    }
                    ModelReplyParser.Reply parsed = ModelReplyParser.parse(turn.reply());
                    String dialogue = parsed.dialogue();
                    if (targetStillActive) {
                        // The face she makes as she answers (ADR 019): only the expression is sent.
                        turn.decided().decision().tone().choice().expression().ifPresent(face ->
                                PacketDistributor.sendToServer(new NpcExpressionRequestPayload(convTarget.npcId(), face)));
                    }
                    try {
                        store.save(memoryKey.orElseThrow(), memory.append(message, dialogue, Optional.of(said)));
                    } catch (IOException exception) {
                        if (targetStillActive) {
                            showLocal(Component.literal("[Plastic Memories] Reply received, but private memory could not be saved."));
                        }
                    }
                    // ADR 031: a tag that is a skill she starts herself, when she is free and willing, and only
                    // while the player is still with her; the server checks it as any request, and refuses it
                    // if she is busy. Other gestures have no animation yet: they are only named.
                    Optional<SkillId> ownAction = !targetStillActive ? Optional.empty()
                            : parsed.gesture().flatMap(gesture -> ReplyAction.toStart(
                                    gesture, turn.decided().context().snapshot().state(), turn.decided().server()));
                    recordExchange(convTarget.name(), message, dialogue, turn.decided().decision(),
                            turn.decided().chosen(), parsed, ownAction, turn.decided().server(), targetStillActive);
                    if (!targetStillActive) {
                        return;
                    }
                    showLocal(Component.literal("[" + convTarget.name() + " -> You] ").append(dialogue));
                    ownAction.ifPresent(skill -> startOnHerOwn(convTarget.npcId(), skill));
                    if (DeveloperMode.enabled()) {
                        parsed.gesture().ifPresent(gesture -> tellPlayer("Gesture: " + gesture.tag() + (
                                ownAction.isPresent() ? ", which she starts herself."
                                : gesture.action().isPresent() ? " (not started: she is busy, was just asked "
                                        + "something, is unwilling, or it is not built)."
                                : " (not animated yet).")));
                    }
                }));
    }

    /**
     * The downloaded model reads the player's message when it is installed; otherwise the built-in
     * rules engine answers everything. Either way the decision is made here, on the client, because
     * the message is private.
     */
    private synchronized CompletableFuture<DecisionEngine> decisions() {
        if (decisions == null) {
            // Opening the model reads 56 MB and takes about a second, which would be a visible
            // freeze if it happened on the thread that draws the game.
            decisions = CompletableFuture.supplyAsync(ConversationOrchestrator::openDecisionEngine)
                    // The future is kept for the session, so a failure here would cost every later
                    // message its reply, not just this one.
                    .exceptionally(failure -> {
                        LOGGER.warn("Plastic Memories: the decision engine could not be prepared.", failure);
                        return new WeightedDecisionEngine();
                    });
        }
        return decisions;
    }

    /**
     * Starts loading the model now rather than on the first message, so nobody's first line to an
     * NPC waits a second for it, and makes the folders players drop their own files into. Called on
     * joining a world; the loading itself is off-thread.
     */
    public void prepareDecisions() {
        PlayerFolders.create(configDirectory());
        decisions();
    }

    private static DecisionEngine openDecisionEngine() {
        DecisionEngine rules = new WeightedDecisionEngine();
        Path modelDirectory = configDirectory().resolve("decision-model");
        // The all-in-one jar carries the model; the normal jar does not, and this does nothing.
        BundledDecisionModel.Result unpacked = BundledDecisionModel.installFromJar(modelDirectory);
        if (unpacked != BundledDecisionModel.Result.NOT_BUNDLED) {
            LOGGER.info("Plastic Memories: bundled decision model: {}.", unpacked);
        }
        if (BundledDecisionModel.unfinished(modelDirectory)) {
            // Half a new model beside half an old one would read messages wrongly and say nothing
            // about it. The rules engine answers until an unpack finishes, on this launch or the next.
            LOGGER.warn("Plastic Memories: the decision model in {} is not fully unpacked; using the built-in rules.",
                    modelDirectory);
            return rules;
        }
        DecisionModelFiles files = new DecisionModelFiles(modelDirectory);
        if (!DecisionModelFiles.runtimeAvailable() || !files.installed()) {
            LOGGER.info("Plastic Memories: no decision model installed, using the built-in rules.");
            return rules;
        }
        List<String> missingLibraries = files.natives().missing();
        if (!missingLibraries.isEmpty()) {
            // The model is there but its binaries are not, which the player can fix themselves,
            // so say which files are missing rather than just falling back quietly.
            LOGGER.warn("Plastic Memories: decision model found, but {} is missing {}.",
                    files.natives().directory(), String.join(", ", missingLibraries));
            tellPlayer("The decision model needs its runtime files in "
                    + DecisionModelFiles.NATIVE_DIRECTORY + "/: missing " + String.join(", ", missingLibraries)
                    + ". Using the built-in rules.");
            return rules;
        }
        try {
            DecisionEngine model = OnnxDecisionEngine.open(files, rules);
            LOGGER.info("Plastic Memories: decision model loaded from {}.", files.model());
            return model;
        } catch (Exception | LinkageError | AssertionError failure) {
            // Native libraries fail with errors rather than exceptions, and a model that will not
            // load is not worth losing the conversation over: the rules engine answers.
            LOGGER.warn("Plastic Memories: the decision model could not be loaded.", failure);
            tellPlayer("The decision model could not be loaded; using the built-in rules.");
            return rules;
        }
    }

    /**
     * For developer messages: what was read and whether she goes along with it, so a turn with no
     * skill says why (not asked, beyond her, not built yet, or a reason to refuse).
     */
    private static String describeDecision(DecisionResult decision, NpcState state) {
        SkillId skill = decision.intent().choice();
        if (skill == SkillId.NONE) {
            return "Read: " + (decision.beyond() ? "a request beyond her" : read(decision.intent())) + ".";
        }
        String answer = !SkillId.implemented().contains(skill) ? "not built yet, so she says so"
                : switch (decision.compliance().choice()) {
                    case OBEY -> "she agrees";
                    case REFUSE -> "she refuses: " + String.join("; ", Willingness.reasons(state, skill));
                    case IGNORE -> "she ignores it";
                };
        return "Read: " + read(decision.intent()) + "; " + answer + ".";
    }

    /** Whether the models disagreed, and what the reply LLM made of it (ADR 028); empty when they agreed. */
    private static String describeDispute(DecisionResult decision, Optional<SkillChoice.Chosen> chosen) {
        if (!decision.disputed()) {
            return "";
        }
        return chosen.map(choice -> " The models disagreed; the reply model chose " + choice.label() + ".")
                .orElse(" The models disagreed; the reply model gave no usable answer, so their reading stands.");
    }

    /**
     * What the engine made of a message. A reading too close to call is reported as what it nearly
     * was, because "NONE at 24%" reads like a bug rather than an NPC deciding nothing was asked.
     */
    private static String read(DecisionAnswer<SkillId> intent) {
        SkillId closest = intent.mostLikely();
        if (intent.choice() == closest) {
            return String.format("%s (%.0f%% sure)", closest, 100 * intent.probabilityOf(closest));
        }
        return String.format("%s (nothing clear enough; closest was %s at %.0f%%)",
                intent.choice(), closest, 100 * intent.probabilityOf(closest));
    }

    /** Paths in chat end up in screenshots, so they are shown from the game folder down. */
    private static String relativeToGame(Path path) {
        Path gameDirectory = Minecraft.getInstance().gameDirectory.toPath();
        return path.startsWith(gameDirectory) ? gameDirectory.relativize(path).toString() : path.toString();
    }

    /** Chat is the client thread's, so anything said from a background thread goes through here. */
    private static void tellPlayer(String message) {
        Minecraft.getInstance().execute(() -> showLocal(Component.literal("[Plastic Memories] " + message)));
    }

    /**
     * Asks the server for the skill, and completes with its first answer (started, done, or why
     * not), matched by NPC and request id; with no answer in time, with "no answer", so nothing is
     * claimed. Empty when nothing is asked of the server.
     */
    private CompletableFuture<Optional<ServerAnswer>> requestSkillFor(DecidedTurn turn, UUID npcId, String message) {
        DecisionResult decision = turn.decision();
        SkillId skill = decision.intent().choice();
        if (!decision.actsOnSkill() || !SkillId.implemented().contains(skill)) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        // Which item and how many (ADR 025, 026): the names written down on the game's thread, the reading
        // done off it, as matching every item in a large modpack is not the game thread's work.
        boolean fetches = skill == SkillId.GIVE_FOOD || skill == SkillId.FETCH_ITEM;
        CompletableFuture<Optional<Fetching>> read = !fetches ? CompletableFuture.completedFuture(Optional.empty())
                : CompletableFuture.supplyAsync(ClientItemCatalogue::snapshot, Minecraft.getInstance())
                        .thenApplyAsync(game -> ItemOrders.read(skill, message, turn.context().snapshot().home(), game));
        return read
                .thenCompose(fetching -> {
                    if (skill == SkillId.FETCH_ITEM && unknown(turn.context().snapshot().home())) {
                        // What her home holds was not told in time: "none of it there" would be a guess.
                        return CompletableFuture.completedFuture(Optional.of(ServerAnswer.noAnswer()));
                    }
                    if (skill == SkillId.FETCH_ITEM && fetching.flatMap(Fetching::order).isEmpty()) {
                        // Nothing named that she could look for: she asks which, and nothing is sent.
                        return CompletableFuture.completedFuture(Optional.of(SkillOutcomes.notSureWhichItem()));
                    }
                    String detail = fetching.map(Fetching::detail).orElseGet(() -> detailFor(skill, message));
                    long requestId = nextRequestId.getAndIncrement();
                    // How it ends later is told on the next turn (SkillAftermath).
                    SkillAftermath.track(npcId, requestId, skill, fetching);
                    // Waiting before sending, so even an instant answer finds someone to hand it to.
                    CompletableFuture<Optional<ServerAnswer>> answer = PendingNpcRequests.SKILL_RESULTS
                            .expect(npcId, requestId)
                            .orTimeout(SKILL_ANSWER_SECONDS, TimeUnit.SECONDS)
                            .handle((result, error) -> Optional.of(error != null
                                    ? ServerAnswer.noAnswer()
                                    : SkillOutcomes.answer(skill, result.result(), result.amount(), fetching,
                                            SkillOutcomes.Where.of(turn.context().snapshot().home().access()),
                                            result.shortfall(), result.meal())));
                    boolean hurry = HurryWords.in(message);
                    Minecraft.getInstance().execute(() -> send(npcId, requestId, skill, detail, false, hurry));
                    return answer;
                });
    }

    /**
     * Asks the server for a skill her own reply started (ADR 031), as a request the player made would be;
     * nobody waits for the answer, and how it ends is told to her next turn (SkillAftermath).
     */
    private void startOnHerOwn(UUID npcId, SkillId skill) {
        long requestId = nextRequestId.getAndIncrement();
        // Tracked even when it is quick: her line said she would, so a failure is news (SkillAftermath.trackOwn).
        SkillAftermath.trackOwn(npcId, requestId, skill);
        send(npcId, requestId, skill, "", true, false);
    }

    /**
     * Every skill request goes out here: the player's words, a typed command, or her own reply (herOwn).
     * Only the player's words can tell her to hurry (ADR 033 §1).
     */
    private static void send(UUID npcId, long requestId, SkillId skill, String detail, boolean herOwn,
                             boolean hurry) {
        PacketDistributor.sendToServer(new SkillRequestPayload(npcId, requestId, skill.name(), detail, herOwn, hurry));
    }

    private static boolean unknown(HomeContents home) {
        return home.access() == HomeContents.Access.UNKNOWN;
    }

    /**
     * The one bounded argument a skill takes besides an item order, read from what the player said:
     * which place to show them. Only the place's name goes to the server, never the words it was read from.
     */
    private static String detailFor(SkillId skill, String message) {
        return skill == SkillId.SHOW_ME ? Place.of(message).name() : "";
    }

    private CompletableFuture<DecisionResult> decide(ProviderContext context, String message) {
        return decisions().thenCompose(engine -> engine.decide(
                new DecisionRequest(context.snapshot().state(), message, offeredSkills())));
    }

    /** The skills a player's line may start: the ones the models are offered, and the LLM's choice is held to. */
    private static List<SkillId> offeredSkills() {
        return DecisionOptions.offer(SkillId.implemented());
    }

    /**
     * Something started hunting the NPC being talked to, so they say something about it. This is
     * the world prompting the conversation rather than the player, and it costs a provider call, so
     * it is rate limited and only happens while that NPC is the one being spoken to.
     */
    public void reactToDanger(java.util.UUID npcId, net.minecraft.resources.ResourceLocation attacker) {
        var target = conversation.target();
        if (target.isEmpty() || !target.orElseThrow().npcId().equals(npcId) || requestPending) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastDangerReaction < DANGER_QUIET_MILLIS) {
            return;
        }
        var settings = providerSettingsStore().load();
        var memoryKey = currentMemoryKey();
        if (settings.isEmpty() || memoryKey.isEmpty()) {
            return;
        }
        lastDangerReaction = now;
        String name = threatName(attacker);
        String event = "A " + name + " has started coming straight for you, close enough to reach you.";
        ConversationTarget convTarget = target.orElseThrow();
        ConversationMemory memory = memoryStore().load(memoryKey.orElseThrow());
        requestPending = true;
        provider.reply(promptBuilder.build(
                        settings.orElseThrow(),
                        convTarget.name(),
                        memory,
                        event,
                        "You have just noticed the " + name + ". Say one short line about it, in your own words.",
                        NpcProfile.empty(),
                        ImportedPromptContext.empty(),
                        currentPersona(),
                        false))
                .orTimeout(20, TimeUnit.SECONDS)
                .whenComplete((reply, error) -> Minecraft.getInstance().execute(() -> {
                    requestPending = false;
                    if (error != null || reply == null) {
                        // A missed line is not worth telling the player about; they can see the mob.
                        LOGGER.debug("Plastic Memories: no reaction to danger: {}",
                                error == null ? "empty reply" : OpenAiCompatibleProvider.describeFailure(error));
                        return;
                    }
                    if (conversation.target().map(active -> active.npcId().equals(npcId)).orElse(false)) {
                        showLocal(Component.literal("[" + convTarget.name() + " -> You] ")
                                .append(ModelReplyParser.dialogue(reply)));
                    }
                }));
    }

    /**
     * Something happened to an NPC that she speaks up about (ADR 036 §2); the server tells only her owner.
     * One short line now, in her own words, kept in her memory like any reply; or, out of earshot, with a
     * reply pending or within a minute of the last, told her the next time the owner talks to her.
     */
    public void speakUp(NpcMomentPayload moment) {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || game.player == null) {
            return;
        }
        UUID npcId = moment.npcId();
        long now = System.currentTimeMillis();
        String fact = momentFact(moment);
        Entity npc = findEntity(game, npcId);
        var settings = providerSettingsStore().load();
        Optional<String> world = currentWorldIdentity(game);
        if (npc == null || settings.isEmpty() || world.isEmpty() || requestPending || !speakingUp.mayNow(npcId, now)
                || !Earshot.hears(OptionalDouble.of(game.player.distanceToSqr(npc)))) {
            speakingUp.keep(npcId, fact, now);
            return;
        }
        speakingUp.spoke(npcId, now);
        String name = npc.getName().getString();
        ConversationMemoryKey key = new ConversationMemoryKey(world.get(), game.player.getUUID(), npcId);
        ConversationMemoryStore store = memoryStore();
        ConversationMemory memory = store.load(key);
        TurnTime when = new TurnTime(Math.max(0, game.level.getDayTime()), Math.max(0, game.level.getGameTime()), now);
        ImportedPromptContext lore;
        try {
            lore = loadImportedLorebookContext(key, memory, fact);
        } catch (RuntimeException unreadable) {
            lore = ImportedPromptContext.empty();
        }
        ImportedPromptContext importedLore = lore;
        long profileRequestId = nextRequestId.getAndIncrement();
        var profile = profileInbox.expect(npcId, profileRequestId).completeOnTimeout(
                new NpcProfileResponse(NpcProfileResultCode.RATE_LIMITED, NpcProfile.empty(), false), 3, TimeUnit.SECONDS);
        PacketDistributor.sendToServer(new NpcProfileRequestPayload(npcId, profileRequestId));
        requestPending = true;
        profile.thenCompose(response -> provider.reply(promptBuilder.build(
                        settings.orElseThrow(),
                        name,
                        memory,
                        fact,
                        "Nobody spoke: this just happened to you. Say one short line about it, in your own words.",
                        response.result() == NpcProfileResultCode.SUCCESS ? response.profile() : NpcProfile.empty(),
                        importedLore,
                        currentPersona(),
                        false)))
                .orTimeout(30, TimeUnit.SECONDS)
                .whenComplete((reply, error) -> game.execute(() -> {
                    requestPending = false;
                    if (error != null || reply == null) {
                        // Not said now: told next time instead.
                        LOGGER.debug("Plastic Memories: she did not speak up: {}",
                                error == null ? "empty reply" : OpenAiCompatibleProvider.describeFailure(error));
                        speakingUp.keep(npcId, fact, now);
                        return;
                    }
                    ModelReplyParser.Reply parsed = ModelReplyParser.parse(reply);
                    String dialogue = parsed.dialogue();
                    if (dialogue.isBlank()) {
                        speakingUp.keep(npcId, fact, now);
                        return;
                    }
                    showLocal(Component.literal("[" + name + " -> You] ").append(dialogue));
                    try {
                        store.save(key, store.load(key).appendWorld(fact, dialogue, Optional.of(when)));
                    } catch (IOException exception) {
                        LOGGER.warn("Plastic Memories: what she said could not be kept in her memory", exception);
                    }
                    if (recording != null && recording.active()) {
                        try {
                            recording.record(name, fact, dialogue, "MOMENT", false, Optional.empty(),
                                    parsed.gesture().map(ReplyGesture::tag), parsed.tags(), Optional.empty());
                        } catch (IOException exception) {
                            LOGGER.warn("Plastic Memories: a moment could not be recorded", exception);
                        }
                    }
                }));
    }

    /** What happened, as her reply is told it: "you" is her (ADR 031). */
    private static String momentFact(NpcMomentPayload moment) {
        String item = ClientItemNames.name(moment.item().toString()).orElse(moment.item().getPath().replace('_', ' '))
                .toLowerCase(java.util.Locale.ROOT);
        return switch (moment.kind()) {
            case ATE_RAW_STARVING -> "You were starving, with nothing else to eat, so you ate " + item + " as it was.";
            case UNKNOWN -> "";
        };
    }

    /** What to call the thing hunting them, in the player's own language. */
    private static String threatName(net.minecraft.resources.ResourceLocation attacker) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(attacker)
                .map(type -> type.getDescription().getString())
                .orElse("monster");
    }

    /** Reports what the decision engine has to work with, so a bad install is visible in game. */
    public int showDecisionStatus() {
        DecisionModelFiles files = new DecisionModelFiles(configDirectory().resolve("decision-model"));
        List<String> missingLibraries = files.natives().missing();
        showLocal(Component.literal("[Plastic Memories] Decision model:"));
        showLocal(Component.literal("  runtime: "
                + (DecisionModelFiles.runtimeAvailable() ? "loaded" : "missing from the mod jar")));
        showLocal(Component.literal("  model: " + (files.installed() ? "installed" : "not installed")
                + " in " + relativeToGame(files.model().getParent())));
        showLocal(Component.literal("  binaries: " + (missingLibraries.isEmpty()
                ? "installed"
                : "missing " + String.join(", ", missingLibraries))));
        // Last, because the model may still be loading: this line arrives when it is ready.
        decisions().thenAccept(engine -> tellPlayer("Engine in use: " + engine.describe()));
        return 1;
    }

    /**
     * Runs one message through whichever engine is live and shows what it read. The NPC's state is
     * left neutral, so this says what was understood rather than whether anyone would agree to it.
     */
    public int showDecisionFor(String message) {
        NpcState neutral = new NpcState(
                "villager", 0, NpcMood.CONTENT, 100, Optional.empty(), NpcDisposition.NEUTRAL, false);
        decisions().thenCompose(engine -> {
            // Timed from here, not from the command: the first call also opens the model, and a
            // one-second load time is not what this is meant to report.
            long started = System.nanoTime();
            String name = engine.describe();
            return engine.decide(new DecisionRequest(
                            neutral, message, DecisionOptions.offer(SkillId.implemented())))
                    .orTimeout(10, TimeUnit.SECONDS)
                    .thenAccept(result -> tellPlayer(String.format(
                            "%s: %s in %d ms, tone %s.",
                            name,
                            read(result.intent()),
                            (System.nanoTime() - started) / 1_000_000,
                            result.tone().choice().name().toLowerCase(java.util.Locale.ROOT))));
        }).exceptionally(failure -> {
            tellPlayer("The decision engine failed: " + failure.getClass().getSimpleName());
            return null;
        });
        return 1;
    }

    public int leave() {
        if (conversation.target().isEmpty()) {
            showLocal(Component.literal("[Plastic Memories] No private conversation is active."));
            return 0;
        }
        currentLorebookBindingKey().ifPresent(key -> {
            if (lorebookContextLoader != null) {
                lorebookContextLoader.clear(key);
            }
        });
        conversation.leave();
        showLocal(Component.literal("[Plastic Memories] Private conversation ended. Messages will use server chat."));
        return 1;
    }

    public int showHelp() {
        showLocal(Component.literal("[Plastic Memories] Commands:"));
        showLocal(Component.literal("/plasticmemories \"<NPC name>\" - start a private conversation"));
        showLocal(Component.literal("/plasticmemories leave - return to server chat"));
        showLocal(Component.literal("(beyond " + (int) Earshot.RANGE + " blocks she can't hear you; walk back and talk)"));
        showLocal(Component.literal("/plasticmemories cook - directly request the selected NPC's COOK skill"));
        showLocal(Component.literal("/plasticmemories food - ask the selected NPC to fetch you food"));
        showLocal(Component.literal("/plasticmemories stop - stop what the selected NPC is doing for you"));
        showLocal(Component.literal(
                "/plasticmemories do <skill> [words] - ask the selected NPC for a skill directly; "
                        + "words name the place for show_me"));
        showLocal(Component.literal("/plasticmemories character - view or edit the selected NPC's shared profile"));
        showLocal(Component.literal("/plasticmemories provider - configure the AI provider"));
        showLocal(Component.literal("/plasticmemories voice - speak to her: push to talk or voice detection"));
        showLocal(Component.literal("/plasticmemories status - show private conversation status"));
        showLocal(Component.literal("/plasticmemories memory status|clear - manage private memory"));
        showLocal(Component.literal("/plasticmemories lorebook - open the client-only lorebook library and inbox."));
        showLocal(Component.literal(
                "/plasticmemories decision [message] - show the decision engine, or what it reads in a message"));
        showLocal(Component.literal("/plasticmemories persona - manage your personas; persona next - switch to the next one"));
        showLocal(Component.literal("/plasticmemories debug - show or hide what the NPC is doing and thinking, in chat"));
        showLocal(Component.literal("/plasticmemories record - save your conversations on this computer, for training"));
        showLocal(Component.literal("/plasticmemories appearance - change how the selected NPC looks"));
        return 1;
    }

    public int showStatus() {
        String targetName = conversation.target().map(ConversationTarget::name).orElse("none");
        boolean providerConfigured = providerSettingsStore().load().isPresent();
        int rememberedTurns = currentMemoryKey()
                .map(key -> memoryStore().load(key).turns().size())
                .orElse(0);
        showLocal(Component.literal("[Plastic Memories] " + dev.lohrel.plasticmemories.BuildInfo.current().describe()));
        showLocal(Component.literal("[Plastic Memories] NPC: " + targetName
                + " | persona: " + currentPersona().name()
                + " | provider: " + (providerConfigured ? "configured" : "not configured")
                + " | remembered turns: " + rememberedTurns
                + " | request pending: " + requestPending));
        return 1;
    }

    public int requestCook() {
        return requestDirectly(SkillId.COOK, "cooking");
    }

    /** Fetching food, as opposed to cooking it: the two are separate skills. */
    public int requestFood() {
        return requestDirectly(SkillId.GIVE_FOOD, "food");
    }

    private int requestDirectly(SkillId skill, String what) {
        var target = conversation.target();
        if (target.isEmpty()) {
            showLocal(Component.literal("[Plastic Memories] Select an NPC before requesting " + what + "."));
            return 0;
        }
        sendSkillRequest(target.orElseThrow().npcId(), skill, "", true);
        return 1;
    }

    public int toggleDeveloperMode() {
        showLocal(Component.literal(DeveloperMode.toggle()
                ? "[Plastic Memories] Developer messages on: skills and thinking are shown in chat."
                : "[Plastic Memories] Developer messages off."));
        return 1;
    }

    /**
     * Turns the player's own recording of their conversations on or off (ADR 024): replies to train
     * the decision models on, kept on this computer only.
     */
    public int toggleRecording() {
        if (recording == null) {
            recording = new SessionRecording(configDirectory().resolve("recordings"));
        }
        if (recording.active()) {
            recording.stop();
            showLocal(Component.literal("[Plastic Memories] Recording off."));
            return 1;
        }
        Path file;
        try {
            file = recording.start(Instant.now());
        } catch (IOException exception) {
            showLocal(Component.literal("[Plastic Memories] Recording could not start: the recordings folder "
                    + "cannot be written to."));
            return 0;
        }
        showLocal(Component.literal("[Plastic Memories] Recording on: what you and the NPCs say is saved to "
                + Minecraft.getInstance().gameDirectory.toPath().relativize(file)
                + " on this computer until you turn it off or close the game. Nothing is sent anywhere."));
        return 1;
    }

    private void recordExchange(String npc, String message, String dialogue, DecisionResult decision,
                                Optional<SkillChoice.Chosen> chosen, ModelReplyParser.Reply reply,
                                Optional<SkillId> started, Optional<ServerAnswer> server, boolean tell) {
        if (recording == null || !recording.active()) {
            return;
        }
        SkillId skill = decision.intent().choice();
        String decided = skill != SkillId.NONE ? skill.name() : decision.beyond() ? "BEYOND" : "NONE";
        try {
            recording.record(npc, message, dialogue, decided, decision.disputed(), chosen.map(SkillChoice.Chosen::label),
                    reply.gesture().map(ReplyGesture::tag), reply.tags(), started.map(SkillId::name),
                    server.map(answer -> answer.kind().name()), server.map(ServerAnswer::reason).orElse(""));
        } catch (IOException exception) {
            if (tell) {
                showLocal(Component.literal("[Plastic Memories] This exchange could not be recorded."));
            }
        }
    }

    /** Stops whatever the selected NPC is doing for this player, without going through the engine. */
    public int requestStop() {
        return requestDirectly(SkillId.STOP, "anything");
    }

    /**
     * Any skill by name, without going through the engine, for trying a behaviour on its own. The
     * server still checks everything it would check for a skill the engine chose.
     */
    public int requestSkill(String name) {
        return requestSkill(name, "");
    }

    /** @param words what the player would have said, for the skills that take an argument from it */
    public int requestSkill(String name, String words) {
        SkillId skill;
        try {
            skill = SkillId.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            skill = null;
        }
        if (skill == null || !SkillId.implemented().contains(skill)) {
            showLocal(Component.literal("[Plastic Memories] Unknown skill: " + name));
            return 0;
        }
        var target = conversation.target();
        if (target.isEmpty()) {
            showLocal(Component.literal("[Plastic Memories] Select an NPC before requesting "
                    + skill.name().toLowerCase(Locale.ROOT) + "."));
            return 0;
        }
        UUID npcId = target.orElseThrow().npcId();
        if (!words.isBlank() && (skill == SkillId.GIVE_FOOD || skill == SkillId.FETCH_ITEM)) {
            // Which item is read from what she knows, so what she knows is asked for first (ADR 025).
            SkillId fetch = skill;
            long stateRequestId = nextRequestId.getAndIncrement();
            stateInbox.expect(npcId, stateRequestId)
                    .completeOnTimeout(NpcSnapshot.unknown(), 3, TimeUnit.SECONDS)
                    .thenAcceptAsync(snapshot -> {
                        if (fetch == SkillId.FETCH_ITEM && unknown(snapshot.home())) {
                            showLocal(Component.literal("[Plastic Memories] The NPC did not say what her home holds; try again."));
                            return;
                        }
                        String detail = ItemOrders.read(fetch, words, snapshot.home(), ClientItemCatalogue.snapshot())
                                .map(Fetching::detail).orElse("");
                        if (fetch == SkillId.FETCH_ITEM && detail.isEmpty()) {
                            showLocal(Component.literal("[Plastic Memories] Name the item to fetch, as the game calls it."));
                            return;
                        }
                        sendSkillRequest(npcId, fetch, detail, true);
                    }, Minecraft.getInstance())
                    .exceptionally(error -> {
                        LOGGER.warn("Plastic Memories: the fetch request could not be sent", error);
                        return null;
                    });
            PacketDistributor.sendToServer(new NpcStateRequestPayload(npcId, stateRequestId));
            return 1;
        }
        sendSkillRequest(npcId, skill, detailFor(skill, words), true);
        return 1;
    }

    public int openCharacterProfile() {
        var target = conversation.target();
        if (target.isEmpty()) {
            showLocal(Component.literal("[Plastic Memories] Select an NPC before opening its character profile."));
            return 0;
        }
        var selected = target.orElseThrow();
        long requestId = nextRequestId.getAndIncrement();
        var response = profileInbox.expect(selected.npcId(), requestId).orTimeout(3, TimeUnit.SECONDS);
        PacketDistributor.sendToServer(new NpcProfileRequestPayload(selected.npcId(), requestId));
        response.whenComplete((profileResponse, error) -> Minecraft.getInstance().execute(() -> {
            boolean targetStillActive = conversation.target()
                    .map(active -> active.npcId().equals(selected.npcId()))
                    .orElse(false);
            if (!targetStillActive) {
                return;
            }
            if (error != null) {
                showLocal(Component.literal("[Plastic Memories] Character profile request failed."));
                return;
            }
            if (profileResponse.result() != NpcProfileResultCode.SUCCESS) {
                showLocal(Component.literal("[Plastic Memories] " + profileResultMessage(profileResponse.result())));
                return;
            }
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.setScreen(new NpcProfileScreen(
                    minecraft.screen,
                    selected.name(),
                    profileResponse.profile(),
                    profileResponse.canEdit(),
                    (screen, profile) -> updateCharacterProfile(selected.npcId(), screen, profile),
                    currentLorebookBindingKey().map(key -> profileScreen ->
                            new CardEditorScreen(profileScreen, characterCards(), key, selected.name()))));
        }));
        return 1;
    }

    /** Opens the appearance editor (ADR 017) for the NPC in conversation, if it is one of ours. */
    public int openAppearance() {
        var target = conversation.target();
        Minecraft minecraft = Minecraft.getInstance();
        if (target.isEmpty() || minecraft.level == null) {
            showLocal(Component.literal("[Plastic Memories] Select an NPC before changing how it looks."));
            return 0;
        }
        var selected = target.orElseThrow();
        if (!(findEntity(minecraft, selected.npcId()) instanceof PlasticNpc)) {
            showLocal(Component.literal("[Plastic Memories] Only our own NPCs can be dressed; MCA villagers look as MCA made them."));
            return 0;
        }
        long requestId = nextRequestId.getAndIncrement();
        var response = PendingNpcRequests.APPEARANCES.expect(selected.npcId(), requestId).orTimeout(3, TimeUnit.SECONDS);
        PacketDistributor.sendToServer(new NpcAppearanceRequestPayload(selected.npcId(), requestId));
        response.whenComplete((answer, error) -> minecraft.execute(() -> {
            if (error != null || answer.result() != NpcProfileResultCode.SUCCESS) {
                showLocal(Component.literal("[Plastic Memories] "
                        + (error != null ? "The appearance request failed."
                        : "Cannot open the appearance: " + appearanceResultMessage(answer.result()))));
                return;
            }
            if (!(findEntity(minecraft, selected.npcId()) instanceof PlasticNpc npc)) {
                showLocal(Component.literal("[Plastic Memories] The NPC is no longer nearby."));
                return;
            }
            minecraft.setScreen(new NpcWardrobeScreen(minecraft.screen, npc, answer.appearance(), answer.canEdit(),
                    ClientWardrobe.get(),
                    (look, name) -> queuedSave(selected.npcId(), look, name),
                    this::updateOthers));
        }));
        return 1;
    }

    /** Every appearance save, one after another a second apart: the server takes one a second from each player. */
    private CompletableFuture<Void> appearanceQueue = CompletableFuture.completedFuture(null);

    /** The wardrobe's Save: queued behind any other save, so it never collides with one. */
    private CompletableFuture<NpcWardrobeScreen.SaveOutcome> queuedSave(UUID npcId, NpcAppearance look, String name) {
        return enqueue(() -> saveWithRetry(npcId, look, name, 3));
    }

    /** Runs the save when the queue gets to it; whatever happens in it, the queue goes on. */
    private CompletableFuture<NpcWardrobeScreen.SaveOutcome> enqueue(
            java.util.function.Supplier<CompletableFuture<NpcWardrobeScreen.SaveOutcome>> job) {
        CompletableFuture<NpcWardrobeScreen.SaveOutcome> outcome = new CompletableFuture<>();
        appearanceQueue = appearanceQueue.thenCompose(ignored -> {
            CompletableFuture<NpcWardrobeScreen.SaveOutcome> running;
            try {
                running = job.get();
            } catch (RuntimeException failure) {
                running = CompletableFuture.failedFuture(failure);
            }
            return running.handle((result, failure) -> {
                outcome.complete(failure == null ? result : new NpcWardrobeScreen.SaveOutcome(
                        NpcWardrobeScreen.SaveOutcome.Result.FAILED, "Not saved: something went wrong, try again."));
                return null;
            }).thenCompose(ignored2 -> pause(1100));
        });
        return outcome;
    }

    /** "Too fast" (a lagging server counts seconds in its own ticks) is tried again, a little later. */
    private CompletableFuture<NpcWardrobeScreen.SaveOutcome> saveWithRetry(UUID npcId, NpcAppearance look, String name,
                                                                         int tries) {
        return saveAppearance(npcId, look, name).thenCompose(outcome ->
                outcome.result() == NpcWardrobeScreen.SaveOutcome.Result.TOO_FAST && tries > 1
                        ? pause(1500).thenCompose(ignored -> saveWithRetry(npcId, look, name, tries - 1))
                        : CompletableFuture.completedFuture(outcome));
    }

    /** Completes on the game thread after the delay. */
    private static CompletableFuture<Void> pause(long millis) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        CompletableFuture.delayedExecutor(millis, TimeUnit.MILLISECONDS)
                .execute(() -> Minecraft.getInstance().execute(() -> done.complete(null)));
        return done;
    }

    /**
     * Puts a redrawn item's new picture on these NPCs (ADR 032 §6), each saved in turn through the queue,
     * and says in chat how it went. An NPC gone from sight is skipped; the server decides who may dress whom.
     */
    private void updateOthers(List<UUID> npcs, String from, String to, String itemName) {
        List<CompletableFuture<NpcWardrobeScreen.SaveOutcome>> outcomes = new ArrayList<>();
        for (UUID npcId : npcs) {
            outcomes.add(enqueue(() -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft.level == null || !(findEntity(minecraft, npcId) instanceof PlasticNpc npc)) {
                    return CompletableFuture.completedFuture(null);
                }
                NpcAppearance look = npc.appearance().replaceParts(part -> part.equals(from) ? to : part);
                return saveWithRetry(npcId, look, "", 3);
            }));
        }
        CompletableFuture.allOf(outcomes.toArray(CompletableFuture[]::new)).thenRun(() -> Minecraft.getInstance()
                .execute(() -> showLocal(Component.literal(updateSummary(itemName, outcomes.stream()
                        .map(CompletableFuture::join).toList())))));
    }

    /** One chat line: how many were updated, refused as not this player's to dress, or failed (and why). */
    private static String updateSummary(String itemName, List<NpcWardrobeScreen.SaveOutcome> outcomes) {
        long saved = outcomes.stream().filter(outcome -> outcome != null && outcome.saved()).count();
        long refused = outcomes.stream().filter(outcome -> outcome != null
                && outcome.result() == NpcWardrobeScreen.SaveOutcome.Result.NOT_ALLOWED).count();
        List<NpcWardrobeScreen.SaveOutcome> failed = outcomes.stream().filter(outcome -> outcome != null
                && !outcome.saved() && outcome.result() != NpcWardrobeScreen.SaveOutcome.Result.NOT_ALLOWED).toList();
        StringBuilder line = new StringBuilder("[Plastic Memories] \"" + itemName + "\" updated on " + saved + " NPC"
                + (saved == 1 ? "" : "s"));
        if (refused > 0) {
            line.append("; ").append(refused).append(" not yours to dress");
        }
        if (!failed.isEmpty()) {
            line.append("; ").append(failed.size()).append(" not saved (").append(failed.getFirst().message()).append(")");
        }
        return line.append('.').toString();
    }

    /**
     * Sends the look; the future says, for the editor's status line, how it went. Drawn parts the look
     * uses go first, one at a time, so the server has them all when the look arrives (ADR 018).
     */
    private CompletableFuture<NpcWardrobeScreen.SaveOutcome> saveAppearance(UUID npcId, NpcAppearance look,
                                                                              String name) {
        CompletableFuture<String> uploads = CompletableFuture.completedFuture(null);
        for (String part : AppearanceParts.drawn(look)) {
            uploads = uploads.thenCompose(failed -> failed != null
                    ? CompletableFuture.completedFuture(failed) : uploadPart(npcId, part));
        }
        return uploads.thenCompose(failed -> failed != null
                ? CompletableFuture.completedFuture(new NpcWardrobeScreen.SaveOutcome(
                        NpcWardrobeScreen.SaveOutcome.Result.FAILED, failed))
                : sendLook(npcId, look, name));
    }

    /** Null when the server has the part; otherwise what went wrong. A part not on this computer is left to the server. */
    private CompletableFuture<String> uploadPart(UUID npcId, String part) {
        var pixels = DrawnParts.local(part);
        if (pixels.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        long requestId = nextRequestId.getAndIncrement();
        CompletableFuture<String> outcome = new CompletableFuture<>();
        PendingNpcRequests.PART_UPLOADS.expect(npcId, requestId).orTimeout(5, TimeUnit.SECONDS)
                // On the game thread, as a timeout completes on another: the editor's status follows.
                .whenComplete((answer, error) -> Minecraft.getInstance().execute(() -> outcome.complete(
                        error != null ? "Not saved: no answer from the server."
                                : answer.result() == NpcProfileResultCode.SUCCESS ? null
                                : "Not saved: " + appearanceResultMessage(answer.result()))));
        PacketDistributor.sendToServer(new NpcPartUploadPayload(npcId, requestId, pixels.orElseThrow()));
        return outcome;
    }

    private CompletableFuture<NpcWardrobeScreen.SaveOutcome> sendLook(UUID npcId, NpcAppearance look, String name) {
        long requestId = nextRequestId.getAndIncrement();
        CompletableFuture<NpcWardrobeScreen.SaveOutcome> outcome = new CompletableFuture<>();
        PendingNpcRequests.APPEARANCES.expect(npcId, requestId).orTimeout(3, TimeUnit.SECONDS)
                .whenComplete((answer, error) -> Minecraft.getInstance().execute(() -> {
                    boolean saved = error == null && answer.result() == NpcProfileResultCode.SUCCESS;
                    if (saved) {
                        renameTarget(npcId, name);
                    }
                    NpcWardrobeScreen.SaveOutcome.Result result = error != null ? NpcWardrobeScreen.SaveOutcome.Result.FAILED
                            : saved ? NpcWardrobeScreen.SaveOutcome.Result.SAVED
                            : answer.result() == NpcProfileResultCode.PERMISSION_DENIED
                            ? NpcWardrobeScreen.SaveOutcome.Result.NOT_ALLOWED
                            : answer.result() == NpcProfileResultCode.RATE_LIMITED
                            ? NpcWardrobeScreen.SaveOutcome.Result.TOO_FAST : NpcWardrobeScreen.SaveOutcome.Result.FAILED;
                    outcome.complete(new NpcWardrobeScreen.SaveOutcome(result, error != null
                            ? "Not saved: no answer from the server."
                            : saved ? "Saved" : "Not saved: " + appearanceResultMessage(answer.result())));
                }));
        PacketDistributor.sendToServer(new NpcAppearanceUpdatePayload(npcId, requestId, look, name));
        return outcome;
    }

    /** A conversation with her carries on under her new name: in the chat and in what she is told. */
    private void renameTarget(UUID npcId, String name) {
        NpcNames.clean(name).ifPresent(renamed -> conversation.target()
                .filter(target -> target.npcId().equals(npcId))
                .ifPresent(target -> conversation.enter(new ConversationTarget(npcId, renamed))));
    }

    private static String appearanceResultMessage(NpcProfileResultCode result) {
        return switch (result) {
            case SUCCESS -> "saved.";
            case INVALID_REQUEST, REPLAYED -> "the request was malformed.";
            case INVALID_NPC -> "the NPC is no longer there.";
            case OUT_OF_RANGE -> "the NPC is too far away.";
            case PERMISSION_DENIED -> "only operators, the host, or whoever placed this NPC can change its look.";
            case RATE_LIMITED -> "too fast, try again in a moment.";
            case STORAGE_READ_ONLY -> "this look or the world's parts were made by a newer Plastic Memories version.";
            case PART_LIMIT -> "you (or this world) have reached the limit of drawn parts.";
            case MISSING_PART -> "a drawn part in this look is not on this computer or the server.";
        };
    }

    private static Entity findEntity(Minecraft minecraft, UUID id) {
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity.getUUID().equals(id)) {
                return entity;
            }
        }
        return null;
    }

    public int openProviderSettings() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(providerSettingsScreen(null));
        return 1;
    }

    /** The provider form, returning to {@code parent} when closed (the settings hub opens it too). */
    public net.minecraft.client.gui.screens.Screen providerSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
        return new ProviderSettingsScreen(parent, providerSettingsStore(), providerSettingsStore().load());
    }

    public int showMemoryStatus() {
        var key = currentMemoryKey();
        if (key.isEmpty()) {
            showLocal(Component.literal("[Plastic Memories] Select an NPC in a world first."));
            return 0;
        }
        int turns = memoryStore().load(key.orElseThrow()).turns().size();
        showLocal(Component.literal("[Plastic Memories] Stored private memory: " + turns + " conversation turns."));
        return 1;
    }

    public int clearMemory() {
        var key = currentMemoryKey();
        if (key.isEmpty()) {
            showLocal(Component.literal("[Plastic Memories] Select an NPC in a world first."));
            return 0;
        }
        try {
            ConversationMemoryKey memoryKey = key.orElseThrow();
            memoryStore().clear(memoryKey);
            if (lorebookContextLoader != null) {
                lorebookContextLoader.clear(new LocalLorebookBindingKey(
                        memoryKey.worldIdentity(), memoryKey.playerId(), memoryKey.npcId()));
            }
            showLocal(Component.literal("[Plastic Memories] Private memory for this NPC was cleared."));
            return 1;
        } catch (IOException exception) {
            showLocal(Component.literal("[Plastic Memories] Private memory could not be cleared."));
            return 0;
        }
    }

    public int openPersonas() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new PersonaScreen(minecraft.screen, personaStore(), currentLorebookBindingKey(),
                conversation.target().map(ConversationTarget::name)));
        return 1;
    }

    public int nextPersona() {
        try {
            var next = personaStore().cycleActive();
            if (next.isEmpty()) {
                showLocal(Component.literal("[Plastic Memories] No saved personas. Create one with /plasticmemories persona."));
                return 0;
            }
            String message = "[Plastic Memories] Persona: " + next.orElseThrow().name();
            // A lock on the current NPC still wins, so say so rather than letting the switch look broken.
            var locked = currentLorebookBindingKey().flatMap(personaStore()::lockedFor);
            if (locked.isPresent()) {
                message += " (" + conversation.target().map(ConversationTarget::name).orElse("this NPC")
                        + " still sees you as " + locked.orElseThrow().name() + ")";
            }
            showLocal(Component.literal(message));
            return 1;
        } catch (IOException exception) {
            showLocal(Component.literal("[Plastic Memories] Could not save the persona change."));
            return 0;
        }
    }

    /** The persona for the current NPC (its lock, else the active one), or the player's own name. */
    private PromptPersona currentPersona() {
        var persona = currentLorebookBindingKey().flatMap(personaStore()::personaFor).or(personaStore()::active);
        if (persona.isPresent()) {
            return new PromptPersona(persona.orElseThrow().name(), persona.orElseThrow().description());
        }
        var player = Minecraft.getInstance().player;
        return player == null ? PromptPersona.DEFAULT : new PromptPersona(player.getName().getString(), "");
    }

    private PersonaStore personaStore() {
        return new PersonaStore(configDirectory().resolve("personas.json"));
    }

    public int openLorebookLibrary() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new LorebookLibraryScreen(
                minecraft.screen, lorebookLibraryStore(), lorebookInbox(), currentLorebookBindingKey()));
        return 1;
    }

    private Optional<LocalLorebookBindingKey> currentLorebookBindingKey() {
        return currentMemoryKey().map(key -> new LocalLorebookBindingKey(
                key.worldIdentity(), key.playerId(), key.npcId()));
    }

    private ImportedPromptContext loadImportedLorebookContext(
            ConversationMemoryKey key, ConversationMemory memory, String currentMessage) {
        LocalLorebookBindingKey bindingKey = new LocalLorebookBindingKey(key.worldIdentity(), key.playerId(), key.npcId());
        return lorebookRequestContextLoader().load(bindingKey, memory, currentMessage);
    }

    private ClientLorebookLibraryStore lorebookLibraryStore() {
        if (lorebookLibrary == null) {
            Path path = configDirectory().resolve("lorebook-library");
            lorebookLibrary = new ClientLorebookLibraryStore(path);
        }
        return lorebookLibrary;
    }

    private ClientLorebookRequestContextLoader lorebookRequestContextLoader() {
        if (lorebookContextLoader == null) {
            lorebookContextLoader = new ClientLorebookRequestContextLoader(lorebookLibraryStore(), characterCards()::boundCard);
        }
        return lorebookContextLoader;
    }

    private CharacterCards characterCards() {
        if (characterCards == null) {
            characterCards = new CharacterCards(
                    new CharacterCardFolder(configDirectory().resolve(PlayerFolders.CHARACTER_CARDS)),
                    new CardBindingStore(configDirectory().resolve("card-bindings.json")));
        }
        return characterCards;
    }

    private ClientLorebookInbox lorebookInbox() {
        Path path = configDirectory().resolve(PlayerFolders.LOREBOOK_INBOX);
        return new ClientLorebookInbox(path);
    }

    private void updateCharacterProfile(java.util.UUID npcId, NpcProfileScreen screen, NpcProfile profile) {
        long requestId = nextRequestId.getAndIncrement();
        var response = profileInbox.expect(npcId, requestId).orTimeout(3, TimeUnit.SECONDS);
        PacketDistributor.sendToServer(new NpcProfileUpdatePayload(npcId, requestId, profile));
        response.whenComplete((profileResponse, error) -> Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().screen != screen) {
                return;
            }
            if (error == null) {
                screen.handleResponse(profileResponse);
            } else {
                screen.handleFailure();
            }
        }));
    }

    /** How the last task ended, if it did since she last spoke, as the opening of the direction; else empty. */
    private String sinceLastTurn(UUID npcId, SkillOutcomes.Where where) {
        String task = SkillAftermath.take(npcId)
                .map(later -> DecisionDirection.since(later.skill(),
                        SkillOutcomes.answer(later.skill(), later.result(), later.amount(), later.fetching(), where)))
                .filter(sentence -> !sentence.isEmpty())
                .map(sentence -> sentence + " ")
                .orElse("");
        // What happened that she has not spoken about yet (ADR 036 §2).
        String unsaid = String.join(" ", speakingUp.take(npcId, System.currentTimeMillis()));
        return task + (unsaid.isEmpty() ? "" : "Earlier, and not yet mentioned to the player: " + unsaid + " ");
    }

    /**
     * How long the reply waits for the server's first answer to a skill request. It usually comes in
     * a tick or two; past this, the reply claims nothing either way.
     */
    private static final int SKILL_ANSWER_SECONDS = 2;

    /** @param typed whether the player typed this as a command, and so is told how it went */
    private void sendSkillRequest(java.util.UUID npcId, SkillId skill, String detail, boolean typed) {
        long requestId = nextRequestId.getAndIncrement();
        if (typed) {
            DirectRequests.remember(requestId);
        }
        send(npcId, requestId, skill, detail, false, false);
    }

    private static String namespaceOf(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace();
    }

    static void showLocal(Component message) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui != null) {
            minecraft.gui.getChat().addMessage(message);
        }
    }

    private Optional<ConversationMemoryKey> currentMemoryKey() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || conversation.target().isEmpty()) {
            return Optional.empty();
        }
        Optional<String> worldIdentity = currentWorldIdentity(minecraft);
        return worldIdentity.map(identity -> new ConversationMemoryKey(
                identity,
                minecraft.player.getUUID(),
                conversation.target().orElseThrow().npcId()));
    }

    /**
     * Key that separates memories per world. Multiplayer uses the address as typed, so the same server
     * reached through a different address gets separate memories.
     */
    static Optional<String> currentWorldIdentity(Minecraft minecraft) {
        var localServer = minecraft.getSingleplayerServer();
        if (localServer != null) {
            Path worldPath = localServer.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            return Optional.of("singleplayer:" + worldPath);
        }
        var remoteServer = minecraft.getCurrentServer();
        if (remoteServer != null && remoteServer.ip != null && !remoteServer.ip.isBlank()) {
            return Optional.of("multiplayer:" + remoteServer.ip);
        }
        return Optional.empty();
    }

    private ConversationMemoryStore memoryStore() {
        Path path = configDirectory().resolve("private-memories");
        return new ConversationMemoryStore(path);
    }

    private ProviderSettingsStore providerSettingsStore() {
        Path path = configDirectory().resolve("provider.json");
        return new ProviderSettingsStore(path);
    }

    /** From the player to her body as this client sees it; empty when she isn't loaded here. */
    private static OptionalDouble distanceSquaredTo(UUID npcId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return OptionalDouble.empty();
        }
        Entity npc = findEntity(minecraft, npcId);
        return npc == null ? OptionalDouble.empty() : OptionalDouble.of(minecraft.player.distanceToSqr(npc));
    }

    /** config/plastic_memories/, where everything this client stores lives. */
    private static Path configDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(PlasticMemories.MOD_ID);
    }

    private static String profileResultMessage(NpcProfileResultCode result) {
        return switch (result) {
            case SUCCESS -> "Character profile loaded.";
            case INVALID_REQUEST -> "Character profile request was malformed.";
            case INVALID_NPC -> "The selected NPC is unavailable.";
            case OUT_OF_RANGE -> "The selected NPC is too far away.";
            case PERMISSION_DENIED -> "Only server operators or the LAN host can edit this profile.";
            case RATE_LIMITED -> "Wait before requesting the character profile again.";
            case REPLAYED -> "Duplicate character profile request rejected.";
            case STORAGE_READ_ONLY -> "Profiles are read-only: this world was saved by a newer Plastic Memories version.";
            case PART_LIMIT, MISSING_PART -> "Unexpected answer for a character profile.";
        };
    }

    private record ProviderContext(NpcSnapshot snapshot, NpcProfileResponse profileResponse) {
    }

    /** @param server what the server did with the skill request, when one was sent */
    private record DecidedTurn(ProviderContext context, DecisionResult decision, Optional<ServerAnswer> server,
                               Optional<SkillChoice.Chosen> chosen) {
    }

    /** A finished turn: what was decided, and the model's reply, or null when the NPC ignored the player. */
    private record Turn(DecidedTurn decided, String reply) {
        ProviderContext context() {
            return decided.context();
        }
    }
}
