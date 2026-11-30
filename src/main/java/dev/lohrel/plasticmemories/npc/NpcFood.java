package dev.lohrel.plasticmemories.npc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/**
 * Her food bar (ADR 027 §1), a player's, with the game's own numbers (FoodData): what she does tires her
 * (exhaustion), which spends saturation first, then food; well fed she heals, starving she is hurt, as
 * the difficulty and the regeneration rule say. What healing and hurting do is the body's: see tick.
 */
public final class NpcFood {
    public static final int MAX_FOOD = 20;
    /** Below this she eats when she can, as a player tops up: three drumsticks gone. */
    public static final int EATS_BELOW = 15;
    /** At this or less a player cannot sprint: she is hungry, and says so. */
    public static final int HUNGRY_AT = 6;
    private static final float MAX_EXHAUSTION = 40.0f;
    private static final float MAX_SATURATION = 20.0f;
    private static final float EXHAUSTION_PER_POINT = 4.0f;

    private int foodLevel = MAX_FOOD;
    private float saturation = 5.0f;
    private float exhaustion;
    private int tickTimer;

    /** What healing and hurting mean for the body that eats; and the world's rules. */
    public interface Body {
        Difficulty difficulty();

        boolean naturalRegeneration();

        boolean hurt();

        float health();

        void heal(float amount);

        /** Hurt by hunger, a point at a time. */
        void starve();
    }

    /** The world's difficulty, as far as hunger cares. */
    public enum Difficulty {
        PEACEFUL,
        EASY,
        NORMAL,
        HARD
    }

    public int foodLevel() {
        return foodLevel;
    }

    public float saturation() {
        return saturation;
    }

    public float exhaustion() {
        return exhaustion;
    }

    public boolean needsFood() {
        return foodLevel < MAX_FOOD;
    }

    /** As FoodData.eat: food and saturation, the saturation never more than the food. */
    public void eat(int nutrition, float saturationGained) {
        foodLevel = Mth.clamp(nutrition + foodLevel, 0, MAX_FOOD);
        saturation = Mth.clamp(saturationGained + saturation, 0.0f, foodLevel);
    }

    /** For testing by hand (/plasticnpc hunger): this much food, no saturation, no exhaustion. */
    public void set(int food) {
        foodLevel = Mth.clamp(food, 0, MAX_FOOD);
        saturation = 0.0f;
        exhaustion = 0.0f;
    }

    public void addExhaustion(float amount) {
        exhaustion = Math.min(exhaustion + amount, MAX_EXHAUSTION);
    }

    /**
     * One tick, as FoodData.tick and, in peaceful, as Player.aiStep (health, saturation and food come back
     * by themselves): every 4 points of exhaustion cost a
     * point of saturation, or of food when there is none (never in peaceful); full and saturated she heals
     * quickly, well fed slowly, and starving she is hurt every four seconds, down to 10 health on easy, 1
     * on normal, to death on hard.
     *
     * @param age the body's age in ticks, for peaceful's once-a-second healing
     */
    public void tick(Body body, long age) {
        Difficulty difficulty = body.difficulty();
        if (exhaustion > EXHAUSTION_PER_POINT) {
            exhaustion -= EXHAUSTION_PER_POINT;
            if (saturation > 0.0f) {
                saturation = Math.max(saturation - 1.0f, 0.0f);
            } else if (difficulty != Difficulty.PEACEFUL) {
                foodLevel = Math.max(foodLevel - 1, 0);
            }
        }
        boolean regenerates = body.naturalRegeneration();
        if (regenerates && saturation > 0.0f && body.hurt() && foodLevel >= MAX_FOOD) {
            if (++tickTimer >= 10) {
                float spent = Math.min(saturation, 6.0f);
                body.heal(spent / 6.0f);
                addExhaustion(spent);
                tickTimer = 0;
            }
        } else if (regenerates && foodLevel >= 18 && body.hurt()) {
            if (++tickTimer >= 80) {
                body.heal(1.0f);
                addExhaustion(6.0f);
                tickTimer = 0;
            }
        } else if (foodLevel <= 0) {
            if (++tickTimer >= 80) {
                if (body.health() > 10.0f || difficulty == Difficulty.HARD
                        || body.health() > 1.0f && difficulty == Difficulty.NORMAL) {
                    body.starve();
                }
                tickTimer = 0;
            }
        } else {
            tickTimer = 0;
        }
        if (difficulty == Difficulty.PEACEFUL && regenerates) {
            if (body.hurt() && age % 20 == 0) {
                body.heal(1.0f);
            }
            if (saturation < MAX_SATURATION && age % 20 == 0) {
                saturation += 1.0f;
            }
            if (needsFood() && age % 10 == 0) {
                foodLevel++;
            }
        }
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("foodLevel", foodLevel);
        tag.putFloat("saturation", saturation);
        tag.putFloat("exhaustion", exhaustion);
        tag.putInt("tickTimer", tickTimer);
        return tag;
    }

    /** A save without one (from before her food bar) is a full stomach. */
    public static NpcFood load(CompoundTag tag) {
        NpcFood food = new NpcFood();
        if (tag.contains("foodLevel")) {
            food.foodLevel = Mth.clamp(tag.getInt("foodLevel"), 0, MAX_FOOD);
            food.saturation = Mth.clamp(tag.getFloat("saturation"), 0.0f, food.foodLevel);
            food.exhaustion = Mth.clamp(tag.getFloat("exhaustion"), 0.0f, MAX_EXHAUSTION);
            food.tickTimer = Math.max(0, tag.getInt("tickTimer"));
        }
        return food;
    }
}
