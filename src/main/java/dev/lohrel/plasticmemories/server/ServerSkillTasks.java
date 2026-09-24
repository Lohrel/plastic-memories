package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcActivity;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.Place;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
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

    static {
        NpcActivity.answeredBy(ServerSkillTasks::isBusy);
    }

    private ServerSkillTasks() {
    }

    public static boolean isBusy(UUID npcId) {
        return ACTIVE_TASKS.containsKey(npcId);
    }

    /**
     * Whether this NPC is only keeping this player company: following, waiting, a hug. Company is
     * not work, so being asked for anything else ends it instead of being refused.
     */
    public static boolean yieldsFor(UUID npcId, UUID playerId) {
        NpcTask running = ACTIVE_TASKS.get(npcId);
        return running != null && running.yields() && running.belongsTo(playerId);
    }

    /** Runs whichever skill was asked for. The request has already been validated by the handler. */
    public static void start(ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, String detail) {
        TaskHandover.Action action = TaskHandover.of(
                skill, running(npc.id(), player.getUUID()), npc.availableForSkill());
        switch (action) {
            case REFUSE -> respond(player, npc, skill, requestId, SkillResultCode.NPC_BUSY);
            case GLANCE -> {
                glance(player, npc, skill);
                respond(player, npc, skill, requestId, SkillResultCode.SUCCESS);
            }
            case CANCEL_FIRST -> {
                // cancel(), not abortQuietly(): a fetch called off half way still owes the player
                // the news that it ended, or their chest is lighter with nothing said about it.
                ACTIVE_TASKS.remove(npc.id()).cancel();
                launch(player, npc, skill, requestId, detail, false);
            }
            case START -> launch(player, npc, skill, requestId, detail, false);
            case REPLACE -> launch(player, npc, skill, requestId, detail, true);
        }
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
            ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, String detail, boolean replacing) {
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
            // Quietly: the message for the new task says where they are going.
            ACTIVE_TASKS.remove(npc.id()).abortQuietly();
        }
        ACTIVE_TASKS.put(npc.id(), start.task());
        respond(player, npc, skill, requestId, SkillResultCode.STARTED);
    }

    private static TaskStartResult create(
            ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, String detail) {
        return switch (skill) {
            case COOK -> CookTask.start(player, npc, requestId);
            case GIVE_FOOD -> GiveFoodTask.start(player, npc, requestId, GiveFoodTask.Purpose.DELIVER);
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
