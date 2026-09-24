package dev.lohrel.plasticmemories.adapter.mca;

import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.npc.NpcStateMapping;
import java.util.Optional;
import java.util.UUID;
import net.conczin.mca.entity.VillagerEntityMCA;
import net.conczin.mca.entity.ai.Chore;
import net.conczin.mca.entity.ai.Memories;
import net.conczin.mca.entity.ai.MoodGroup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;

/** {@link NpcHandle} backed by an MCA Reborn villager. */
public final class McaNpcHandle implements NpcHandle {
    /** MCA hearts run far past this with marriage; our scale stops at "devoted". */
    private static final int MAX_HEARTS = 100;

    private final VillagerEntityMCA villager;

    public McaNpcHandle(VillagerEntityMCA villager) {
        this.villager = villager;
    }

    @Override
    public UUID id() {
        return villager.getUUID();
    }

    @Override
    public Mob entity() {
        return villager;
    }

    @Override
    public Container inventory() {
        return villager.getInventory();
    }

    @Override
    public boolean canAssignSkill(ServerPlayer player) {
        // Any non-negative MCA relationship is enough; only villagers that dislike the player refuse.
        return villager.getVillagerBrain().getMemoriesForPlayer(player).getHearts() >= 0;
    }

    @Override
    public boolean availableForSkill() {
        return villager.getVillagerBrain().getJobAssigner().isEmpty();
    }

    /** The bed the villager's brain remembers, when it is in the dimension the villager is in. */
    @Override
    public Optional<BlockPos> home() {
        var brain = villager.getBrain();
        if (!brain.checkMemory(MemoryModuleType.HOME, MemoryStatus.REGISTERED)) {
            return Optional.empty();
        }
        return brain.getMemory(MemoryModuleType.HOME)
                .filter(home -> home.dimension() == villager.level().dimension())
                .map(GlobalPos::pos);
    }

    /** MCA's own numbers, translated into ours. Only this class knows MCA's ranges and names. */
    @Override
    public NpcState stateFor(ServerPlayer player) {
        var brain = villager.getVillagerBrain();
        Memories memories = brain.getMemoriesForPlayer(player);
        Chore chore = brain.getCurrentJob();
        boolean working = chore != null && chore != Chore.NONE;
        boolean night = !villager.level().isDay();
        return new NpcState(
                villager.getProfessionId().getPath(),
                NpcStateMapping.relationship(memories.getHearts(), MAX_HEARTS),
                NpcStateMapping.mood(brain.getMoodValue(), MoodGroup.MAX_LEVEL),
                NpcStateMapping.energy(memories.getInteractionFatigue(), working, night),
                working ? Optional.of(chore.name()) : Optional.empty(),
                NpcStateMapping.disposition(brain.getPersonalityId().getPath()),
                night);
    }
}
