package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.network.SkillResultPayload;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side FISH skill: stand at the water and bring back whatever bites.
 *
 * <p>What is caught comes from the game's own fishing table, so the NPC catches exactly what the
 * player would have caught standing there, junk and treasure included. Inventing a fish would be
 * easier and would quietly make the skill better than fishing.
 */
final class FishTask implements NpcTask {
    /** Shown in the NPC's hand while it fishes; it is never given or dropped. */
    private static final ItemStack ROD = new ItemStack(Items.FISHING_ROD);

    private static final int MAX_DURATION_TICKS = 20 * 180;
    /** Roughly a patient cast. Vanilla waits five to thirty seconds for a bite. */
    private static final int CAST_TICKS = 20 * 20;
    private static final int CASTS = 2;
    private static final double MOVEMENT_SPEED = 0.6;
    private static final double SHORE_REACH_SQUARED = 3.5 * 3.5;
    private static final double DELIVERY_DISTANCE_SQUARED = 2.5 * 2.5;
    private static final int SEARCH_RANGE = 12;
    private static final int SEARCH_HEIGHT = 4;

    private final ServerPlayer player;
    private final NpcHandle npc;
    private final ServerLevel originLevel;
    private final long requestId;
    private final long deadline;
    private final NpcNavigator navigator;
    private final BlockPos water;
    private final List<Item> caught = new ArrayList<>();
    private long nextBite;
    private int casts;
    private boolean delivering;
    private boolean finished;

    private FishTask(ServerPlayer player, NpcHandle npc, long requestId, BlockPos water) {
        this.player = player;
        this.npc = npc;
        this.originLevel = player.serverLevel();
        this.requestId = requestId;
        this.deadline = originLevel.getGameTime() + MAX_DURATION_TICKS;
        this.navigator = new NpcNavigator(npc.entity(), MOVEMENT_SPEED);
        this.water = water;
    }

    static TaskStartResult start(ServerPlayer player, NpcHandle npc, long requestId) {
        BlockPos water = openWaterNear(player.serverLevel(), npc.entity().blockPosition());
        if (water == null) {
            return TaskStartResult.failed(SkillResultCode.NO_TARGET);
        }
        return TaskStartResult.started(new FishTask(player, npc, requestId, water));
    }

    /** Water with sky above it: a puddle in a cellar is not a fishing spot. */
    private static BlockPos openWaterNear(ServerLevel level, BlockPos centre) {
        BlockPos nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (int dx = -SEARCH_RANGE; dx <= SEARCH_RANGE; dx++) {
            for (int dz = -SEARCH_RANGE; dz <= SEARCH_RANGE; dz++) {
                for (int dy = -SEARCH_HEIGHT; dy <= SEARCH_HEIGHT; dy++) {
                    BlockPos position = centre.offset(dx, dy, dz);
                    if (level.getChunkSource().getChunkNow(position.getX() >> 4, position.getZ() >> 4) == null
                            || !level.getBlockState(position).is(Blocks.WATER)
                            || !level.getBlockState(position.above()).isAir()
                            || !level.canSeeSky(position.above())) {
                        continue;
                    }
                    double distance = centre.distSqr(position);
                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearest = position.immutable();
                    }
                }
            }
        }
        return nearest;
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
            finish(caught.isEmpty() ? SkillResultCode.NO_PATH : SkillResultCode.INTERRUPTED);
            return true;
        }
        if (delivering) {
            tickDelivery(gameTime);
        } else {
            tickFishing(gameTime);
        }
        return finished;
    }

    private void tickFishing(long gameTime) {
        npc.holdItem(ROD);
        if (npc.entity().distanceToSqr(water.getCenter()) > SHORE_REACH_SQUARED) {
            navigator.walkTo(water, gameTime);
            if (navigator.cannotReach() || navigator.stuck(gameTime)) {
                finish(caught.isEmpty() ? SkillResultCode.NO_PATH : SkillResultCode.INTERRUPTED);
            }
            return;
        }
        navigator.waitAt(water, gameTime);
        if (nextBite == 0) {
            nextBite = gameTime + CAST_TICKS;
            originLevel.playSound(null, water, SoundEvents.FISHING_BOBBER_THROW, SoundSource.NEUTRAL, 0.6f, 1.0f);
            return;
        }
        if (gameTime % 10 == 0) {
            originLevel.sendParticles(ParticleTypes.FISHING,
                    water.getX() + 0.5, water.getY() + 1.0, water.getZ() + 0.5, 3, 0.2, 0.0, 0.2, 0.01);
        }
        if (gameTime < nextBite) {
            return;
        }
        reelIn();
        casts++;
        nextBite = 0;
        if (casts >= CASTS) {
            delivering = true;
            navigator.resetProgress(gameTime);
        }
    }

    /** The game's own fishing table decides what came up. */
    private void reelIn() {
        LootParams parameters = new LootParams.Builder(originLevel)
                .withParameter(LootContextParams.ORIGIN, water.getCenter())
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD))
                .withLuck(0)
                .create(LootContextParamSets.FISHING);
        LootTable table = originLevel.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING);
        npc.entity().swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        originLevel.playSound(null, water, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.5f, 1.0f);
        for (ItemStack loot : table.getRandomItems(parameters)) {
            int inserted = FoodTransfer.insertInto(npc.inventory(), loot);
            if (inserted > 0) {
                caught.add(loot.getItem());
            }
            if (inserted < loot.getCount()) {
                // Hands full: the rest lands on the bank rather than being quietly destroyed.
                net.minecraft.world.level.block.Block.popResource(originLevel,
                        npc.entity().blockPosition(), loot.copyWithCount(loot.getCount() - inserted));
            }
        }
    }

    private void tickDelivery(long gameTime) {
        npc.holdItem(caught.isEmpty() ? ItemStack.EMPTY : new ItemStack(caught.getFirst()));
        if (npc.entity().distanceToSqr(player) <= DELIVERY_DISTANCE_SQUARED) {
            deliver();
            return;
        }
        navigator.walkTo(player, gameTime);
        if (navigator.cannotReach() || navigator.stuck(gameTime)) {
            finish(SkillResultCode.NO_PATH);
        }
    }

    private void deliver() {
        navigator.stop();
        int handed = 0;
        for (Item item : List.copyOf(caught)) {
            handed += FoodTransfer.move(npc.inventory(), player.getInventory(), Inventory.INVENTORY_SIZE, 64,
                    stack -> stack.is(item)).quantity();
        }
        player.containerMenu.broadcastChanges();
        finish(handed > 0 ? SkillResultCode.SUCCESS : SkillResultCode.NO_TARGET);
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
            navigator.stop();
            finished = true;
        }
    }

    private void finish(SkillResultCode result) {
        navigator.stop();
        finished = true;
        PacketDistributor.sendToPlayer(player, new SkillResultPayload(npc.id(), requestId, SkillId.FISH, result));
    }
}
