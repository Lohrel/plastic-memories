package dev.lohrel.plasticmemories.server;

import com.mojang.authlib.GameProfile;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * The player who is her hands (ADR 027 §1): for one action at a time it stands where she stands and
 * holds what she holds (NpcHands), so what she does is done by a player, under the game's rules and
 * other mods'. It carries the asking player's profile, as she works for them: protection mods judge it
 * as them. Whether it stands on the ground, has its eyes in water or is hasted is asked of her, so the
 * game's dig time is hers. It is never in the world: it does not tick and nobody sees it.
 */
final class HandsPlayer extends FakePlayer {
    /** Whose hands these are during an action; none between actions. */
    @Nullable
    private LivingEntity body;
    /** Where what her action breaks loose goes (BlockDropsEvent), during an action that wants it. */
    @Nullable
    private Consumer<ItemEntity> drops;
    /** Who earns the experience her action's breaks drop, when she earns it herself (ADR 027 §1). */
    @Nullable
    private IntConsumer earnings;

    HandsPlayer(ServerLevel level, GameProfile profile) {
        super(level, profile);
    }

    void lend(@Nullable LivingEntity body) {
        this.body = body;
    }

    void collectDrops(@Nullable Consumer<ItemEntity> drops) {
        this.drops = drops;
    }

    void earnings(@Nullable IntConsumer earnings) {
        this.earnings = earnings;
    }

    /** Whether the experience these hands' breaks drop is hers rather than orbs for players. */
    boolean earning() {
        return earnings != null;
    }

    void earned(int points) {
        if (earnings != null) {
            earnings.accept(points);
        }
    }

    /** What a block broken by these hands dropped, while someone is collecting it. */
    void dropped(ItemEntity drop) {
        if (drops != null) {
            drops.accept(drop);
        }
    }

    @Override
    public boolean onGround() {
        return body != null ? body.onGround() : super.onGround();
    }

    @Override
    public boolean isEyeInFluid(TagKey<Fluid> fluid) {
        return body != null ? body.isEyeInFluid(fluid) : super.isEyeInFluid(fluid);
    }

    @Override
    public boolean hasEffect(Holder<MobEffect> effect) {
        return body != null ? body.hasEffect(effect) : super.hasEffect(effect);
    }

    @Override
    @Nullable
    public MobEffectInstance getEffect(Holder<MobEffect> effect) {
        return body != null ? body.getEffect(effect) : super.getEffect(effect);
    }
}
