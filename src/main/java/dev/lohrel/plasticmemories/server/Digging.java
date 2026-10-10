package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * One block broken as a player breaks it (ADR 027 §1), a tick at a time: the game's dig time for her
 * hands with what she holds, cracks for everyone to see, the hits heard, and the break itself done by
 * her hands in the asking player's name, so the game and other mods treat it as a player's: protection,
 * FallingTree, drops, the tool's wear. Only within her reach and sight; stepping away starts it over.
 */
final class Digging {
    enum Step {
        DIGGING,
        /** Gone: broken by her, or by anyone or anything else meanwhile. */
        BROKEN,
        /** Not broken: refused (protection), or a block no hand breaks. */
        REFUSED,
        OUT_OF_REACH
    }

    /** A player's swing comes round about every six ticks while digging; a hit is heard every four. */
    private static final int SWING_TICKS = 6;
    private static final int HIT_SOUND_TICKS = 4;

    private final BlockPos block;
    private float progress;
    private int shown = -1;
    private int ticks;

    Digging(BlockPos block) {
        this.block = block.immutable();
    }

    BlockPos block() {
        return block;
    }

    /**
     * @param tool  what she digs with: the stack she holds (NpcHandle.hold), or empty for her bare hand
     * @param drops where what the break shakes loose goes, as it falls
     * @param kept  anything the break put straight into her hands' pack, now in hers
     */
    Step tick(NpcHandle npc, ServerPlayer asker, ItemStack tool, Consumer<ItemEntity> drops, Consumer<ItemStack> kept) {
        Mob body = npc.entity();
        ServerLevel level = (ServerLevel) body.level();
        BlockState state = level.getBlockState(block);
        if (state.isAir()) {
            stop(body);
            return Step.BROKEN;
        }
        if (!NpcReach.canWork(body, block)) {
            stop(body);
            return Step.OUT_OF_REACH;
        }
        body.getLookControl().setLookAt(Vec3.atCenterOf(block));
        if (ticks % SWING_TICKS == 0) {
            body.swing(InteractionHand.MAIN_HAND);
        }
        if (ticks % HIT_SOUND_TICKS == 0) {
            SoundType sound = state.getSoundType(level, block, body);
            level.playSound(null, block, sound.getHitSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0f) / 8.0f,
                    sound.getPitch() * 0.5f);
        }
        ticks++;
        NpcHands hands = NpcHands.lend(npc, asker, tool, Vec3.atCenterOf(block));
        try {
            float step = state.getDestroyProgress(hands.player(), level, block);
            if (step <= 0.0f) {
                stop(body);
                return Step.REFUSED;
            }
            progress += step;
            if (progress < 1.0f) {
                show(level, body);
                return Step.DIGGING;
            }
            stop(body);
            hands.player().collectDrops(drops);
            hands.player().gameMode.destroyBlock(block);
            return level.getBlockState(block) == state ? Step.REFUSED : Step.BROKEN;
        } finally {
            hands.giveBack(kept);
        }
    }

    /** The cracks, as a player's digging shows them to everyone else. */
    private void show(ServerLevel level, Mob body) {
        int stage = Math.min(9, (int) (progress * 10.0f));
        if (stage != shown) {
            shown = stage;
            level.destroyBlockProgress(body.getId(), block, stage);
        }
    }

    /** Stops digging, the cracks gone: a stopped dig starts over, as a player's does. */
    void stop(Mob body) {
        if (shown >= 0 && body.level() instanceof ServerLevel level) {
            level.destroyBlockProgress(body.getId(), block, -1);
        }
        shown = -1;
        progress = 0.0f;
        ticks = 0;
    }
}
