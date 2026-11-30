package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.UUID;

/**
 * A task asked for while she is still in her bathwear (the bath called off): she changes back where she
 * is, three seconds, before anything else (ADR 034 §1.7).
 */
final class ChangeFirst implements NpcTask {
    private final NpcHandle npc;
    private final NpcTask then;
    private boolean begun;

    ChangeFirst(NpcHandle npc, NpcTask then) {
        this.npc = npc;
        this.then = then;
    }

    /** What she does once changed: the task as asked. */
    NpcTask then() {
        return then;
    }

    @Override
    public boolean tick() {
        if (!begun) {
            begun = true;
            if (npc.inBathwear()) {
                npc.beginChange(false);
            }
        }
        if (npc.changing()) {
            return false;
        }
        return then.tick();
    }

    @Override
    public boolean belongsTo(UUID playerId) {
        return then.belongsTo(playerId);
    }

    @Override
    public void cancel() {
        then.cancel();
    }

    @Override
    public void abortQuietly() {
        then.abortQuietly();
    }

    @Override
    public boolean yields() {
        return then.yields();
    }

    @Override
    public boolean runs(boolean hurried) {
        return !npc.changing() && then.runs(hurried);
    }
}
