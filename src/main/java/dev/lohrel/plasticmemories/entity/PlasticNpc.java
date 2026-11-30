package dev.lohrel.plasticmemories.entity;

import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.ExpressionState;
import dev.lohrel.plasticmemories.npc.HeldFor;
import dev.lohrel.plasticmemories.npc.NpcActivity;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.NpcAttachments;
import dev.lohrel.plasticmemories.npc.NpcExperience;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import dev.lohrel.plasticmemories.npc.NpcFood;
import dev.lohrel.plasticmemories.npc.NpcGesture;
import dev.lohrel.plasticmemories.server.CookingRecipes;
import dev.lohrel.plasticmemories.server.NpcDoors;
import dev.lohrel.plasticmemories.server.NpcMoments;
import dev.lohrel.plasticmemories.server.NpcInventoryAccess;
import dev.lohrel.plasticmemories.server.NpcPartsSavedData;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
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
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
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
    /** The first slots of her pack, one of which she holds in her main hand. */
    public static final int HOTBAR = 9;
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
    private static final RawAnimation CHANGE = RawAnimation.begin().thenPlay("animation.npc.change");
    private static final RawAnimation SHOWER = RawAnimation.begin().thenLoop("animation.npc.shower");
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
    /** Changed for the bath: bathwear from one change to the other, walking included (ADR 034 §1). */
    private static final EntityDataAccessor<Boolean> IN_BATHWEAR =
            SynchedEntityData.defineId(PlasticNpc.class, EntityDataSerializers.BOOLEAN);
    /**
     * Seated, which way her body faces (ADR 035 §1.6), sent to every player so their game keeps it there
     * too; NaN when not seated. Only her head turns.
     */
    private static final EntityDataAccessor<Float> SEAT_FACING =
            SynchedEntityData.defineId(PlasticNpc.class, EntityDataSerializers.FLOAT);
    /** Seated, how far her head turns either side of where she faces (ADR 035 §1.6). */
    private static final float SEATED_HEAD_TURN = 90.0f;
    /** Three seconds to change, the clothes swapping halfway (ADR 034 §1). */
    public static final int CHANGE_TICKS = 60;
    /** The outfit she wears now (ADR 032 §3), decided on the server so every player sees the same. */
    private static final EntityDataAccessor<Integer> OCCASION =
            SynchedEntityData.defineId(PlasticNpc.class, EntityDataSerializers.INT);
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
    private final OutfitOccasion outfitOccasion = new OutfitOccasion();
    @Nullable
    private NpcAppearance parsedAppearance;
    /** Client only: a look being tried in the editor, shown instead of the real one until saved or closed. */
    @Nullable
    private NpcAppearance preview;
    /** Client only: a texture to wear instead, while the part editor shows a drawing in progress. */
    @Nullable
    private ResourceLocation previewTexture;
    /** Client only: the occasion whose outfit the wardrobe screen shows on her while it is open. */
    @Nullable
    private Occasion previewOccasion;
    private final SimpleContainer inventory = new SimpleContainer(INVENTORY_SIZE);
    /** The hotbar slot in her main hand, as a player's selected slot (ADR 027 §1); saved. */
    private int selected;
    /** Her food bar, a player's (ADR 027 §1); saved. */
    private NpcFood food = new NpcFood();
    /** Ticks of changing left, and into what (ADR 034 §1); not saved: a reload finds her dressed. */
    private int changeTicks;
    private boolean changeInto;
    /** Her experience points, earned as a player earns them (ADR 027 §1); saved. */
    private int experience;
    /** Running, she walks the last few steps, as a player slows down to stop. */
    private static final int RUN_UNTIL_STEPS_LEFT = 3;
    /** Where she stood at her last step of thought, to count how far she has gone since. */
    @Nullable
    private Vec3 lastPosition;
    /** What her food bar asks of her body and her world. */
    private final NpcFood.Body foodBody = new NpcFood.Body() {
        @Override
        public NpcFood.Difficulty difficulty() {
            return switch (level().getDifficulty()) {
                case PEACEFUL -> NpcFood.Difficulty.PEACEFUL;
                case EASY -> NpcFood.Difficulty.EASY;
                case NORMAL -> NpcFood.Difficulty.NORMAL;
                case HARD -> NpcFood.Difficulty.HARD;
            };
        }

        @Override
        public boolean naturalRegeneration() {
            return level().getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION);
        }

        @Override
        public boolean hurt() {
            return getHealth() > 0.0f && getHealth() < getMaxHealth();
        }

        @Override
        public float health() {
            return getHealth();
        }

        @Override
        public void heal(float amount) {
            PlasticNpc.this.heal(amount);
        }

        @Override
        public void starve() {
            PlasticNpc.this.hurt(damageSources().starve(), 1.0f);
        }
    };
    /** How many players have her inventory open now; not saved. */
    private int inventoryViewers;
    /** Our saved fields, kept together and versioned (NpcSaveData); vanilla's stay where vanilla puts them. */
    private NpcSaveData data = new NpcSaveData();
    /** True from finalizeSpawn until the first tick: how the spawn egg finds the NPC it placed. Not saved. */
    private boolean justSpawned;

    public PlasticNpc(EntityType<? extends PlasticNpc> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        moveControl = new NpcWalking.Steering(this);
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
     * Nothing by chance: at her death what she wears drops whole, as a player's does, and what she holds
     * drops with her pack (dropEquipment). An override rather than setDropChance, which an old save's
     * HandDropChances would overwrite.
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

    /**
     * Her main hand is the hotbar slot she has chosen, as a player's is (ADR 027 §1): what she holds is in
     * her pack, never a copy. A client knows only what the server shows of her.
     */
    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND && handIsInPack() ? inventory.getItem(selected) : super.getItemBySlot(slot);
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        if (slot == EquipmentSlot.MAINHAND && handIsInPack()) {
            inventory.setItem(selected, stack);
        } else {
            super.setItemSlot(slot, stack);
        }
    }

    /** On the server, once her pack exists: the entity's own constructor asks before it does. */
    private boolean handIsInPack() {
        return inventory != null && !level().isClientSide();
    }

    /** The hotbar slot she holds, 0 to 8. */
    public int selectedSlot() {
        return selected;
    }

    /** Her food bar (ADR 027 §1). */
    public NpcFood food() {
        return food;
    }

    /**
     * She walks, as a person going about a chore does, and runs only for a reason (ADR 033 §1): her task
     * says so (she was told to hurry, or keeps up with a sprinting player), or she is getting away from
     * danger. Running is the game's own sprint, its speed and its cost, and as for a player not when too
     * hungry (6 or less), nor in water, nor while eating.
     */
    private void sprintOrWalk() {
        Path path = getNavigation().getPath();
        boolean going = path != null && !path.isDone()
                && path.getNodeCount() - path.getNextNodeIndex() >= RUN_UNTIL_STEPS_LEFT;
        boolean reason = NpcActivity.running(getUUID()) || fleeing();
        boolean sprint = going && reason && food.foodLevel() > NpcFood.HUNGRY_AT && !isInWater() && !isUsingItem();
        if (sprint != isSprinting()) {
            setSprinting(sprint);
        }
    }

    /** Panicking after a hit, or keeping away from a monster: danger, worth running from. */
    private boolean fleeing() {
        return goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.isRunning()
                && (goal.getGoal() instanceof PanicGoal || goal.getGoal() instanceof AvoidEntityGoal<?>));
    }

    /** Going tires her as it tires a player (Player.checkMovementStatistics): sprinting, and swimming. */
    private void tireFromGoing() {
        Vec3 here = position();
        // A step at a time; a jump across the world (a teleport) is no walk, as the game counts it.
        if (lastPosition != null && here.distanceToSqr(lastPosition) < 2.0 * 2.0) {
            Vec3 gone = here.subtract(lastPosition);
            if (isInWater() || isEyeInFluid(FluidTags.WATER)) {
                food.addExhaustion(0.01f * (float) gone.length());
            } else if (onGround() && isSprinting()) {
                food.addExhaustion(0.1f * (float) gone.horizontalDistance());
            }
        }
        lastPosition = here;
    }

    /** Her experience points (ADR 027 §1); NpcExperience.levelOf for her level. */
    public int experience() {
        return experience;
    }

    /**
     * Points earned, as a player's orbs would have brought them: Mending on what she wears or holds takes
     * its share first, as an orb's does, the orb's chime where she stands.
     */
    public void giveExperience(int points) {
        if (points <= 0) {
            return;
        }
        int left = mendWith(points);
        experience = (int) Math.min((long) experience + left, Integer.MAX_VALUE);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.1f,
                (random.nextFloat() - random.nextFloat()) * 0.35f + 0.9f);
    }

    /** As ExperienceOrb.repairPlayerItems: a damaged Mending item she wears or holds mends; what is left is hers. */
    private int mendWith(int points) {
        if (!(level() instanceof ServerLevel server)) {
            return points;
        }
        Optional<EnchantedItemInUse> found = EnchantmentHelper.getRandomItemWith(
                EnchantmentEffectComponents.REPAIR_WITH_XP, this, ItemStack::isDamaged);
        if (found.isEmpty()) {
            return points;
        }
        ItemStack stack = found.get().itemStack();
        int repair = EnchantmentHelper.modifyDurabilityToRepairFromXp(server, stack,
                (int) (points * stack.getXpRepairRatio()));
        int mended = Math.min(repair, stack.getDamageValue());
        stack.setDamageValue(stack.getDamageValue() - mended);
        if (mended > 0) {
            int left = points - mended * points / repair;
            return left > 0 ? mendWith(left) : 0;
        }
        return 0;
    }

    /** At her death she drops what a player would: seven points a level, at most a hundred. */
    @Override
    protected int getBaseExperienceReward() {
        return NpcExperience.droppedAtDeath(experience);
    }

    /** As a player's, whoever or whatever killed her. */
    @Override
    protected boolean isAlwaysExperienceDropper() {
        return true;
    }

    /** Hurt, she tires as a player does: when the hurt gets past her armour and absorption. */
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        float health = getHealth();
        float absorbed = getAbsorptionAmount();
        super.actuallyHurt(source, amount);
        if (getHealth() < health || getAbsorptionAmount() < absorbed) {
            food.addExhaustion(source.getFoodExhaustion());
        }
    }

    /** A jump tires her as a player's does; a sprinting jump more. */
    @Override
    public void jumpFromGround() {
        super.jumpFromGround();
        if (!level().isClientSide()) {
            food.addExhaustion(isSprinting() ? 0.2f : 0.05f);
        }
    }

    /**
     * As a player eats (Player.eat): it fills her food bar, she burps, and the food does what it does (the
     * game's effects); a stew's bowl or a bottle goes into her pack.
     */
    @Override
    public ItemStack eat(Level level, ItemStack stack, FoodProperties properties) {
        food.eat(properties.nutrition(), properties.saturation());
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_BURP, SoundSource.NEUTRAL, 0.5f,
                level.random.nextFloat() * 0.1f + 0.9f);
        ItemStack left = super.eat(level, stack, properties);
        properties.usingConvertsTo().ifPresent(container -> keep(container.copy()));
        return left;
    }

    /** Eats one of something at once, already out of whoever's hands it was in (EatTask, a shared meal). */
    public void eatNow(ItemStack one) {
        ItemStack left = one.finishUsingItem(level(), this);
        if (left != one && !left.isEmpty()) {
            keep(left);
        }
    }

    /** Into her pack, or at her feet when it is full. */
    private void keep(ItemStack stack) {
        ItemStack rest = inventory.addItem(stack);
        if (!rest.isEmpty()) {
            spawnAtLocation(rest);
        }
    }

    /**
     * Takes in her main hand the first thing she carries that a task needs, as a player would (ADR 027
     * §1): from her hotbar by choosing its slot; from the rest of her pack by swapping it into a free
     * hotbar slot, else one holding nothing enchanted, else the one she holds, as the game's pick-block
     * does; from her off hand into her pack, as below. Empty, her hands left as they were, when she has
     * none of it.
     *
     * @return what she now holds: the stack itself, so wear and use land on it
     */
    public ItemStack hold(Predicate<ItemStack> what) {
        if (matches(inventory.getItem(selected), what)) {
            return inventory.getItem(selected);
        }
        for (int slot = 0; slot < HOTBAR; slot++) {
            if (matches(inventory.getItem(slot), what)) {
                selected = slot;
                return inventory.getItem(slot);
            }
        }
        for (int slot = HOTBAR; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (matches(stack, what)) {
                int into = suitableHotbarSlot();
                inventory.setItem(slot, inventory.getItem(into));
                inventory.setItem(into, stack);
                selected = into;
                return stack;
            }
        }
        return fromOffHand(what);
    }

    /** Chooses an empty hotbar slot, if she has one, for work done by hand. */
    public void emptyHand() {
        int free = freeSlot(0, HOTBAR);
        if (free >= 0) {
            selected = free;
        }
    }

    /**
     * Into her pack, never anything out of it: a delivery takes only from her pack, and only her pack is
     * counted for whom she holds what (HeldFor). Into a free hotbar slot; else what she holds moves to a
     * free slot of her pack; with her pack full, hands are swapped, as a player would, only when what she
     * holds is held for nobody.
     */
    private ItemStack fromOffHand(Predicate<ItemStack> what) {
        ItemStack offhand = getItemBySlot(EquipmentSlot.OFFHAND);
        if (!matches(offhand, what)) {
            return ItemStack.EMPTY;
        }
        ItemStack displaced = ItemStack.EMPTY;
        int free = freeSlot(0, HOTBAR);
        if (free >= 0) {
            selected = free;
        } else {
            displaced = inventory.getItem(selected);
            int room = freeSlot(HOTBAR, inventory.getContainerSize());
            if (room >= 0) {
                inventory.setItem(room, displaced);
                displaced = ItemStack.EMPTY;
            } else if (!heldFor().heldForNobody(displaced)) {
                return ItemStack.EMPTY;
            }
        }
        inventory.setItem(selected, offhand);
        setItemSlot(EquipmentSlot.OFFHAND, displaced);
        return offhand;
    }

    /** The first empty slot from {@code from} to {@code to}; in the hotbar, from the one she holds on. */
    private int freeSlot(int from, int to) {
        for (int offset = 0; offset < to - from; offset++) {
            int slot = from == 0 ? (selected + offset) % HOTBAR : from + offset;
            if (inventory.getItem(slot).isEmpty()) {
                return slot;
            }
        }
        return -1;
    }

    private static boolean matches(ItemStack stack, Predicate<ItemStack> what) {
        return !stack.isEmpty() && what.test(stack);
    }

    /** As Inventory.getSuitableHotbarSlot: a free slot from the one she holds on, else one not enchanted. */
    private int suitableHotbarSlot() {
        for (int offset = 0; offset < HOTBAR; offset++) {
            int slot = (selected + offset) % HOTBAR;
            if (inventory.getItem(slot).isEmpty()) {
                return slot;
            }
        }
        for (int offset = 0; offset < HOTBAR; offset++) {
            int slot = (selected + offset) % HOTBAR;
            if (!inventory.getItem(slot).isEnchanted()) {
                return slot;
            }
        }
        return selected;
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                // A villager's pace, so the speeds skills were tuned with carry over.
                .add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    /**
     * She gets about as a player does (ADR 027 §1): through wooden doors and fence gates, which she opens
     * (see PassDoors), and up and down ladders and vines (NpcWalking).
     */
    @Override
    protected PathNavigation createNavigation(Level level) {
        return NpcWalking.navigation(this, level);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        // Not an idle habit: doors and gates are in the way of tasks too.
        goalSelector.addGoal(0, new PassDoors());
        // Running from danger is not an idle habit: it happens during a task too, which is what the
        // tasks expect when they stand still because the NPC is threatened.
        goalSelector.addGoal(1, new PanicGoal(this, 0.75));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Monster.class, 8.0f, 0.6, 0.75));
        goalSelector.addGoal(3, new WhenIdle(new EatWhenHungry()));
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
        builder.define(IN_BATHWEAR, false);
        builder.define(SEAT_FACING, Float.NaN);
        builder.define(OCCASION, Occasion.EVERYDAY.ordinal());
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

    /** Client only: shows the occasion's outfit on her; null goes back to what she wears now. */
    public void previewOccasion(@Nullable Occasion occasion) {
        previewOccasion = occasion;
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

    /** Server only: seated facing this way (degrees), or, with NaN, not seated any more (ADR 035 §1.6). */
    public void seatFacing(float yaw) {
        entityData.set(SEAT_FACING, yaw);
    }

    /** Which way her body faces while seated, if she is. */
    public Optional<Float> seatFacing() {
        float yaw = entityData.get(SEAT_FACING);
        return Float.isNaN(yaw) ? Optional.empty() : Optional.of(yaw);
    }

    /**
     * Seated, her body keeps the seat's facing and only her head turns, up to 90 degrees either side
     * (ADR 035 §1.6); the game's own body control otherwise swings the body round after the head.
     */
    @Override
    protected net.minecraft.world.entity.ai.control.BodyRotationControl createBodyControl() {
        return new net.minecraft.world.entity.ai.control.BodyRotationControl(this) {
            @Override
            public void clientTick() {
                Optional<Float> seated = seatFacing();
                if (seated.isEmpty()) {
                    super.clientTick();
                    return;
                }
                float facing = seated.get();
                setYBodyRot(facing);
                yBodyRotO = facing;
                setYHeadRot(facing + Mth.clamp(Mth.wrapDegrees(getYHeadRot() - facing),
                        -SEATED_HEAD_TURN, SEATED_HEAD_TURN));
            }
        };
    }

    @Override
    public int getMaxHeadYRot() {
        return seatFacing().isPresent() ? (int) SEATED_HEAD_TURN : super.getMaxHeadYRot();
    }

    /** Wearing her bathwear, changed for the bath and not yet back (ADR 034 §1). */
    public boolean inBathwear() {
        return entityData.get(IN_BATHWEAR);
    }

    /**
     * Server only: three seconds standing still, changing (ADR 034 §1); her clothes swap halfway, into her
     * bathwear or out of it. A change already under way is not started again.
     */
    public void beginChange(boolean intoBathwear) {
        if (changeTicks > 0) {
            return;
        }
        changeTicks = CHANGE_TICKS;
        changeInto = intoBathwear;
        getNavigation().stop();
        gesture(NpcGesture.CHANGE);
    }

    /** Whether she is in the middle of changing. */
    public boolean changing() {
        return changeTicks > 0;
    }

    /** One tick of changing: still, and the clothes swap at the halfway point. */
    private void changeStep() {
        if (changeTicks <= 0) {
            return;
        }
        getNavigation().stop();
        changeTicks--;
        if (changeTicks == CHANGE_TICKS / 2) {
            entityData.set(IN_BATHWEAR, changeInto);
        }
    }

    /** Which of her outfits she wears now: the bath's, her sleepwear, swimwear in deep water, or everyday. */
    public Occasion occasion() {
        if (previewOccasion != null) {
            return previewOccasion;
        }
        // The bath flag is set by the bath itself, mid-tick: read straight, the towel is never a tick late.
        if (bathing() || inBathwear()) {
            return Occasion.BATHWEAR;
        }
        int index = entityData.get(OCCASION);
        Occasion[] all = Occasion.values();
        return index >= 0 && index < all.length ? all[index] : Occasion.EVERYDAY;
    }

    /** Water over her waist: deep enough to swim in. */
    private boolean inDeepWater() {
        return isInWater() && getFluidHeight(FluidTags.WATER) > getBbHeight() * 0.5;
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
        food.tick(foodBody, tickCount);
        sprintOrWalk();
        tireFromGoing();
        // Out of the water once the bath is over, however the bath ended.
        if (!NpcActivity.busy(getUUID()) && bathing()) {
            setBathing(false);
        }
        changeStep();
        // Left in her bathwear with nothing to do (the bath called off): she changes back where she is (ADR 034 §1.7).
        if (!NpcActivity.busy(getUUID()) && inBathwear() && !changing()) {
            beginChange(false);
        }
        entityData.set(OCCASION, outfitOccasion.next(bathing() || inBathwear(), isSleeping(), inDeepWater()).ordinal());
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
            case CHANGE -> NpcExpression.NEUTRAL;
            case SHOWER -> NpcExpression.CLOSED;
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
        data.setSelectedSlot(selected);
        data.setFood(food.save());
        data.setExperience(experience);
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
        selected = data.selectedSlot();
        food = NpcFood.load(data.food());
        experience = data.experience();
        // Saves from before her hands were a player's may keep a copy shown in her hand: it was never hers.
        super.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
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
                .triggerableAnim(NpcGesture.EAT.name(), EAT)
                .triggerableAnim(NpcGesture.CHANGE.name(), CHANGE)
                .triggerableAnim(NpcGesture.SHOWER.name(), SHOWER));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }

    /** An idle habit that stands aside while the NPC has a task, so the two never pull against each other. */
    /**
     * As a player tops up (Mineflayer's auto-eat): idle and hungry, or hurt and short of the food that
     * heals her, she eats the best of her own food, as a player eats, taking it in hand and using it.
     * Never food she holds for someone (HeldFor), nor food that does more than feed (golden apples,
     * rotten flesh, chorus fruit, a suspicious stew): those are kept for when someone means her to.
     */
    private final class EatWhenHungry extends Goal {
        EatWhenHungry() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private boolean hungry() {
            return food.foodLevel() < NpcFood.EATS_BELOW || foodBody.hurt() && food.foodLevel() < 18
                    && foodBody.naturalRegeneration();
        }

        /**
         * Food that only feeds, hers to eat: not one with effects, chorus fruit, a suspicious stew, nor a
         * honey bottle (its glass goes only to a player's pockets). Raw food, anything a furnace would cook
         * (raw beef, raw fish, a potato), waits until she is starving (ADR 036 §1); so does what only makes
         * her hungrier (rotten flesh, raw chicken), as a player would. Poison never.
         */
        private boolean wholesome(ItemStack stack) {
            FoodProperties properties = stack.getFoodProperties(PlasticNpc.this);
            if (properties == null || stack.is(Items.CHORUS_FRUIT) || stack.is(Items.SUSPICIOUS_STEW)
                    || stack.is(Items.HONEY_BOTTLE) || !heldFor().ownOne(stack, inventory)) {
                return false;
            }
            boolean starving = food.foodLevel() <= 0;
            if (!starving && level() instanceof ServerLevel server && CookingRecipes.isRawFood(server, stack)) {
                return false;
            }
            return properties.effects().isEmpty() || starving && properties.effects().stream()
                    .allMatch(effect -> effect.effect().is(MobEffects.HUNGER));
        }

        @Override
        public boolean canUse() {
            return !isUsingItem() && hungry() && bestFood().isPresent();
        }

        /** What fills her best without waste: the most saturation among what she has room for, else the least. */
        private Optional<ItemStack> bestFood() {
            int room = NpcFood.MAX_FOOD - food.foodLevel();
            ItemStack best = ItemStack.EMPTY;
            float bestScore = Float.NEGATIVE_INFINITY;
            for (ItemStack stack : inventory.getItems()) {
                if (stack.isEmpty() || !wholesome(stack)) {
                    continue;
                }
                FoodProperties properties = stack.getFoodProperties(PlasticNpc.this);
                float score = properties.nutrition() <= room ? properties.saturation() : -properties.nutrition();
                if (score > bestScore) {
                    bestScore = score;
                    best = stack;
                }
            }
            return best.isEmpty() ? Optional.empty() : Optional.of(best);
        }

        @Override
        public void start() {
            bestFood().ifPresent(choice -> {
                ItemStack held = hold(stack -> ItemStack.isSameItemSameComponents(stack, choice));
                if (!held.isEmpty()) {
                    getNavigation().stop();
                    startUsingItem(InteractionHand.MAIN_HAND);
                    if (rawOrSpoiled(held)) {
                        // Only hunger makes her eat it, and she speaks up about it (ADR 036 §1.6).
                        NpcMoments.ateRawStarving(PlasticNpc.this, held);
                    }
                }
            });
        }

        /** Raw food, or food that only makes her hungrier: what she eats only when starving. */
        private boolean rawOrSpoiled(ItemStack stack) {
            FoodProperties properties = stack.getFoodProperties(PlasticNpc.this);
            return level() instanceof ServerLevel server && CookingRecipes.isRawFood(server, stack)
                    || properties != null && !properties.effects().isEmpty();
        }

        /** While she uses it: a stack emptied under her (a command) ends the meal, rather than freezing her. */
        @Override
        public boolean canContinueToUse() {
            return isUsingItem() && !getUseItem().isEmpty();
        }

        @Override
        public void stop() {
            if (isUsingItem()) {
                stopUsingItem();
            }
        }
    }

    /**
     * As a player passes a door or a gate: one in her way she opens by hand (NpcDoors), and one she opened
     * she closes behind her once she is past it and nobody stands in it. One she did not open she leaves as
     * she found it; one left far behind stays open.
     */
    private final class PassDoors extends Goal {
        /** How near a door or gate on her way must be before she reaches for it: within arm's length. */
        private static final double REACH_SQUARED = 2.25;
        /** Past it by this much, she turns to close it; farther than this, it is no longer hers to close. */
        private static final double PAST_SQUARED = 2.0 * 2.0;
        private static final double LEFT_BEHIND_SQUARED = 8.0 * 8.0;

        /** How long a door that would not open for her is left alone before she tries it again. */
        private static final int REFUSED_TICKS = 100;
        /** Someone this near a door she opened may be coming through: she leaves it open for them. */
        private static final double COMING_THROUGH = 4.0;

        private final java.util.List<BlockPos> opened = new java.util.ArrayList<>();
        /** Doors that would not open for her (a claim), and until when she leaves them be. */
        private final java.util.Map<BlockPos, Long> refused = new java.util.HashMap<>();

        @Override
        public boolean canUse() {
            return !level().isClientSide();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            openWhatIsInTheWay();
            closeWhatIsBehind();
        }

        private void openWhatIsInTheWay() {
            Path path = getNavigation().getPath();
            if (path == null || path.isDone()) {
                return;
            }
            long now = level().getGameTime();
            refused.values().removeIf(until -> until <= now);
            int last = Math.min(path.getNextNodeIndex() + 2, path.getNodeCount());
            for (int index = Math.max(0, path.getNextNodeIndex() - 1); index < last; index++) {
                BlockPos at = path.getNode(index).asBlockPos();
                BlockState state = level().getBlockState(at);
                if (!NpcDoors.inTheWay(level(), at, state, PlasticNpc.this) || NpcDoors.isOpen(state) || refused.containsKey(at)
                        || distanceToSqr(Vec3.atBottomCenterOf(at)) > REACH_SQUARED + 1.0
                        || state.getBlock() instanceof TrapDoorBlock && !upOrDownThrough(path, index)) {
                    continue;
                }
                if (NpcDoors.use(PlasticNpc.this, at)) {
                    opened.add(at.immutable());
                } else {
                    // Asked once, not every tick: protection gave its answer.
                    refused.put(at.immutable(), now + REFUSED_TICKS);
                }
            }
        }

        private void closeWhatIsBehind() {
            opened.removeIf(at -> {
                BlockState state = level().getBlockState(at);
                if (!NpcDoors.byHand(state) || !NpcDoors.isOpen(state)) {
                    return true;
                }
                double away = distanceToSqr(Vec3.atBottomCenterOf(at));
                if (away > LEFT_BEHIND_SQUARED) {
                    return true;
                }
                if (away < PAST_SQUARED || stillOnTheWay(at)) {
                    return false;
                }
                // Nobody, her or anyone, standing in the doorway, and no player near enough to be coming through.
                if (!level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        new net.minecraft.world.phys.AABB(at)).isEmpty()
                        || !level().getEntitiesOfClass(Player.class, new net.minecraft.world.phys.AABB(at)
                                .inflate(COMING_THROUGH), player -> !player.isSpectator()).isEmpty()) {
                    return false;
                }
                NpcDoors.use(PlasticNpc.this, at);
                return true;
            });
        }

        /** Whether her way climbs through this step, from or to the one right above or below it: a hatch, not a floor. */
        private boolean upOrDownThrough(Path path, int index) {
            BlockPos at = path.getNode(index).asBlockPos();
            for (int other = Math.max(0, index - 1); other <= Math.min(path.getNodeCount() - 1, index + 1); other++) {
                BlockPos step = path.getNode(other).asBlockPos();
                if (other != index && step.getX() == at.getX() && step.getZ() == at.getZ()) {
                    return true;
                }
            }
            return false;
        }

        /** Whether her way still goes through it: then it stays open for her. */
        private boolean stillOnTheWay(BlockPos at) {
            Path path = getNavigation().getPath();
            if (path == null || path.isDone()) {
                return false;
            }
            for (int index = path.getNextNodeIndex(); index < path.getNodeCount(); index++) {
                if (path.getNode(index).asBlockPos().equals(at)) {
                    return true;
                }
            }
            return false;
        }
    }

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
