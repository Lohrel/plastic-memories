package dev.lohrel.plasticmemories.entity;

import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.ExpressionState;
import dev.lohrel.plasticmemories.npc.NpcActivity;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import dev.lohrel.plasticmemories.npc.HeldFor;
import dev.lohrel.plasticmemories.npc.NpcAttachments;
import dev.lohrel.plasticmemories.npc.NpcGesture;
import dev.lohrel.plasticmemories.server.NpcInventoryAccess;
import dev.lohrel.plasticmemories.server.NpcPartsSavedData;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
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
import net.minecraft.world.item.ItemStack;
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
    /** A player's pack (ADR 027 §1): hotbar 0 to 8, then the main inventory. Old saves of 8 load into the first 8. */
    private static final int INVENTORY_SIZE = 36;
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
    private static final RawAnimation KISS = RawAnimation.begin().thenPlayAndHold("animation.npc.kiss");
    private static final RawAnimation EAT = RawAnimation.begin().thenLoop("animation.npc.eat");
    private static final RawAnimation SWING = RawAnimation.begin().thenPlay("animation.npc.swing");
    /** Above this limb speed the NPC is running (keeping up with a sprinting player), not walking. */
    private static final float RUNNING_STRIDE = 0.7f;
    private static final RawAnimation SWING_LEFT = RawAnimation.begin().thenPlay("animation.npc.swing_left");

    /** The look, sent to everyone who can see the NPC; parsed once per change (see appearance()). */
    private static final EntityDataAccessor<CompoundTag> APPEARANCE =
            SynchedEntityData.defineId(PlasticNpc.class, EntityDataSerializers.COMPOUND_TAG);
    /** In the bath: the towel is worn instead of the clothes (ADR 017). */
    private static final EntityDataAccessor<Boolean> BATHING =
            SynchedEntityData.defineId(PlasticNpc.class, EntityDataSerializers.BOOLEAN);
    /** The face everyone sees (ADR 019), as an NpcExpression ordinal; blinking is each client's own. */
    private static final EntityDataAccessor<Integer> EXPRESSION =
            SynchedEntityData.defineId(PlasticNpc.class, EntityDataSerializers.INT);
    /** How long a face lasts: a wave's smile, a hug's closed eyes (held about as long as the hug), a hurt. */
    private static final int SHORT_FACE_TICKS = 60;
    /** Held gestures (a hug, a meal) keep their face until they end; this is only a limit. */
    private static final int HELD_FACE_TICKS = 20 * 20;

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    /** Server only: which expression shows, and until when (ADR 019). */
    private final ExpressionState expressions = new ExpressionState();
    /** The face the current gesture set, so ending the gesture clears that face and no other. */
    private NpcExpression gestureFace = NpcExpression.NEUTRAL;
    @Nullable
    private NpcAppearance parsedAppearance;
    /** Client only: a look being tried in the editor, shown instead of the real one until saved or closed. */
    @Nullable
    private NpcAppearance preview;
    /** Client only: a texture to wear instead, while the part editor shows a drawing in progress. */
    @Nullable
    private ResourceLocation previewTexture;
    private final SimpleContainer inventory = new SimpleContainer(INVENTORY_SIZE);
    /** How many players have her inventory open now; not saved. */
    private int inventoryViewers;
    /** Our saved fields, kept together and versioned (NpcSaveData); vanilla's stay where vanilla puts them. */
    private NpcSaveData data = new NpcSaveData();
    /** True from finalizeSpawn until the first tick: how the spawn egg finds the NPC it placed. Not saved. */
    private boolean justSpawned;

    public PlasticNpc(EntityType<? extends PlasticNpc> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    /**
     * Sneak and right-click her with an empty hand: her inventory, as a horse's opens (ADR 027 §1). Not
     * with a Home Deed in the off hand, whose own click ("let her go") comes after this one.
     */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && player.isSecondaryUseActive() && player.getItemInHand(hand).isEmpty()
                && !player.getOffhandItem().is(NpcEntities.HOME_DEED.get())) {
            if (player instanceof ServerPlayer server) {
                NpcInventoryAccess.open(server, this);
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        return super.mobInteract(player, hand);
    }

    /**
     * Nothing by chance: at her death what she wears drops whole, as a player's does (dropEquipment), and
     * the copy shown in her main hand for a task is never hers to drop. An override rather than
     * setDropChance, which an old save's HandDropChances would overwrite.
     */
    @Override
    protected float getEquipmentDropChance(EquipmentSlot slot) {
        return 0.0f;
    }

    /** What she wears takes wear when she is hurt through it, as a player's does; a mob's never would. */
    @Override
    protected void hurtArmor(DamageSource source, float damage) {
        doHurtEquipment(source, damage, EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
    }

    @Override
    protected void hurtHelmet(DamageSource source, float damage) {
        doHurtEquipment(source, damage, EquipmentSlot.HEAD);
    }

    /** Someone has her inventory open: she stays where she is for them (see WhenIdle). */
    public void inventoryOpened() {
        inventoryViewers++;
        getNavigation().stop();
    }

    public void inventoryClosed() {
        inventoryViewers = Math.max(0, inventoryViewers - 1);
    }

    public boolean inventoryOpen() {
        return inventoryViewers > 0;
    }

    /** Shows an item in the NPC's hand for as long as a task runs (see customServerAiStep). */
    public void holdItem(ItemStack item) {
        if (!ItemStack.isSameItemSameComponents(getMainHandItem(), item)) {
            setItemSlot(EquipmentSlot.MAINHAND, item.copyWithCount(Math.min(1, item.getCount())));
        }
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
        justSpawned = true;
        return super.finalizeSpawn(level, difficulty, spawnType, groupData);
    }

    boolean justSpawned() {
        return justSpawned;
    }

    @Override
    public void tick() {
        super.tick();
        justSpawned = false;
        if (!level().isClientSide()) {
            // An expression's time running out is noticed here, AI or not; set only when it changes.
            int face = expressions.current(level().getGameTime()).ordinal();
            if (entityData.get(EXPRESSION) != face) {
                entityData.set(EXPRESSION, face);
            }
        }
    }

    /**
     * Joining a world (loaded, or copied under a new id): recorded as wearing its drawn parts, so a
     * clean-up never removes a part it wears (ADR 018). Recording it again changes nothing.
     */
    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level() instanceof ServerLevel server) {
            List<String> drawn = AppearanceParts.drawn(appearance());
            if (!drawn.isEmpty()) {
                NpcPartsSavedData saved = NpcPartsSavedData.get(server);
                if (saved.store().wear(getUUID(), drawn)) {
                    saved.changed();
                }
            }
        }
    }

    /** Gone for good (killed, or removed by a command): its drawn parts are free to go (ADR 018). */
    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (reason.shouldDestroy() && level() instanceof ServerLevel server) {
            NpcPartsSavedData saved = NpcPartsSavedData.get(server);
            if (saved.store().unwear(getUUID())) {
                saved.changed();
            }
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(APPEARANCE, NpcAppearance.DEFAULT.save());
        builder.define(BATHING, false);
        builder.define(EXPRESSION, NpcExpression.NEUTRAL.ordinal());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (APPEARANCE.equals(key)) {
            parsedAppearance = null;
            // Height and build change the hitbox, on both sides.
            refreshDimensions();
        }
    }

    /** The look to draw: the editor's preview while it is open, otherwise the real one. */
    public NpcAppearance appearance() {
        return preview != null ? preview : syncedAppearance();
    }

    private NpcAppearance syncedAppearance() {
        if (parsedAppearance == null) {
            parsedAppearance = NpcAppearance.load(entityData.get(APPEARANCE));
        }
        return parsedAppearance;
    }

    /**
     * Server only: the change is saved with the NPC and sent to everyone who can see it. False, changing
     * nothing, if the look is read-only here.
     */
    public boolean setAppearance(NpcAppearance look) {
        if (!data.setAppearance(look)) {
            return false;
        }
        entityData.set(APPEARANCE, look.save());
        if (level() instanceof ServerLevel server) {
            NpcPartsSavedData saved = NpcPartsSavedData.get(server);
            if (saved.store().wear(getUUID(), AppearanceParts.drawn(look))) {
                saved.changed();
            }
        }
        return true;
    }

    /** Saved by a newer build in a format this one cannot change (NpcSaveData.appearanceReadOnly). */
    public boolean appearanceReadOnly() {
        return data.appearanceReadOnly();
    }

    /** Client only: shows a look without saving it; null goes back to the real one. */
    public void preview(@Nullable NpcAppearance look) {
        preview = look;
    }

    /** Client only: wears this texture until given null (the part editor's live drawing). */
    public void previewTexture(@Nullable ResourceLocation texture) {
        previewTexture = texture;
    }

    @Nullable
    public ResourceLocation previewTexture() {
        return previewTexture;
    }

    /** Client only: whether an editor is showing a look or a drawing on her now. */
    public boolean previewing() {
        return preview != null || previewTexture != null;
    }

    public boolean bathing() {
        return entityData.get(BATHING);
    }

    public void setBathing(boolean inTheBath) {
        entityData.set(BATHING, inTheBath);
    }

    /** Whoever placed this NPC; with operators and the host, the only players who may dress it. */
    public Optional<UUID> owner() {
        return data.owner();
    }

    public void setOwner(UUID player) {
        data.setOwner(player);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        // The real look, never the preview: the hitbox is the same on the server and every client.
        NpcAppearance look = syncedAppearance();
        return super.getDefaultDimensions(pose).scale(look.build(), look.height());
    }

    /** What she holds for whom (ADR 027 §2), saved with her as a data attachment. */
    public HeldFor heldFor() {
        return getData(NpcAttachments.HELD_FOR);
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

    /** The marked home she lives in (ADR 021), if any. */
    public Optional<UUID> homeId() {
        return data.homeId();
    }

    /**
     * She lives in this home now, and strolls around it: around where she stands when housed inside it,
     * else its middle at floor height.
     */
    public void moveInto(Home home) {
        data.setHomeId(home.id());
        BlockPos min = home.bounds().min();
        BlockPos max = home.bounds().max();
        setHome(home.contains(blockPosition()) ? blockPosition()
                : new BlockPos((min.getX() + max.getX()) / 2, min.getY(), (min.getZ() + max.getZ()) / 2));
    }

    /** She no longer lives in a marked home: she looks for things around her (ADR 027) and strolls where she is. */
    public void leaveHome() {
        data.clearHomeId();
        setHome(blockPosition());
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
        // Whatever a task put in its hand goes once the task is over, however the task ended.
        if (!NpcActivity.busy(getUUID()) && !getMainHandItem().isEmpty()) {
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        // Likewise the towel: out of the bath, however the bath ended.
        if (!NpcActivity.busy(getUUID()) && bathing()) {
            setBathing(false);
        }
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
        gestureFace = switch (gesture) {
            case WAVE, EAT -> NpcExpression.HAPPY;
            case HUG, KISS -> NpcExpression.CLOSED;
        };
        express(gestureFace, ExpressionState.Source.ACTIVITY, gesture.held() ? HELD_FACE_TICKS : SHORT_FACE_TICKS);
    }

    /** Ends a held gesture, such as a hug, when the task that asked for it is over; the face rests too. */
    public void endGesture() {
        stopTriggeredAnim(GESTURES, null);
        if (!level().isClientSide()) {
            expressions.end(gestureFace, level().getGameTime());
            gestureFace = NpcExpression.NEUTRAL;
            entityData.set(EXPRESSION, expressions.current(level().getGameTime()).ordinal());
        }
    }

    /** Server only: shows an expression for a while (ADR 019); what the NPC does wins over a conversation. */
    public void express(NpcExpression expression, ExpressionState.Source source, int ticks) {
        if (!level().isClientSide()) {
            expressions.show(expression, source, level().getGameTime(), ticks);
            entityData.set(EXPRESSION, expressions.current(level().getGameTime()).ordinal());
        }
    }

    /** The expression the server says to show; blinking is added on top by the client. */
    public NpcExpression expression() {
        return NpcExpression.byOrdinal(entityData.get(EXPRESSION));
    }

    /** A hurt shows on the face for a few seconds. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt) {
            express(NpcExpression.SAD, ExpressionState.Source.ACTIVITY, SHORT_FACE_TICKS);
        }
        return hurt;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /**
     * Everything she has drops, as a player's does (ADR 021, 027): her pack, what she wears, her off hand.
     * Here and not with the loot, which a world without mob loot never drops: what she has is not loot.
     */
    @Override
    protected void dropEquipment() {
        super.dropEquipment();
        inventory.removeAllItems().forEach(this::spawnAtLocation);
        for (EquipmentSlot worn : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
            ItemStack stack = getItemBySlot(worn);
            if (!stack.isEmpty()) {
                spawnAtLocation(stack);
                setItemSlot(worn, ItemStack.EMPTY);
            }
        }
        heldFor().clear();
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
        entityData.set(APPEARANCE, data.appearance().save());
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
                isPassenger() ? SIT : state.isMoving() ? WALK : IDLE))
                // Two paces, walking and running: a stride speed that followed the feet exactly would
                // change every tick and make the pose jump.
                .setAnimationSpeedHandler(npc -> !isPassenger() && npc.walkAnimation.speed() > RUNNING_STRIDE
                        ? 1.6 : 1.0));
        // The game's own arm swing (chopping, reaching into a chest), which a GeckoLib model does
        // not show by itself.
        controllers.add(new AnimationController<>(this, "arms", 0, state -> {
            if (swinging) {
                return state.setAndContinue(swingingArm == InteractionHand.OFF_HAND ? SWING_LEFT : SWING);
            }
            state.getController().forceAnimationReset();
            return PlayState.STOP;
        }));
        controllers.add(new AnimationController<>(this, GESTURES, 3, state -> PlayState.STOP)
                .triggerableAnim(NpcGesture.WAVE.name(), WAVE)
                .triggerableAnim(NpcGesture.HUG.name(), HUG)
                .triggerableAnim(NpcGesture.KISS.name(), KISS)
                .triggerableAnim(NpcGesture.EAT.name(), EAT));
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
            return !NpcActivity.busy(getUUID()) && !inventoryOpen();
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
