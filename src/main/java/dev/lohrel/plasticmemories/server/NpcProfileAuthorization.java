package dev.lohrel.plasticmemories.server;

/**
 * Who may change what about an NPC. Only operators, or the owner of a singleplayer/LAN world, may
 * edit shared profiles; dressing an NPC (ADR 017) is also open to whoever placed it.
 */
public final class NpcProfileAuthorization {
    private NpcProfileAuthorization() {
    }

    public static boolean canEdit(boolean operator, boolean singleplayerOwner) {
        return operator || singleplayerOwner;
    }

    public static boolean canDress(boolean operator, boolean singleplayerOwner, boolean placedIt) {
        return canEdit(operator, singleplayerOwner) || placedIt;
    }
}
