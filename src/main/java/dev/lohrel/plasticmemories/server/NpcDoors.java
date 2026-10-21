package dev.lohrel.plasticmemories.server;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Doors and gates as a player uses them (ADR 027 §1): a wooden door or a fence gate in her way she opens
 * with her hand, by her hands' right-click, so protection mods have their say; one she opened she closes
 * behind her. In the name of the player she works for; working for no one, of whoever placed her, whose
 * home she lives in; with no one, her own, which earns no advancements. An iron door no hand opens.
 */
public final class NpcDoors {
    private static final String OWN = "plastic_memories:hands:";

    private NpcDoors() {
    }

    /** One she could open or close by hand: wooden doors, fence gates and trapdoors, never iron. */
    public static boolean byHand(BlockState state) {
        return state.getBlock() instanceof DoorBlock door ? door.type().canOpenByHand()
                : state.getBlock() instanceof TrapDoorBlock trapdoor ? trapdoor.getType().canOpenByHand()
                : state.getBlock() instanceof FenceGateBlock;
    }

    public static boolean isOpen(BlockState state) {
        return state.getBlock() instanceof DoorBlock ? state.getValue(DoorBlock.OPEN)
                : state.getBlock() instanceof TrapDoorBlock ? state.getValue(TrapDoorBlock.OPEN)
                : state.getBlock() instanceof FenceGateBlock && state.getValue(FenceGateBlock.OPEN);
    }

    /**
     * In her way when on it: a door or gate she can open, and a trapdoor only as a hatch. One lying on a
     * floor she walks over shut, as a player does.
     */
    public static boolean inTheWay(LevelReader level, BlockPos pos, BlockState state, @Nullable LivingEntity body) {
        return state.getBlock() instanceof TrapDoorBlock ? hatch(level, pos, state, body) : byHand(state);
    }

    /**
     * A hatch: a shut trapdoor she can open over a ladder, which open is part of the ladder (the game's
     * rule: it faces the ladder's way), so she climbs through it.
     */
    public static boolean hatch(LevelReader level, BlockPos pos, BlockState state, @Nullable LivingEntity body) {
        return state.getBlock() instanceof TrapDoorBlock && byHand(state) && !state.getValue(TrapDoorBlock.OPEN)
                && state.setValue(TrapDoorBlock.OPEN, true).isLadder(level, pos, body);
    }

    /**
     * Opens or closes it, as a player's right-click does. True when it changed: false when it is not one
     * to work by hand, or the player whose name she acts in may not (a claim), or a mod refused.
     */
    public static boolean use(PlasticNpc body, BlockPos pos) {
        if (!(body.level() instanceof ServerLevel level) || !byHand(level.getBlockState(pos))) {
            return false;
        }
        BlockState before = level.getBlockState(pos);
        PlasticNpcHandle npc = new PlasticNpcHandle(body);
        Vec3 middle = Vec3.atCenterOf(pos);
        Name name = whose(level, body);
        NpcHands hands = NpcHands.lend(npc, name.profile(), name.own(), ItemStack.EMPTY, middle);
        try {
            // As the game asks before a player's right-click: spawn protection and the world's border.
            if (!level.mayInteract(hands.player(), pos)) {
                return false;
            }
            // A hatch is clicked on its underside from below and on its top from above, a door from her side.
            Direction facing = before.getBlock() instanceof TrapDoorBlock
                    ? body.getY() < pos.getY() ? Direction.DOWN : Direction.UP
                    : Direction.getNearest(body.getX() - middle.x, 0.0, body.getZ() - middle.z);
            hands.player().gameMode.useItemOn(hands.player(), level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    new BlockHitResult(middle, facing, pos, false));
        } finally {
            hands.giveBack(kept -> { });
        }
        BlockState after = level.getBlockState(pos);
        if (after != before) {
            body.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        return false;
    }

    /** The name her hands act in, and whether it is her own rather than a player's. */
    record Name(GameProfile profile, boolean own) {
    }

    /** Whose name her hands act in: the player she works for, else whoever placed her, else her own. */
    static Name whose(ServerLevel level, PlasticNpc body) {
        Optional<ServerPlayer> asker = ServerSkillTasks.askerOf(body.getUUID(), level.getServer());
        if (asker.isPresent()) {
            return new Name(new GameProfile(asker.get().getUUID(), asker.get().getGameProfile().getName()), false);
        }
        Optional<UUID> owner = body.owner();
        if (owner.isPresent()) {
            String name = level.getServer().getProfileCache() == null ? null
                    : level.getServer().getProfileCache().get(owner.get()).map(GameProfile::getName).orElse(null);
            return new Name(new GameProfile(owner.get(), name != null ? name : body.getName().getString()), false);
        }
        return new Name(ownProfile(body), true);
    }

    /** Her own, made from her id: nobody's, as no player has it. */
    static GameProfile ownProfile(PlasticNpc body) {
        String name = body.getName().getString();
        return new GameProfile(UUID.nameUUIDFromBytes((OWN + body.getUUID()).getBytes(StandardCharsets.UTF_8)),
                name.length() > 16 ? name.substring(0, 16) : name);
    }

}
