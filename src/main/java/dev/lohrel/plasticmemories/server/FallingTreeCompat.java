package dev.lohrel.plasticmemories.server;

import java.lang.reflect.Constructor;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Living alongside FallingTree (ADR 021). FallingTree fells a whole tree when a player breaks one log:
 * it listens to the break event, and so would take the NPC's first log as the player's and fell the
 * tree in their name, with their axe, the wood left on the ground. It ignores break events of its own
 * kind, the ones it raises to ask protection mods about each log it fells; asking in that kind lets
 * those mods have their say while FallingTree stays out of the NPC's work. Found by name, so the mod
 * runs the same without FallingTree installed; if a FallingTree version changes the event, her checks
 * fall back to ordinary break events and FallingTree may again fell the tree in the player's name.
 */
final class FallingTreeCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger(FallingTreeCompat.class);
    private static final String MOD_ID = "fallingtree";
    private static final String EVENT = "fr.rakambda.fallingtree.neoforge.event.FallingTreeBlockBreakEvent";
    /** Warned once: a tree is up to 256 checks, and one line says it. */
    private static final AtomicBoolean WARNED = new AtomicBoolean();

    private FallingTreeCompat() {
    }

    /** A break event FallingTree will leave alone, when FallingTree is installed; otherwise empty. */
    static Optional<BlockEvent.BreakEvent> breakEvent(Level level, BlockPos pos, BlockState state, Player player) {
        return Holder.CONSTRUCTOR.flatMap(constructor -> {
            try {
                return Optional.of(constructor.newInstance(level, pos, state, player));
            } catch (ReflectiveOperationException failure) {
                if (!WARNED.getAndSet(true)) {
                    LOGGER.warn("Plastic Memories: could not ask in FallingTree's terms ({}); FallingTree may "
                            + "fell trees in the player's name when an NPC chops.", failure.toString());
                }
                return Optional.empty();
            }
        });
    }

    /** Looked up once, the first time anything is felled: by then every mod is loaded. */
    private static final class Holder {
        private static final Optional<Constructor<? extends BlockEvent.BreakEvent>> CONSTRUCTOR = find();

        private static Optional<Constructor<? extends BlockEvent.BreakEvent>> find() {
            if (!ModList.get().isLoaded(MOD_ID)) {
                return Optional.empty();
            }
            try {
                return Optional.of(Class.forName(EVENT).asSubclass(BlockEvent.BreakEvent.class)
                        .getConstructor(Level.class, BlockPos.class, BlockState.class, Player.class));
            } catch (ReflectiveOperationException | ClassCastException | LinkageError changed) {
                // A FallingTree version that changed its event: felling still works; FallingTree may
                // then react to her first log as a player's.
                LOGGER.warn("Plastic Memories: FallingTree is installed but its break event was not found ({}); "
                        + "NPC wood-cutting may trigger it.", changed.toString());
                return Optional.empty();
            }
        }
    }
}
