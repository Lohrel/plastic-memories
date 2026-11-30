package dev.lohrel.plasticmemories;

import dev.lohrel.plasticmemories.network.HomeOutlinesClientPayloadHandler;
import dev.lohrel.plasticmemories.network.HomeOutlinesPayload;
import dev.lohrel.plasticmemories.network.NpcAppearanceClientPayloadHandler;
import dev.lohrel.plasticmemories.network.NpcAppearanceRequestPayload;
import dev.lohrel.plasticmemories.network.NpcAppearanceSnapshotPayload;
import dev.lohrel.plasticmemories.network.NpcAppearanceUpdatePayload;
import dev.lohrel.plasticmemories.network.NpcDangerClientPayloadHandler;
import dev.lohrel.plasticmemories.network.NpcDangerPayload;
import dev.lohrel.plasticmemories.network.NpcMomentClientPayloadHandler;
import dev.lohrel.plasticmemories.network.NpcMomentPayload;
import dev.lohrel.plasticmemories.network.NpcExpressionRequestPayload;
import dev.lohrel.plasticmemories.network.NpcPartClientPayloadHandler;
import dev.lohrel.plasticmemories.network.NpcPartDataPayload;
import dev.lohrel.plasticmemories.network.NpcPartRequestPayload;
import dev.lohrel.plasticmemories.network.NpcPartUploadPayload;
import dev.lohrel.plasticmemories.network.NpcPartUploadResultPayload;
import dev.lohrel.plasticmemories.network.NpcProfileClientPayloadHandler;
import dev.lohrel.plasticmemories.network.NpcProfileRequestPayload;
import dev.lohrel.plasticmemories.network.NpcProfileSnapshotPayload;
import dev.lohrel.plasticmemories.network.NpcProfileUpdatePayload;
import dev.lohrel.plasticmemories.network.NpcStateClientPayloadHandler;
import dev.lohrel.plasticmemories.network.NpcStatePayload;
import dev.lohrel.plasticmemories.network.NpcStateRequestPayload;
import dev.lohrel.plasticmemories.network.SkillClientPayloadHandler;
import dev.lohrel.plasticmemories.network.SkillRequestPayload;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.server.NpcAppearanceServerPayloadHandler;
import dev.lohrel.plasticmemories.server.NpcExpressionServerPayloadHandler;
import dev.lohrel.plasticmemories.server.NpcPartServerPayloadHandler;
import dev.lohrel.plasticmemories.server.NpcProfileServerPayloadHandler;
import dev.lohrel.plasticmemories.server.NpcStateServerPayloadHandler;
import dev.lohrel.plasticmemories.server.SkillServerPayloadHandler;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Registers every packet with its handler. Lives at the root because it wires the network, client and server packages together. */
public final class PlasticMemoriesNetwork {
    // Bump whenever a payload or enum changes. Clients and servers with different versions refuse to connect.
    // 7: COOK went from fetching food to cooking it, GIVE_FOOD took over the fetching, and skill
    // results gained three new codes. An older client reading these would act on the wrong skill.
    // 11: drawn parts (ADR 018): part upload and fetch, two result codes, longer part names.
    // 12: expressions (ADR 019): a synced face on the NPC and the expression request.
    // 13: nineteen skills appended (recognised, not built yet): skill ids are sent by ordinal.
    // 15: NO_HOME and NOT_A_MEMBER result codes (ADR 021): she opens chests only in her home, for its people.
    // 16: the NPC state carries what she carries and her home holds (ADR 025), not whether she could cook.
    // 17: fetch orders (ADR 025): an item and a count in the skill detail, NO_ITEM, and a count in the result.
    // 18: containers by the server's rules (ADR 027 §2): CONTAINERS_PROTECTED and CONTAINERS_BLOCKED, her home
    //     AWAY in another world; NOT_A_MEMBER no longer sent.
    // 19: NO_TOOL (ADR 027 §1): she chops and fishes only with her own axe and rod.
    // 20: her food bar in the NPC state (ADR 027 §1): hungry, she says so and leaves hard work.
    // 21: KITCHEN_, STORAGE_ and BEDROOM_NOT_MARKED: her home lacks the area where a thing is kept.
    // 22: home outlines for a player holding the Home Deed, drawn by the client.
    // 23: why a fetch brings fewer than asked (Shortfall) in the skill result.
    // 25: herOwn on a skill request (ADR 031): what her own reply started never takes over a task.
    // 26: an outfit per occasion in a look (ADR 032): body, then each occasion's slots.
    // 27: a skill request says whether the player told her to hurry (ADR 033 §1).
    // 28: a skill result says what the clock made of a food request (MealFact, ADR 033 §3).
    // 29: a moment she speaks up about, told to her owner (NpcMomentPayload, ADR 036 §2).
    // 30: home outlines carry the shower spot (ADR 034 §3).
    private static final String PROTOCOL_VERSION = "30";

    private PlasticMemoriesNetwork() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(
                SkillRequestPayload.TYPE,
                SkillRequestPayload.STREAM_CODEC,
                SkillServerPayloadHandler::handle);
        registrar.playToClient(
                SkillResultPayload.TYPE,
                SkillResultPayload.STREAM_CODEC,
                SkillClientPayloadHandler::handle);
        registrar.playToClient(
                HomeOutlinesPayload.TYPE,
                HomeOutlinesPayload.STREAM_CODEC,
                HomeOutlinesClientPayloadHandler::handle);
        registrar.playToClient(
                NpcDangerPayload.TYPE,
                NpcDangerPayload.STREAM_CODEC,
                NpcDangerClientPayloadHandler::handle);
        registrar.playToClient(
                NpcMomentPayload.TYPE,
                NpcMomentPayload.STREAM_CODEC,
                NpcMomentClientPayloadHandler::handle);
        registrar.playToServer(
                NpcStateRequestPayload.TYPE,
                NpcStateRequestPayload.STREAM_CODEC,
                NpcStateServerPayloadHandler::handle);
        registrar.playToClient(
                NpcStatePayload.TYPE,
                NpcStatePayload.STREAM_CODEC,
                NpcStateClientPayloadHandler::handle);
        registrar.playToServer(
                NpcProfileRequestPayload.TYPE,
                NpcProfileRequestPayload.STREAM_CODEC,
                NpcProfileServerPayloadHandler::handleRequest);
        registrar.playToServer(
                NpcProfileUpdatePayload.TYPE,
                NpcProfileUpdatePayload.STREAM_CODEC,
                NpcProfileServerPayloadHandler::handleUpdate);
        registrar.playToClient(
                NpcProfileSnapshotPayload.TYPE,
                NpcProfileSnapshotPayload.STREAM_CODEC,
                NpcProfileClientPayloadHandler::handle);
        registrar.playToServer(
                NpcAppearanceRequestPayload.TYPE,
                NpcAppearanceRequestPayload.STREAM_CODEC,
                NpcAppearanceServerPayloadHandler::handleRequest);
        registrar.playToServer(
                NpcAppearanceUpdatePayload.TYPE,
                NpcAppearanceUpdatePayload.STREAM_CODEC,
                NpcAppearanceServerPayloadHandler::handleUpdate);
        registrar.playToClient(
                NpcAppearanceSnapshotPayload.TYPE,
                NpcAppearanceSnapshotPayload.STREAM_CODEC,
                NpcAppearanceClientPayloadHandler::handle);
        registrar.playToServer(
                NpcPartUploadPayload.TYPE,
                NpcPartUploadPayload.STREAM_CODEC,
                NpcPartServerPayloadHandler::handleUpload);
        registrar.playToClient(
                NpcPartUploadResultPayload.TYPE,
                NpcPartUploadResultPayload.STREAM_CODEC,
                NpcPartClientPayloadHandler::handleUploadResult);
        registrar.playToServer(
                NpcPartRequestPayload.TYPE,
                NpcPartRequestPayload.STREAM_CODEC,
                NpcPartServerPayloadHandler::handleRequest);
        registrar.playToClient(
                NpcPartDataPayload.TYPE,
                NpcPartDataPayload.STREAM_CODEC,
                NpcPartClientPayloadHandler::handleData);
        registrar.playToServer(
                NpcExpressionRequestPayload.TYPE,
                NpcExpressionRequestPayload.STREAM_CODEC,
                NpcExpressionServerPayloadHandler::handle);
    }
}
