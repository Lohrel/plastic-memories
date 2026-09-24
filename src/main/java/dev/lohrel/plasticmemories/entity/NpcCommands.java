package dev.lohrel.plasticmemories.entity;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.server.NpcPartsSavedData;
import java.util.Comparator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Server commands for placing and setting up our NPCs, for operators (or the host of a single-player
 * or LAN world). Separate from the client's {@code /plasticmemories}, which never reaches the server.
 *
 * <pre>
 * /plasticnpc spawn "Name"            places an NPC where you stand, at home there
 * /plasticnpc home                    makes where you stand the nearest NPC's home
 * /plasticnpc relationship player N   sets how the nearest NPC feels about a player, -100 to 100
 * /plasticnpc parts                   how many drawn parts the world keeps (ADR 018)
 * /plasticnpc parts clear             removes every drawn part no NPC wears
 * </pre>
 */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID)
public final class NpcCommands {
    /** How far to look for "the nearest NPC". */
    private static final double NEAREST_RANGE = 16.0;

    private NpcCommands() {
    }

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("plasticnpc")
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("spawn")
                        .then(Commands.argument("name", StringArgumentType.string())
                                .executes(context -> spawn(context.getSource(),
                                        StringArgumentType.getString(context, "name")))))
                .then(Commands.literal("home")
                        .executes(context -> home(context.getSource())))
                .then(Commands.literal("parts")
                        .executes(context -> parts(context.getSource(), false))
                        .then(Commands.literal("clear")
                                .executes(context -> parts(context.getSource(), true))))
                .then(Commands.literal("relationship")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("value", IntegerArgumentType.integer(-100, 100))
                                        .executes(context -> relationship(context.getSource(),
                                                EntityArgument.getPlayer(context, "player"),
                                                IntegerArgumentType.getInteger(context, "value")))))));
    }

    private static int spawn(CommandSourceStack source, String name) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = player.serverLevel();
        PlasticNpc npc = NpcEntities.NPC.get().create(level);
        if (npc == null) {
            return 0;
        }
        npc.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0f);
        npc.setCustomName(Component.literal(name));
        npc.setOwner(player.getUUID());
        // Through NeoForge's hook, so other mods hear about the new NPC as they would any spawn.
        EventHooks.finalizeMobSpawn(npc, level, level.getCurrentDifficultyAt(npc.blockPosition()), MobSpawnType.COMMAND, null);
        level.addFreshEntity(npc);
        source.sendSuccess(() -> Component.literal("Placed " + name + ". Talk to them with /plasticmemories \"" + name + "\"."), true);
        return 1;
    }

    private static int parts(CommandSourceStack source, boolean clear) {
        NpcPartsSavedData saved = NpcPartsSavedData.get(source.getServer().overworld());
        if (clear) {
            int removed = saved.store().removeUnworn();
            saved.changed();
            source.sendSuccess(() -> Component.literal("Removed " + removed + " drawn part"
                    + (removed == 1 ? "" : "s") + " no NPC wears; " + saved.store().size() + " kept."), true);
            return removed;
        }
        source.sendSuccess(() -> Component.literal("This world keeps " + saved.store().size()
                + " drawn parts. /plasticnpc parts clear removes those no NPC wears."), false);
        return saved.store().size();
    }

    private static int home(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlasticNpc npc = nearest(player);
        if (npc == null) {
            source.sendFailure(Component.literal("No NPC of ours within " + (int) NEAREST_RANGE + " blocks."));
            return 0;
        }
        npc.setHome(player.blockPosition());
        source.sendSuccess(() -> Component.literal(npc.getName().getString() + " now lives here."), true);
        return 1;
    }

    private static int relationship(CommandSourceStack source, ServerPlayer target, int value)
            throws CommandSyntaxException {
        PlasticNpc npc = nearest(source.getPlayerOrException());
        if (npc == null) {
            source.sendFailure(Component.literal("No NPC of ours within " + (int) NEAREST_RANGE + " blocks."));
            return 0;
        }
        npc.relationships().change(target.getUUID(), value - npc.relationships().with(target.getUUID()));
        source.sendSuccess(() -> Component.literal(npc.getName().getString() + " now feels " + value
                + " towards " + target.getName().getString() + "."), true);
        return 1;
    }

    private static PlasticNpc nearest(ServerPlayer player) {
        return player.serverLevel().getEntitiesOfClass(PlasticNpc.class, player.getBoundingBox().inflate(NEAREST_RANGE))
                .stream()
                .min(Comparator.comparingDouble(npc -> npc.distanceToSqr(player)))
                .orElse(null);
    }
}
