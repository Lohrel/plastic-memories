package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.NpcStatePayload;
import dev.lohrel.plasticmemories.network.NpcStateRequestPayload;
import dev.lohrel.plasticmemories.npc.FoodAvailability;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.npc.NpcSnapshot;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillReach;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Answers "how is this NPC doing, and could it cook?" before each chat message (ADR 011). */
public final class NpcStateServerPayloadHandler {
    private static final PlayerRequestLimiter LIMITER = new PlayerRequestLimiter(20);

    private NpcStateServerPayloadHandler() {
    }

    public static void handle(NpcStateRequestPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        long gameTick = player.serverLevel().getGameTime();
        // Replayed or too frequent: answer with an unknown state rather than an error. The client
        // then decides with what it has, which is what it does when the server is slow anyway.
        if (LIMITER.admit(player.getUUID(), payload.requestId(), gameTick) != PlayerRequestLimiter.Admission.ACCEPTED) {
            respond(player, payload, NpcSnapshot.unknown());
            return;
        }

        Entity entity = player.serverLevel().getEntity(payload.npcId());
        Optional<NpcHandle> npc = ServerNpcs.usable(entity);
        boolean eligible = npc.isPresent()
                && !player.isSpectator()
                // As far as any request reaches: a follow asked from afar is decided on who she is.
                && player.distanceToSqr(entity) <= SkillReach.LONGEST * SkillReach.LONGEST
                && npc.orElseThrow().canAssignSkill(player);
        boolean busy = npc.isPresent() && (ServerSkillTasks.isBusy(payload.npcId())
                || !npc.orElseThrow().availableForSkill());
        List<FoodCandidate> candidates = npc
                .<List<FoodCandidate>>map(handle -> FoodTransfer.foodCandidates(handle.inventory()))
                .orElse(List.of());
        // Scanning containers is the expensive part, so only do it when the NPC carries no food.
        boolean nearbyContainerHasFood = eligible
                && !busy
                && FoodPlanner.selectSlot(candidates).isEmpty()
                && ContainerFoodSearch.hasNearbyFood(player.serverLevel(), npc.orElseThrow(), player);
        FoodAvailability cook = FoodAvailabilityResolver.resolve(eligible, busy, candidates, nearbyContainerHasFood);
        NpcState state = npc.map(handle -> handle.stateFor(player))
                .orElseGet(() -> NpcSnapshot.unknown().state());
        respond(player, payload, NpcSnapshot.visibleTo(eligible, state, cook));
    }

    static void forgetPlayer(UUID playerId) {
        LIMITER.forget(playerId);
    }

    static void reset() {
        LIMITER.clear();
    }

    private static void respond(ServerPlayer player, NpcStateRequestPayload request, NpcSnapshot snapshot) {
        PacketDistributor.sendToPlayer(
                player, new NpcStatePayload(request.npcId(), request.requestId(), snapshot));
    }
}
