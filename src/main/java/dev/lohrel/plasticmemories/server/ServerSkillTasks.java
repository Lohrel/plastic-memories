package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Holds the running skill task for each NPC (at most one) and ticks them every server tick. */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID)
public final class ServerSkillTasks {
    private static final Map<UUID, NpcTask> ACTIVE_TASKS = new HashMap<>();

    private ServerSkillTasks() {
    }

    public static boolean isBusy(UUID npcId) {
        return ACTIVE_TASKS.containsKey(npcId);
    }

    /**
     * Whether this NPC is only walking with this player. Following is company rather than work, so
     * being asked for anything else ends it instead of being refused.
     */
    public static boolean isFollowingFor(UUID npcId, UUID playerId) {
        return ACTIVE_TASKS.get(npcId) instanceof FollowTask following && following.belongsTo(playerId);
    }

    /** Runs whichever skill was asked for. The request has already been validated by the handler. */
    public static void start(ServerPlayer player, NpcHandle npc, SkillId skill, long requestId) {
        if (skill != SkillId.FOLLOW && isFollowingFor(npc.id(), player.getUUID())) {
            // Quietly: the message for whatever they were just asked to do says where they are going.
            ACTIVE_TASKS.remove(npc.id()).abortQuietly();
        }
        switch (skill) {
            case COOK -> begin(player, npc, skill, requestId, CookTask.start(player, npc, requestId));
            case GIVE_FOOD -> begin(player, npc, skill, requestId, GiveFoodTask.start(player, npc, requestId));
            case CHOP -> begin(player, npc, skill, requestId, ChopTask.start(player, npc, requestId));
            case FISH -> begin(player, npc, skill, requestId, FishTask.start(player, npc, requestId));
            case FOLLOW -> {
                ACTIVE_TASKS.put(npc.id(), FollowTask.start(player, npc, requestId));
                respond(player, npc, skill, requestId, SkillResultCode.STARTED);
            }
            case WAIT -> stopTask(player, npc, requestId);
            case WAVE, HUG, KISS, PUNCH_PLAYER, DANCE, SIT, SHOW_MOOD ->
                    begin(player, npc, skill, requestId, SocialTask.start(player, npc, skill, requestId));
            case FACE_PLAYER -> {
                NpcAttention.attend(npc, player, player.serverLevel().getGameTime());
                respond(player, npc, skill, requestId, SkillResultCode.SUCCESS);
            }
            default -> respond(player, npc, skill, requestId, SkillResultCode.UNSUPPORTED_SKILL);
        }
    }

    /** Every task that has to go somewhere starts the same way: it runs, or it says why not. */
    private static void begin(
            ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, TaskStartResult start) {
        if (!start.started()) {
            respond(player, npc, skill, requestId, start.failure());
            return;
        }
        ACTIVE_TASKS.put(npc.id(), start.task());
        respond(player, npc, skill, requestId, SkillResultCode.STARTED);
    }

    /**
     * "Wait here" stops whatever this player asked for, so it is also how a fetch is called off.
     * A task another player started is left alone, and an idle NPC is already doing what was asked.
     */
    private static void stopTask(ServerPlayer player, NpcHandle npc, long requestId) {
        NpcTask running = ACTIVE_TASKS.get(npc.id());
        if (running != null && !running.belongsTo(player.getUUID())) {
            // Someone else is having them do something: saying it worked would be a lie.
            respond(player, npc, SkillId.WAIT, requestId, SkillResultCode.NPC_BUSY);
            return;
        }
        if (running != null) {
            // cancel(), not abortQuietly(): a fetch called off half way still owes the player
            // the news that it ended, or their chest is lighter with nothing said about it.
            running.cancel();
            ACTIVE_TASKS.remove(npc.id());
        }
        respond(player, npc, SkillId.WAIT, requestId, SkillResultCode.SUCCESS);
    }

    private static void respond(
            ServerPlayer player, NpcHandle npc, SkillId skill, long requestId, SkillResultCode result) {
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, skill, result));
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        NpcAttention.tick(event.getServer().overworld().getGameTime());
        Iterator<Map.Entry<UUID, NpcTask>> iterator = ACTIVE_TASKS.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().tick()) {
                iterator.remove();
            }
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
    }

    @SubscribeEvent
    static void clear(ServerStoppingEvent event) {
        ACTIVE_TASKS.values().forEach(NpcTask::abortQuietly);
        ACTIVE_TASKS.clear();
        NpcAttention.clear();
        SkillServerPayloadHandler.reset();
        NpcStateServerPayloadHandler.reset();
        NpcProfileServerPayloadHandler.reset();
    }
}
