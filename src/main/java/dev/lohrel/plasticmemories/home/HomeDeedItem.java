package dev.lohrel.plasticmemories.home;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.server.NpcAppearanceServerPayloadHandler;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * The home deed (ADR 021): marks a home and its areas with two corners each, assigns NPCs to it, and
 * adds players as members. The rules are in {@link HomeMarking}; this carries the deed's state in the
 * stack and does it on the server.
 *
 * <ul>
 *   <li>Right-click a block: a corner of what is being marked (the home, or one of its areas).</li>
 *   <li>Sneak and right-click the air: mark the next thing (home, kitchen, storage, bedroom, bathroom, shower).</li>
 *   <li>Marking the shower: one right-click on the bathroom's floor marks where she stands (ADR 034 §3);
 *   sneak and right-click it to clear it.</li>
 *   <li>Sneak and right-click inside an area, or its floor, wall or ceiling from inside: clear that area;
 *   outside every area, twice within ten seconds: delete the home. Anything else in between cancels it.</li>
 *   <li>A fresh deed clicked inside a home of one's own marks that home.</li>
 *   <li>Right-click an NPC: she lives here; sneak to let her go. Right-click a player: a member or not.</li>
 * </ul>
 */
public final class HomeDeedItem extends Item {
    private static final String READ_ONLY = "Homes cannot be changed: this world was saved by a newer version.";

    public HomeDeedItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = context.getItemInHand();
        HomeMarking.State state = read(stack);
        HomesSavedData homes = HomesSavedData.get(level);
        Optional<Home> bound = state.homeId().flatMap(homes::home);
        BlockPos pos = context.getClickedPos();
        HomeMarking.Result result = player.isShiftKeyDown() && bound.isPresent()
                ? HomeMarking.clearAt(state, pos, pos.relative(context.getClickedFace()), dimension(level),
                        player.getUUID(), operator(player), bound.get(), level.getGameTime())
                : HomeMarking.click(state, pos, pos.relative(context.getClickedFace()), dimension(level),
                        player.getUUID(), operator(player), bound, homes.all(),
                        UUID.randomUUID());
        apply(result, stack, homes, player);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            if (player.isShiftKeyDown()) {
                apply(HomeMarking.cycle(read(stack)), stack, HomesSavedData.get(serverLevel), serverPlayer);
            } else {
                write(stack, read(stack).settled());
                tell(serverPlayer, describe(read(stack), HomesSavedData.get(serverLevel)));
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        HomesSavedData homes = HomesSavedData.get(level);
        write(stack, read(stack).settled());
        Optional<Home> bound = read(stack).homeId().flatMap(homes::home);
        if (bound.isEmpty()) {
            tell(serverPlayer, "Mark a home with this deed first.");
            return InteractionResult.CONSUME;
        }
        Home home = bound.get();
        if (!HomeMarking.canManage(home, player.getUUID(), operator(serverPlayer))) {
            tell(serverPlayer, "Only the home's owner can do that.");
            return InteractionResult.CONSUME;
        }
        if (target instanceof PlasticNpc npc) {
            tell(serverPlayer, assign(serverPlayer, npc, home, level));
        } else if (target instanceof ServerPlayer other && !other.getUUID().equals(home.owner())) {
            boolean member = home.members().contains(other.getUUID());
            try {
                boolean saved = homes.put(member ? home.withoutMember(other.getUUID()) : home.withMember(other.getUUID()));
                tell(serverPlayer, !saved ? READ_ONLY : other.getName().getString()
                        + (member ? " no longer belongs to this home." : " now belongs to this home."));
            } catch (IllegalArgumentException refused) {
                tell(serverPlayer, refused.getMessage());
            }
        }
        return InteractionResult.CONSUME;
    }

    private static String assign(ServerPlayer player, PlasticNpc npc, Home home, ServerLevel level) {
        String name = npc.getName().getString();
        if (!NpcAppearanceServerPayloadHandler.canDress(player, npc)) {
            return "Only whoever placed " + name + ", or an operator, can give her a home.";
        }
        if (player.isShiftKeyDown()) {
            if (!npc.homeId().equals(Optional.of(home.id()))) {
                return name + " does not live here.";
            }
            npc.leaveHome();
            return name + " no longer lives here.";
        }
        if (!home.dimension().equals(dimension(level))) {
            return "This home is in another dimension.";
        }
        npc.moveInto(home);
        return name + " now lives here.";
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        HomeMarking.State state = read(stack);
        lines.add(Component.literal(state.homeId().isPresent() ? "Marks " + state.target().label() : "Marks a new home"));
        // The boxes drawn while it is held (HomeOutlineRenderer), and what each colour is.
        lines.add(Component.literal("Blue: the home (white while a new one is marked). Orange: kitchen. Yellow: "
                + "storage. Purple: bedroom. Cyan: bathroom."));
    }

    /** What the deed marks and its first corner, read once a frame by the client for its preview box. */
    public static HomeMarking.State state(ItemStack stack) {
        return read(stack);
    }

    /** The deed keeps its new state only when the home it describes was saved. */
    private static void apply(HomeMarking.Result result, ItemStack stack, HomesSavedData homes, ServerPlayer player) {
        if (result.deleted().isPresent() && homes.home(result.deleted().get()).isEmpty()) {
            write(stack, HomeMarking.State.EMPTY);
            tell(player, "That home was already gone.");
            return;
        }
        boolean saved = result.changed().map(homes::put).orElse(true)
                && result.deleted().map(homes::remove).orElse(true);
        if (saved) {
            write(stack, result.state());
        }
        tell(player, saved ? result.message() : READ_ONLY);
    }

    private static String describe(HomeMarking.State state, HomesSavedData homes) {
        Optional<Home> home = state.homeId().flatMap(homes::home);
        if (home.isEmpty()) {
            return "Right-click two opposite corners to mark a home.";
        }
        StringBuilder text = new StringBuilder("Marking " + state.target().label() + ". Areas:");
        for (HomeArea area : HomeArea.values()) {
            text.append(' ').append(area.name().toLowerCase(Locale.ROOT)).append(' ')
                    .append(home.get().boxes(area).size());
        }
        return text.append(". Sneak and right-click the air to mark something else.").toString();
    }

    private static void tell(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), true);
    }

    static boolean operator(ServerPlayer player) {
        return player.getServer().getPlayerList().isOp(player.getGameProfile());
    }

    private static String dimension(Level level) {
        return level.dimension().location().toString();
    }

    static HomeMarking.State read(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        Optional<UUID> home = tag.hasUUID("Home") ? Optional.of(tag.getUUID("Home")) : Optional.empty();
        HomeMarking.Target target;
        try {
            target = HomeMarking.Target.valueOf(tag.getString("Target"));
        } catch (IllegalArgumentException unknown) {
            target = HomeMarking.Target.HOME;
        }
        int[] corner = tag.getIntArray("Corner");
        Optional<BlockPos> pos = corner.length == 3 ? Optional.of(new BlockPos(corner[0], corner[1], corner[2])) : Optional.empty();
        Optional<String> cornerDimension = tag.contains("CornerDimension") ? Optional.of(tag.getString("CornerDimension")) : Optional.empty();
        return new HomeMarking.State(home, target, pos, cornerDimension, tag.getLong("ConfirmUntil"));
    }

    static void write(ItemStack stack, HomeMarking.State state) {
        CompoundTag tag = new CompoundTag();
        state.homeId().ifPresent(home -> tag.putUUID("Home", home));
        tag.putString("Target", state.target().name());
        state.corner().ifPresent(pos -> tag.put("Corner", new IntArrayTag(new int[] {pos.getX(), pos.getY(), pos.getZ()})));
        state.cornerDimension().ifPresent(dimension -> tag.putString("CornerDimension", dimension));
        if (state.confirmUntil() > 0) {
            tag.putLong("ConfirmUntil", state.confirmUntil());
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
