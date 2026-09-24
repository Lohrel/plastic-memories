package dev.lohrel.plasticmemories.entity;

import dev.lohrel.plasticmemories.npc.NpcActivity;
import dev.lohrel.plasticmemories.npc.NpcGesture;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Our own NPC (ADR 015): a person shaped like a player, driven by nothing but its own few idle
 * habits and the tasks the mod gives it. There is no villager brain underneath to argue with.
 *
 * <p>Idle behaviour (strolling near home, looking at people) stands aside the moment a task runs,
 * so a task never competes with the NPC it runs on.
 */
public final class PlasticNpc extends PathfinderMob implements GeoEntity {
    /** How far from home an idle NPC strolls. */
    private static final int HOME_RADIUS = 24;
    private static final int INVENTORY_SIZE = 8;
    /** Given to an NPC that arrives with no name, so there is always someone to talk to. */
    private static final List<String> NAMES = List.of("Hilary", "Miriam", "Sophio", "Maret", "Juliette",
            "Roxani", "Evangelia", "Tomas", "Aurelio", "Ines", "Bruno", "Lia", "Otto", "Nadia", "Felix", "Kagura");

    static final String GESTURES = "gestures";
    private static final String SAVE_KEY = "PlasticMemories";
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.npc.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.npc.walk");
    private static final RawAnimation SIT = RawAnimation.begin().thenLoop("animation.npc.sit");
    private static final RawAnimation WAVE = RawAnimation.begin().thenPlay("animation.npc.wave");
    private static final RawAnimation HUG = RawAnimation.begin().thenPlayAndHold("animation.npc.hug");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final SimpleContainer inventory = new SimpleContainer(INVENTORY_SIZE);
    /** Our saved fields, kept together and versioned (NpcSaveData); vanilla's stay where vanilla puts them. */
    private NpcSaveData data = new NpcSaveData();

    public PlasticNpc(EntityType<? extends PlasticNpc> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                // A villager's pace, so the speeds skills were tuned with carry over.
                .add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        // Running from danger is not an idle habit: it happens during a task too, which is what the
        // tasks expect when they stand still because the NPC is threatened.
        goalSelector.addGoal(1, new PanicGoal(this, 0.75));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Monster.class, 8.0f, 0.6, 0.75));
        goalSelector.addGoal(4, new WhenIdle(new MoveTowardsRestrictionGoal(this, 0.6)));
        goalSelector.addGoal(5, new WhenIdle(new WaterAvoidingRandomStrollGoal(this, 0.5)));
        goalSelector.addGoal(6, new WhenIdle(new LookAtPlayerGoal(this, Player.class, 8.0f)));
        goalSelector.addGoal(7, new WhenIdle(new RandomLookAroundGoal(this)));
    }

    /** Arriving from a spawn egg or the command: a name if it has none, and a home where it stands. */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData groupData) {
        if (!hasCustomName()) {
            setCustomName(Component.literal(NAMES.get(random.nextInt(NAMES.size()))));
        }
        setCustomNameVisible(true);
        setHome(blockPosition());
        return super.finalizeSpawn(level, difficulty, spawnType, groupData);
    }

    public SimpleContainer inventory() {
        return inventory;
    }

    public NpcRelationships relationships() {
        return data.relationships();
    }

    /** Home, if it is in the dimension the NPC is in now: Overworld coordinates mean nothing in the Nether. */
    @Nullable
    public BlockPos home() {
        return data.homeDimension().filter(dimensionName()::equals).flatMap(dimension -> data.home()).orElse(null);
    }

    public void setHome(BlockPos home) {
        data.setHome(home, dimensionName());
        restrictTo(home.immutable(), HOME_RADIUS);
    }

    private String dimensionName() {
        return level().dimension().location().toString();
    }

    /**
     * Keeps the stroll area on home. A leash moves the area to whoever holds it and leaves it there,
     * a portal puts it in the wrong world, and /summon never gives an NPC a home at all.
     */
    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (data.home().isEmpty()) {
            setHome(blockPosition());
        }
        if (isLeashed()) {
            return;
        }
        BlockPos home = home();
        if (home == null) {
            if (hasRestriction()) {
                clearRestriction();
            }
        } else if (!hasRestriction() || !getRestrictCenter().equals(home)) {
            restrictTo(home, HOME_RADIUS);
        }
    }

    /** Plays a one-off animation for everyone watching; the server says so and GeckoLib syncs it. */
    public void gesture(NpcGesture gesture) {
        triggerAnim(GESTURES, gesture.name());
    }

    /** Ends a held gesture, such as a hug, when the task that asked for it is over. */
    public void endGesture() {
        stopTriggeredAnim(GESTURES, null);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        // What the NPC was carrying for someone is not lost with them.
        inventory.removeAllItems().forEach(this::spawnAtLocation);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        // Slot by slot, as a chest saves: where each item was is kept, not just what was there.
        CompoundTag items = new CompoundTag();
        ContainerHelper.saveAllItems(items, inventory.getItems(), registryAccess());
        data.setInventory(items.getList("Items", Tag.TAG_COMPOUND));
        tag.put(SAVE_KEY, data.save());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        data = NpcSaveData.load(tag.getCompound(SAVE_KEY));
        CompoundTag items = new CompoundTag();
        items.put("Items", data.inventory());
        ContainerHelper.loadAllItems(items, inventory.getItems(), registryAccess());
        BlockPos home = home();
        if (home != null) {
            restrictTo(home, HOME_RADIUS);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Sitting is riding a seat (NpcSeat): GeckoLib does not pose riders, so the model is told to.
        controllers.add(new AnimationController<>(this, "movement", 5, state -> state.setAndContinue(
                isPassenger() ? SIT : state.isMoving() ? WALK : IDLE)));
        controllers.add(new AnimationController<>(this, GESTURES, 3, state -> PlayState.STOP)
                .triggerableAnim(NpcGesture.WAVE.name(), WAVE)
                .triggerableAnim(NpcGesture.HUG.name(), HUG));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }

    /** An idle habit that stands aside while the NPC has a task, so the two never pull against each other. */
    private final class WhenIdle extends Goal {
        private final Goal habit;

        WhenIdle(Goal habit) {
            this.habit = habit;
            setFlags(habit.getFlags().isEmpty() ? EnumSet.noneOf(Flag.class) : EnumSet.copyOf(habit.getFlags()));
        }

        private boolean idle() {
            return !NpcActivity.busy(getUUID());
        }

        @Override
        public boolean canUse() {
            return idle() && habit.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return idle() && habit.canContinueToUse();
        }

        @Override
        public void start() {
            habit.start();
        }

        @Override
        public void stop() {
            habit.stop();
        }

        @Override
        public void tick() {
            habit.tick();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return habit.requiresUpdateEveryTick();
        }
    }
}
