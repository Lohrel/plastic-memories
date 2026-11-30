package dev.lohrel.plasticmemories.entity;

import dev.lohrel.plasticmemories.npc.ExpressionState;
import dev.lohrel.plasticmemories.npc.HeldFor;
import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import dev.lohrel.plasticmemories.npc.NpcGesture;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.provider.Moment;
import dev.lohrel.plasticmemories.server.ServerSkillTasks;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/**
 * Our own NPC as the rest of the mod sees it. Mood, energy and needs are not modelled yet (ADR 016,
 * to come), so they read as a content, rested NPC; the relationship is real and per player.
 */
public final class PlasticNpcHandle implements NpcHandle {
    /** What an NPC with no needs modelled yet reports: rested, but not endlessly. */
    private static final int ENERGY = 80;

    private final PlasticNpc npc;

    public PlasticNpcHandle(PlasticNpc npc) {
        this.npc = npc;
    }

    @Override
    public UUID id() {
        return npc.getUUID();
    }

    @Override
    public Mob entity() {
        return npc;
    }

    @Override
    public Container inventory() {
        return npc.inventory();
    }

    @Override
    public HeldFor heldFor() {
        return npc.heldFor();
    }

    /** Anyone not disliked may ask; affection has its own floors on each skill. */
    @Override
    public boolean canAssignSkill(ServerPlayer player) {
        return npc.relationships().with(player.getUUID()) >= 0;
    }

    /** Our NPC has no job of its own that a request could interrupt. */
    @Override
    public boolean availableForSkill() {
        return true;
    }

    @Override
    public NpcState stateFor(ServerPlayer player) {
        boolean night = !npc.level().isDay();
        // What she does for this player, by name; for anyone else only that she is busy (ADR 029).
        Optional<String> activity = ServerSkillTasks.runsFor(npc.getUUID(), player.getUUID())
                ? ServerSkillTasks.activity(npc.getUUID()).map(SkillId::name)
                : ServerSkillTasks.activity(npc.getUUID()).map(skill -> Moment.OTHERS);
        return new NpcState("villager", npc.relationships().with(player.getUUID()), NpcMood.CONTENT, ENERGY,
                activity, NpcDisposition.NEUTRAL, night, npc.food().foodLevel());
    }

    @Override
    public Optional<BlockPos> home() {
        return Optional.ofNullable(npc.home());
    }

    @Override
    public void gesture(NpcGesture gesture) {
        npc.gesture(gesture);
    }

    @Override
    public void endGesture() {
        npc.endGesture();
    }

    @Override
    public void express(NpcExpression expression, int ticks) {
        npc.express(expression, ExpressionState.Source.ACTIVITY, ticks);
    }

    @Override
    public ItemStack hold(Predicate<ItemStack> what) {
        return npc.hold(what);
    }

    @Override
    public void emptyHand() {
        npc.emptyHand();
    }

    @Override
    public int foodLevel() {
        return npc.food().foodLevel();
    }

    @Override
    public boolean eatNow(ItemStack one) {
        npc.eatNow(one);
        return true;
    }

    @Override
    public void tire(float exhaustion) {
        npc.food().addExhaustion(exhaustion);
    }

    @Override
    public boolean earnsExperience() {
        return true;
    }

    @Override
    public void giveExperience(int points) {
        npc.giveExperience(points);
    }

    @Override
    public void setBathing(boolean inTheBath) {
        npc.setBathing(inTheBath);
    }

    @Override
    public boolean inBathwear() {
        return npc.inBathwear();
    }

    @Override
    public void beginChange(boolean intoBathwear) {
        npc.beginChange(intoBathwear);
    }

    @Override
    public boolean changing() {
        return npc.changing();
    }
}
