package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.entity.NpcFishingHook;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side FISH skill: stand at the water and bring back whatever bites.
 *
 * <p>She fishes as a player fishes (ADR 027 §1): with her own rod she casts the game's own hook
 * (NpcFishingHook), held by her hands, waits for the bobber to dip, and reels in, so what bites, when,
 * and what comes up are the game's: Lure shortens the wait, Luck of the Sea and open water improve the
 * catch, rain helps, and other mods hear of it as of a player's catch. Each reel wears the rod as a
 * player's. The catch flies to her; she picks it up and brings it, tossed at the player's feet.
 */
final class FishTask implements NpcTask {
    private static final int MAX_DURATION_TICKS = 20 * 180;
    /** Two catches to bring. */
    private static final int CATCHES = 2;
    /** A cast that has not settled in the water by then missed it. */
    private static final int SETTLE_TICKS = 20 * 3;
    /** Casts that miss the water before she gives up on this spot. */
    private static final int MISSES = 3;
    /** Nothing biting for this long: she reels in and casts again, as a patient player does. */
    private static final int LONGEST_WAIT_TICKS = 20 * 60;
    /** A player's reaction to the bobber going under: a few ticks, inside the bite's second or two. */
    private static final int REACTION_TICKS = 6;
    /** How long she looks for what flew to her before bringing what she has. */
    private static final int COLLECTING_TICKS = 20 * 8;
    private static final double MOVEMENT_SPEED = NpcPace.WALKING;
    /** She fishes from the shore: within a few blocks of the water is arriving (SHORE_REACH_SQUARED on the way). */
    private static final ReachableTargets.Arrival ON_THE_SHORE = ReachableTargets.Arrival.within(3);
    private static final double SHORE_REACH_SQUARED = 3.5 * 3.5;
    private static final double STEP_ONTO_SQUARED = 2.0 * 2.0;
    private static final int SEARCH_RANGE = 12;
    private static final int SEARCH_HEIGHT = 4;

    private enum Phase {
        FISHING,
        COLLECTING,
        DELIVERING
    }

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private final WalkToAsker toAsker;
    private final BlockPos water;
    private final DropPickup pickup;
    /** The kinds she picked up of her catch, and how many: what she brings. */
    private final List<Item> caught = new ArrayList<>();
    private int caughtCount;
    private Phase phase = Phase.FISHING;
    @Nullable
    private NpcFishingHook hook;
    private long castAt;
    private long reelAt;
    private int catches;
    private int misses;
    private long collectingUntil;
    private boolean finished;

    private FishTask(ServerPlayer player, NpcHandle npc, long requestId, BlockPos water) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.toAsker = new WalkToAsker(npc.entity(), player, navigator);
        this.water = water;
        this.pickup = new DropPickup(player.getUUID());
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        if (npc.hold(NpcTools.ownRod(npc)).isEmpty()) {
            return TaskStartResult.failed(SkillResultCode.NO_TOOL);
        }
        ServerLevel level = player.serverLevel();
        List<BlockPos> water = BlockSearch.nearestLoaded(level, npc.entity().blockPosition(), SEARCH_RANGE,
                SEARCH_HEIGHT, NearbyBathLocator.POOL_SPACING, position -> isOpenWater(level, position),
                ReachableTargets.MAX_CHECKS);
        return ReachableTargets.startAtReachable(npc.entity(), water, ON_THE_SHORE,
                spot -> new FishTask(player, npc, requestId, spot));
    }

    /** Water with sky above it: a puddle in a cellar is not a fishing spot. */
    private static boolean isOpenWater(ServerLevel level, BlockPos position) {
        return level.getBlockState(position).is(Blocks.WATER)
                && level.getBlockState(position.above()).isAir()
                && level.canSeeSky(position.above());
    }

    @Override
    public boolean tick() {
        if (finished) {
            return true;
        }
        if (!isStillValid()) {
            finish(SkillResultCode.INTERRUPTED);
            return true;
        }
        long gameTime = originLevel.getGameTime();
        if (gameTime > deadline) {
            finish(phase == Phase.DELIVERING ? SkillResultCode.ASKER_OUT_OF_REACH
                    : caughtCount == 0 ? SkillResultCode.NO_PATH : SkillResultCode.INTERRUPTED);
            return true;
        }
        // What flew to her she picks up as it lands, as a player does.
        pickup.pickUp(npc, this::pickedUp);
        switch (phase) {
            case FISHING -> tickFishing(gameTime);
            case COLLECTING -> tickCollecting(gameTime);
            case DELIVERING -> tickDelivery(gameTime);
        }
        return finished;
    }

    private void tickFishing(long gameTime) {
        ItemStack rod = npc.hold(NpcTools.ownRod(npc));
        if (rod.isEmpty()) {
            // Taken from her, or it broke on the last catch: she brings what she has, if anything.
            putAway();
            if (caughtCount == 0 && pickup.isEmpty()) {
                finish(SkillResultCode.NO_TOOL);
            } else {
                startCollecting(gameTime);
            }
            return;
        }
        if (hook == null && npc.entity().distanceToSqr(water.getCenter()) > SHORE_REACH_SQUARED) {
            navigator.walkTo(water, gameTime);
            if (navigator.cannotReach() || navigator.stuck(gameTime)) {
                finish(caughtCount == 0 ? SkillResultCode.NO_PATH : SkillResultCode.INTERRUPTED);
            }
            return;
        }
        navigator.waitAt(hook != null ? hook.blockPosition() : water, gameTime);
        if (hook == null || hook.isRemoved()) {
            hook = null;
            if (catches >= CATCHES) {
                putAway();
                startCollecting(gameTime);
            } else {
                cast(rod, gameTime);
            }
            return;
        }
        holdOut(rod);
        if (gameTime - castAt > SETTLE_TICKS && !bobbing(hook)) {
            // On the bank, or caught on something: reel in and try again, as a player would.
            reelIn(rod);
            if (++misses >= MISSES) {
                putAway();
                if (caughtCount == 0 && pickup.isEmpty()) {
                    finish(SkillResultCode.NO_TARGET);
                } else {
                    startCollecting(gameTime);
                }
            }
            return;
        }
        if (hook.nibble > 0) {
            if (reelAt == 0) {
                reelAt = gameTime + REACTION_TICKS;
            } else if (gameTime >= reelAt) {
                reelIn(rod);
                catches++;
            }
        } else if (gameTime - castAt > LONGEST_WAIT_TICKS) {
            reelIn(rod);
        }
    }

    /**
     * In the water as the game's hook judges it, bobbing where fish bite: the water of its own block. Not
     * Entity.isInWater: a bobber floats on the surface, above the water it is in.
     */
    private boolean bobbing(NpcFishingHook hook) {
        return originLevel.getFluidState(hook.blockPosition()).is(FluidTags.WATER);
    }

    /** As the game's rod casts: her hands, at her eyes, aiming a little above the water, throw the hook. */
    private void cast(ItemStack rod, long gameTime) {
        HandsPlayer hands = NpcHands.angler(npc, player);
        Mob body = npc.entity();
        hands.lend(body);
        hands.getInventory().selected = 0;
        hands.getInventory().setItem(0, rod);
        hands.moveTo(body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot());
        hands.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(water).add(0.0, 1.0, 0.0));
        int lure = (int) (EnchantmentHelper.getFishingTimeReduction(originLevel, rod, hands) * 20.0f);
        int luck = EnchantmentHelper.getFishingLuckBonus(originLevel, rod, hands);
        NpcFishingHook thrown = new NpcFishingHook(hands, body, originLevel, luck, lure);
        castAt = gameTime;
        reelAt = 0;
        if (!originLevel.addFreshEntity(thrown)) {
            misses++;
            return;
        }
        hook = thrown;
        body.swing(InteractionHand.MAIN_HAND);
        originLevel.playSound(null, body.getX(), body.getY(), body.getZ(), SoundEvents.FISHING_BOBBER_THROW,
                SoundSource.NEUTRAL, 0.5f, 0.4f / (originLevel.getRandom().nextFloat() * 0.4f + 0.8f));
    }

    /** While the hook is out her hands stand where she stands and hold her rod: the hook needs both. */
    private void holdOut(ItemStack rod) {
        HandsPlayer hands = NpcHands.angler(npc, player);
        Mob body = npc.entity();
        hands.lend(body);
        hands.moveTo(body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot());
        if (hands.getInventory().getItem(0) != rod) {
            hands.getInventory().setItem(0, rod);
        }
    }

    /** As the game's rod reels in: what bit comes flying to her, and the rod takes the wear. */
    private void reelIn(ItemStack rod) {
        NpcFishingHook reeled = hook;
        hook = null;
        reelAt = 0;
        if (reeled == null || reeled.isRemoved()) {
            return;
        }
        int[] wear = new int[1];
        NpcHands.Caught caught = NpcHands.catching(() -> wear[0] = reeled.retrieve(rod));
        caught.items().forEach(pickup::add);
        NpcHands.earn(npc, caught.orbs());
        if (wear[0] > 0) {
            NpcTools.wear(npc, rod, wear[0]);
        }
        Mob body = npc.entity();
        body.swing(InteractionHand.MAIN_HAND);
        originLevel.playSound(null, body.getX(), body.getY(), body.getZ(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                SoundSource.NEUTRAL, 1.0f, 0.4f / (originLevel.getRandom().nextFloat() * 0.4f + 0.8f));
    }

    /** The hook in, her hands empty again. */
    private void putAway() {
        if (hook != null) {
            hook.discard();
            hook = null;
        }
        NpcHands.anglerIfAny(npc, player).ifPresent(hands -> {
            hands.getInventory().setItem(0, ItemStack.EMPTY);
            hands.lend(null);
        });
    }

    private void pickedUp(ItemStack stack) {
        if (!caught.contains(stack.getItem())) {
            caught.add(stack.getItem());
        }
        caughtCount += stack.getCount();
        // Held for the player who asked (ADR 027 §2) until it is theirs.
        npc.heldFor().took(player.getUUID(), stack, npc.inventory());
    }

    private void startCollecting(long gameTime) {
        phase = Phase.COLLECTING;
        collectingUntil = gameTime + COLLECTING_TICKS;
        navigator.resetProgress(gameTime);
    }

    /** What flew past her she walks to; what she cannot get to she leaves. */
    private void tickCollecting(long gameTime) {
        Optional<ItemEntity> nearest = pickup.nearest(npc.entity());
        if (nearest.isEmpty() || gameTime > collectingUntil) {
            phase = Phase.DELIVERING;
            navigator.resetProgress(gameTime);
            if (caughtCount == 0) {
                finish(SkillResultCode.NO_TARGET);
            }
            return;
        }
        ItemEntity drop = nearest.get();
        if (npc.entity().distanceToSqr(drop) <= STEP_ONTO_SQUARED) {
            navigator.stepTowards(drop.position(), gameTime);
        } else {
            navigator.walkTo(drop.blockPosition(), gameTime);
            if (navigator.stuck(gameTime)) {
                pickup.forget(drop);
            }
        }
    }

    private void tickDelivery(long gameTime) {
        npc.hold(stack -> caught.contains(stack.getItem()));
        switch (toAsker.tick(gameTime)) {
            case ARRIVED -> deliver();
            case GAVE_UP -> finish(SkillResultCode.ASKER_OUT_OF_REACH);
            default -> {
            }
        }
    }

    private void deliver() {
        navigator.stop();
        // What she caught for them and holds for them, no more, tossed at their feet: never a catch she holds
        // for someone else.
        NpcToss.Tossed handed = NpcToss.allowed(npc, player, caughtCount, stack -> caught.contains(stack.getItem()),
                npc.heldFor().allowance(player.getUUID(), npc.inventory(), false),
                given -> npc.heldFor().gave(player.getUUID(), given));
        finish(handed.count() > 0 ? SkillResultCode.SUCCESS
                : handed.full() ? SkillResultCode.INVENTORY_FULL : SkillResultCode.NO_TARGET);
    }

    private boolean isStillValid() {
        return player.isAlive()
                && !player.hasDisconnected()
                && !player.isSpectator()
                && npc.canAssignSkill(player)
                && npc.availableForSkill()
                && npc.entity().isAlive()
                && !npc.entity().isRemoved()
                && TaskLevelPolicy.remainsInOrigin(originLevel, player.serverLevel(), npc.entity().level())
                && TaskDistancePolicy.withinTaskRange(npc.entity().distanceToSqr(player));
    }

    @Override
    public boolean belongsTo(UUID playerId) {
        return player.getUUID().equals(playerId);
    }

    @Override
    public void cancel() {
        if (!finished) {
            finish(SkillResultCode.INTERRUPTED);
        }
    }

    @Override
    public void abortQuietly() {
        if (!finished) {
            putAway();
            navigator.stop();
            finished = true;
        }
    }

    private void finish(SkillResultCode result) {
        putAway();
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.FISH, result));
    }
}
