package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillRequestPayload;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.Place;
import dev.lohrel.plasticmemories.skill.SkillId;
import dev.lohrel.plasticmemories.skill.SkillReach;
import dev.lohrel.plasticmemories.skill.SkillRequestContext;
import dev.lohrel.plasticmemories.skill.SkillRequestDecision;
import dev.lohrel.plasticmemories.skill.SkillRequestGate;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server side of a skill request: validates everything, then starts the task. */
public final class SkillServerPayloadHandler {
    private static final SkillRequestGate REQUEST_GATE = new SkillRequestGate(40);
    // Flood guard only: the gate above does replay and cooldown checks with its own result codes.
    private static final PlayerRequestLimiter FLOOD_GUARD = new PlayerRequestLimiter(1);

    private SkillServerPayloadHandler() {
    }

    public static void handle(SkillRequestPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        long gameTick = player.serverLevel().getGameTime();
        // At most one packet per player per tick. Extras are dropped without a reply.
        if (!FLOOD_GUARD.allowPacket(player.getUUID(), gameTick)) {
            return;
        }
        if (payload.requestId() <= 0) {
            respond(player, payload, SkillResultCode.INVALID_REQUEST);
            return;
        }
        SkillId skill = parseSkill(payload.skillId());
        if (skill == null || !SkillId.implemented().contains(skill)) {
            respond(player, payload, SkillResultCode.UNSUPPORTED_SKILL);
            return;
        }
        if (!validDetail(skill, payload.detail())) {
            // Checked before anything else happens: a malformed request must not even end the task
            // it would have replaced.
            respond(player, payload, SkillResultCode.INVALID_REQUEST);
            return;
        }
        if (player.isSpectator()) {
            respond(player, payload, SkillResultCode.PERMISSION_DENIED);
            return;
        }

        Entity entity = player.serverLevel().getEntity(payload.npcId());
        Optional<NpcHandle> npc = ServerNpcs.usable(entity);
        if (npc.isPresent() && !npc.orElseThrow().canAssignSkill(player)) {
            respond(player, payload, SkillResultCode.PERMISSION_DENIED);
            return;
        }
        // A kiss needs more than a packet saying so. The client's engine already refuses to ask,
        // but the client is not what decides who an NPC is close to.
        if (npc.isPresent() && !skill.allowedAt(npc.orElseThrow().stateFor(player).relationship())) {
            respond(player, payload, SkillResultCode.RELATIONSHIP_TOO_LOW);
            return;
        }
        SkillRequestContext requestContext = new SkillRequestContext(
                // A missing entity is not "unsupported"; it fails the validNpc check as INVALID_NPC instead.
                entity == null || ServerNpcs.isSupported(entity),
                npc.isPresent(),
                ServerSkillTasks.isBusy(payload.npcId())
                        || npc.map(handle -> !handle.availableForSkill()).orElse(false),
                entity == null ? Double.POSITIVE_INFINITY : player.distanceToSqr(entity),
                takesOverWhenBusy(skill, payload.herOwn(), ServerSkillTasks.runsFor(payload.npcId(), player.getUUID())),
                skill == SkillId.STOP,
                SkillReach.of(skill));
        SkillRequestDecision decision = REQUEST_GATE.evaluate(
                player.getUUID(),
                payload.npcId(),
                payload.requestId(),
                gameTick,
                requestContext);
        if (decision != SkillRequestDecision.ACCEPTED) {
            respond(player, payload, resultFor(decision));
            return;
        }

        ServerSkillTasks.start(player, npc.orElseThrow(), skill, payload.requestId(), payload.detail(), payload.hurry());
    }

    /**
     * Busy for this player is not busy: what they ask next takes over (TaskHandover). What her own reply
     * started never does (ADR 031): the client's view of whether she is free can be seconds old.
     */
    static boolean takesOverWhenBusy(SkillId skill, boolean herOwn, boolean runsForThisPlayer) {
        return !herOwn && (skill.allowedWhileBusy() || runsForThisPlayer);
    }

    static void forgetPlayer(UUID playerId) {
        REQUEST_GATE.forgetPlayer(playerId);
        FLOOD_GUARD.forget(playerId);
    }

    static void reset() {
        REQUEST_GATE.clear();
        FLOOD_GUARD.clear();
    }

    /**
     * SHOW_ME takes a place this build knows by name; FETCH_ITEM an item that exists and a count, and
     * GIVE_FOOD a food and a count, or a count alone (ADR 025). Nothing else takes an argument.
     */
    static boolean validDetail(SkillId skill, String detail) {
        if (detail.isEmpty()) {
            return true;
        }
        return switch (skill) {
            case SHOW_ME -> Place.parse(detail).isPresent();
            case FETCH_ITEM -> BringOrder.item(detail).isPresent();
            // Only whether it parses: what is ready to eat is the world's question, asked when she starts.
            case GIVE_FOOD -> BringOrder.food(detail, FoodTransfer.MEAL).isPresent();
            default -> false;
        };
    }

    /** Unknown names are rejected, never guessed: the client may be any version, or hostile. */
    private static SkillId parseSkill(String name) {
        try {
            return SkillId.valueOf(name);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    private static SkillResultCode resultFor(SkillRequestDecision decision) {
        return switch (decision) {
            case ACCEPTED -> throw new IllegalArgumentException("Accepted has no failure result");
            case INVALID_NPC -> SkillResultCode.INVALID_NPC;
            case UNSUPPORTED_NPC -> SkillResultCode.UNSUPPORTED_NPC;
            case OUT_OF_RANGE -> SkillResultCode.OUT_OF_RANGE;
            case NPC_BUSY -> SkillResultCode.NPC_BUSY;
            case RATE_LIMITED -> SkillResultCode.RATE_LIMITED;
            case REPLAYED -> SkillResultCode.REPLAYED;
        };
    }

    private static void respond(ServerPlayer player, SkillRequestPayload request, SkillResultCode result) {
        SkillId skill = parseSkill(request.skillId());
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(
                request.npcId(), request.requestId(), skill == null ? SkillId.NONE : skill, result));
    }
}
