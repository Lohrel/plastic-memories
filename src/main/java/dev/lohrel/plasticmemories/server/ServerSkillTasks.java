package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.network.MealFact;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.npc.NpcActivity;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.Place;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Holds the running skill task for each NPC (at most one) and ticks them every server tick. */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID)
public final class ServerSkillTasks {
    private static final Map<UUID, NpcTask> ACTIVE_TASKS = new HashMap<>();
    /** Which skill each running task is, for what she is doing (ADR 029); gone with the task itself. */
    private static final Map<NpcTask, SkillId> SKILL_OF = new WeakHashMap<>();
    /** The tasks the player said to hurry with (ADR 033 §1); gone with the task itself. */
    private static final Set<NpcTask> HURRIED = Collections.newSetFromMap(new WeakHashMap<>());

    static {
        NpcActivity.answeredBy(ServerSkillTasks::isBusy);
        NpcActivity.runningAnsweredBy(ServerSkillTasks::isRunning);
    }

    private ServerSkillTasks() {
    }

    public static boolean isBusy(UUID npcId) {
        return ACTIVE_TASKS.containsKey(npcId);
    }

    /** Whether her task has her run now (ADR 033 §1): with no task she walks. */
    static boolean isRunning(UUID npcId) {
        NpcTask task = ACTIVE_TASKS.get(npcId);
        return task != null && task.runs(HURRIED.contains(task));
    }

    /** The skill she is doing now, if any: her activity as the player's prompt tells it (ADR 029). */
    public static Optional<SkillId> activity(UUID npcId) {
        return Optional.ofNullable(ACTIVE_TASKS.get(npcId)).map(SKILL_OF::get);
    }

    /** What this NPC is doing now, if anything. */
    static NpcTask current(UUID npcId) {
        return ACTIVE_TASKS.get(npcId);
    }

    /** The player she is working for now, if online: whose name her hands act in (ADR 027 §1). */
    static Optional<ServerPlayer> askerOf(UUID npcId, MinecraftServer server) {
        NpcTask task = ACTIVE_TASKS.get(npcId);
        if (task == null) {
            return Optional.empty();
        }
        return server.getPlayerList().getPlayers().stream().filter(player -> task.belongsTo(player.getUUID())).findFirst();
    }

    /**
     * Whether what this NPC is doing, company or work, was asked for by this player: then what they
     * ask next takes its place (TaskHandover) instead of being refused as busy.
     */
    public static boolean runsFor(UUID npcId, UUID playerId) {
        NpcTask running = ACTIVE_TASKS.get(npcId);
        return running != null && running.belongsTo(playerId);
    }

    /** Runs whichever skill was asked for. The request has already been validated by the handler. */
    public static void start(ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, String detail) {
        start(player, npc, skill, requestId, detail, false);
    }

    /** @param hurry whether the player's line said to hurry (ADR 033 §1): she runs on her way. */
    public static void start(ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, String detail,
                             boolean hurry) {
        TaskHandover.Action action = TaskHandover.of(
                skill, running(npc.id(), player.getUUID()), npc.availableForSkill());
        switch (action) {
            case REFUSE -> respond(player, npc, skill, requestId, SkillResultCode.NPC_BUSY);
            case GLANCE -> {
                glance(player, npc, skill);
                respond(player, npc, skill, requestId, SkillResultCode.SUCCESS);
            }
            case CANCEL_FIRST -> {
                // cancel(), not abortQuietly(): "stop" and "wait here" end a task outright, and a fetch
                // called off half way owes the player the news that it ended. A task replaced by
                // another (REPLACE) ends quietly: the new one's answer is the news.
                ACTIVE_TASKS.remove(npc.id()).cancel();
                launch(player, npc, skill, requestId, detail, false, hurry);
            }
            case START -> launch(player, npc, skill, requestId, detail, false, hurry);
            case REPLACE -> launch(player, npc, skill, requestId, detail, true, hurry);
        }
    }

    /**
     * A meal with nothing named (ADR 033 §2.1, §2.2): she cooks two portions, one for each of them; if she
     * cannot cook, ready food for the player and for her, still eaten together. With neither, a request to
     * cook says why it could not, and one for food that there is none.
     */
    static TaskStartResult cookTogether(ServerPlayer player, NpcHandle npc, SkillId skill, long requestId) {
        TaskStartResult cooking = CookTask.start(player, npc, requestId, skill, true);
        if (cooking.started()) {
            return cooking;
        }
        // Why she could not cook goes with the ready food, for her to say (ADR 033 §3).
        TaskStartResult snacks = GiveFoodTask.snackTogether(player, npc, requestId, skill)
                .withMeal(new MealFact(MealFact.Note.NONE, Optional.of(cooking.failure())));
        return snacks.started() || skill != SkillId.COOK ? snacks : cooking;
    }

    /** Turns the NPC's head without taking it away from anything: to the player, or where they point. */
    private static void glance(ServerPlayer player, NpcHandle npc, SkillId skill) {
        long gameTime = player.serverLevel().getGameTime();
        if (skill == SkillId.LOOK_THERE) {
            NpcAttention.attend(npc, player, PlayerSight.of(player, npc.entity()), gameTime);
        } else {
            NpcAttention.attend(npc, player, gameTime);
        }
    }

    private static TaskHandover.Running running(UUID npcId, UUID playerId) {
        NpcTask task = ACTIVE_TASKS.get(npcId);
        if (task == null) {
            return TaskHandover.Running.NOTHING;
        }
        if (!task.belongsTo(playerId)) {
            return TaskHandover.Running.SOMEONE_ELSES;
        }
        return task.yields() ? TaskHandover.Running.COMPANY : TaskHandover.Running.WORK;
    }

    /**
     * Starts the new task. What it replaces is only dropped once it has started: asked for a bath
     * with no water nearby, an NPC that was following carries on following rather than quietly
     * stopping with nothing said about it.
     */
    private static void launch(
            ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, String detail, boolean replacing,
            boolean hurry) {
        if (skill == SkillId.STOP) {
            // Whatever there was to stop has been stopped.
            respond(player, npc, skill, requestId, SkillResultCode.SUCCESS);
            return;
        }
        TaskStartResult start = create(player, npc, skill, requestId, detail);
        if (!start.started()) {
            respond(player, npc, skill, requestId, start.failure());
            return;
        }
        if (replacing) {
            // Quietly: the message for the new task says where they are going. What the old one
            // carried stays with her (logs, food), and asking again brings it.
            ACTIVE_TASKS.remove(npc.id()).abortQuietly();
        }
        // Still in her bathwear (the bath called off): she changes back first (ADR 034 §1.7).
        NpcTask task = npc.inBathwear() && skill != SkillId.BATH ? new ChangeFirst(npc, start.task()) : start.task();
        ACTIVE_TASKS.put(npc.id(), task);
        SKILL_OF.put(task, skill);
        if (hurry) {
            HURRIED.add(task);
        }
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, skill,
                SkillResultCode.STARTED, start.amount(), start.shortfall(), start.meal()));
    }

    private static TaskStartResult create(
            ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, String detail) {
        // At lunch and dinner a food request is eaten together (ADR 033 §2.7); what the clock made of it is
        // told to her reply (§3).
        long dayTime = player.serverLevel().getDayTime();
        boolean fetchedIsFood = skill == SkillId.FETCH_ITEM
                && BringOrder.item(detail).map(order -> order.area() == HomeArea.KITCHEN).orElse(false);
        MealTimes.Plan plan = MealTimes.plan(skill, detail, MealTimes.at(dayTime), fetchedIsFood);
        TaskStartResult start = switch (plan) {
            case COOK_TOGETHER -> cookTogether(player, npc, skill, requestId);
            case BRING_AND_SHARE -> GiveFoodTask.bringAndShare(player, npc, requestId, skill, detail);
            case AS_ASKED -> createAsAsked(player, npc, skill, requestId, detail);
        };
        if (skill == SkillId.EAT && plan == MealTimes.Plan.AS_ASKED && start.started()) {
            // Asked to eat, she cooks or fetches for herself (ADR 036 §1.3): said, so she does not just "eat".
            MealFact.Note herself = start.task() instanceof CookTask ? MealFact.Note.HERSELF_COOKING
                    : start.task() instanceof GiveFoodTask ? MealFact.Note.HERSELF_FETCHING : MealFact.Note.NONE;
            return start.withMeal(MealFact.of(herself));
        }
        return start.withMeal(MealTimes.fact(plan, skill, detail, dayTime, start.task() instanceof CookTask,
                start.meal().notCooked()));
    }

    private static TaskStartResult createAsAsked(
            ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, String detail) {
        return switch (skill) {
            case COOK -> CookTask.start(player, npc, requestId);
            case GIVE_FOOD, FETCH_ITEM -> GiveFoodTask.fetch(player, npc, requestId, skill, detail);
            case SHARE_MEAL -> GiveFoodTask.start(player, npc, requestId, GiveFoodTask.Purpose.SHARE);
            case EAT -> EatTask.start(player, npc, requestId);
            case LOOK_THERE -> TaskStartResult.started(LookTask.start(player, npc, requestId));
            case PET_ANIMAL -> PetTask.start(player, npc, requestId);
            case SHOW_ME -> Place.parse(detail.isEmpty() ? Place.SQUARE.name() : detail)
                    .map(place -> GuideTask.start(player, npc, place, requestId))
                    .orElse(TaskStartResult.failed(SkillResultCode.INVALID_REQUEST));
            case CHOP -> ChopTask.start(player, npc, requestId);
            case FISH -> FishTask.start(player, npc, requestId);
            case BATH -> BathTask.start(player, npc, requestId);
            case FOLLOW -> TaskStartResult.started(FollowTask.start(player, npc, requestId));
            case WAIT -> TaskStartResult.started(WaitTask.start(player, npc, requestId));
            case WAVE, HUG, KISS, PUNCH_PLAYER, DANCE, SIT, SHOW_MOOD, FACE_PLAYER, WATCH_SKY ->
                    SocialTask.start(player, npc, skill, requestId);
            default -> TaskStartResult.failed(SkillResultCode.UNSUPPORTED_SKILL);
        };
    }

    private static void respond(
            ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, SkillResultCode result) {
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, skill, result));
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        NpcSeat.sweep();
        NpcAttention.tick(event.getServer().overworld().getGameTime());
        Iterator<Map.Entry<UUID, NpcTask>> iterator = ACTIVE_TASKS.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().tick()) {
                iterator.remove();
            }
        }
    }

    @SubscribeEvent
    static void entityJoined(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide()) {
            NpcSeat.joined(event.getEntity());
        }
    }

    @SubscribeEvent
    static void playerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID playerId = event.getEntity().getUUID();
        Iterator<Map.Entry<UUID, NpcTask>> iterator = ACTIVE_TASKS.entrySet().iterator();
        while (iterator.hasNext()) {
            NpcTask task = iterator.next().getValue();
            if (task.belongsTo(playerId)) {
                task.abortQuietly();
                iterator.remove();
            }
        }
        NpcAttention.forgetPlayer(playerId);
        SkillServerPayloadHandler.forgetPlayer(playerId);
        NpcStateServerPayloadHandler.forgetPlayer(playerId);
        NpcProfileServerPayloadHandler.forgetPlayer(playerId);
        NpcAppearanceServerPayloadHandler.forgetPlayer(playerId);
        NpcPartServerPayloadHandler.forgetPlayer(playerId);
        NpcExpressionServerPayloadHandler.forgetPlayer(playerId);
    }

    @SubscribeEvent
    static void clear(ServerStoppingEvent event) {
        ACTIVE_TASKS.values().forEach(NpcTask::abortQuietly);
        ACTIVE_TASKS.clear();
        NpcSeat.clear();
        NpcAttention.clear();
        SkillServerPayloadHandler.reset();
        NpcStateServerPayloadHandler.reset();
        NpcProfileServerPayloadHandler.reset();
        NpcAppearanceServerPayloadHandler.reset();
        NpcPartServerPayloadHandler.reset();
        NpcExpressionServerPayloadHandler.reset();
    }
}
