package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Her food bar keeps the game's own numbers (FoodData), ADR 027 §1. */
final class NpcFoodTest {
    /** A body for the bar to heal and hurt, in a world of the given difficulty. */
    private static final class TestBody implements NpcFood.Body {
        private final NpcFood.Difficulty difficulty;
        private float health;
        private int starved;

        TestBody(NpcFood.Difficulty difficulty, float health) {
            this.difficulty = difficulty;
            this.health = health;
        }

        @Override
        public NpcFood.Difficulty difficulty() {
            return difficulty;
        }

        @Override
        public boolean naturalRegeneration() {
            return true;
        }

        @Override
        public boolean hurt() {
            return health < 20.0f;
        }

        @Override
        public float health() {
            return health;
        }

        @Override
        public void heal(float amount) {
            health = Math.min(20.0f, health + amount);
        }

        @Override
        public void starve() {
            health -= 1.0f;
            starved++;
        }
    }

    private static void run(NpcFood food, NpcFood.Body body, int ticks) {
        for (int tick = 1; tick <= ticks; tick++) {
            food.tick(body, tick);
        }
    }

    @Test
    void workSpendsSaturationFirstThenFood() {
        NpcFood food = new NpcFood();
        TestBody body = new TestBody(NpcFood.Difficulty.NORMAL, 20.0f);
        food.addExhaustion(4.1f);
        run(food, body, 1);
        assertEquals(4.0f, food.saturation(), 1e-6);
        assertEquals(20, food.foodLevel());

        for (int point = 0; point < 4; point++) {
            food.addExhaustion(4.1f);
            run(food, body, 1);
        }
        food.addExhaustion(4.1f);
        run(food, body, 1);
        assertEquals(0.0f, food.saturation(), 1e-6);
        assertEquals(19, food.foodLevel(), "with no saturation left, food goes");
    }

    /** Full and saturated, she heals fast, spending saturation; well fed, slowly, a point every four seconds. */
    @Test
    void wellFedSheHeals() {
        NpcFood full = new NpcFood();
        TestBody hurt = new TestBody(NpcFood.Difficulty.NORMAL, 10.0f);
        run(full, hurt, 10);
        assertEquals(10.0f + 5.0f / 6.0f, hurt.health(), 1e-4, "saturation heals every half second");
        assertTrue(full.exhaustion() > 0.0f, "healing tires her");

        NpcFood fed = new NpcFood();
        fed.eat(-2, 0.0f);
        fed.addExhaustion(4.1f);
        run(fed, new TestBody(NpcFood.Difficulty.NORMAL, 20.0f), 1);
        TestBody slow = new TestBody(NpcFood.Difficulty.NORMAL, 10.0f);
        run(fed, slow, 79);
        assertEquals(10.0f, slow.health(), 1e-6, "not before four seconds");
        run(fed, slow, 1);
        assertEquals(11.0f, slow.health(), 1e-6);
    }

    /** Starving hurts her every four seconds: down to 10 on easy, 1 on normal, all the way on hard. */
    @Test
    void starvingHurtsHerByDifficulty() {
        assertEquals(10.0f, starveFrom(NpcFood.Difficulty.EASY, 12.0f), 1e-6);
        assertEquals(1.0f, starveFrom(NpcFood.Difficulty.NORMAL, 3.0f), 1e-6);
        assertTrue(starveFrom(NpcFood.Difficulty.HARD, 3.0f) <= 0.0f, "hard starves to death");
    }

    private static float starveFrom(NpcFood.Difficulty difficulty, float health) {
        NpcFood food = new NpcFood();
        food.eat(-20, 0.0f);
        TestBody body = new TestBody(difficulty, health);
        run(food, body, 80 * 20);
        return body.health();
    }

    /** In peaceful she never goes hungry from work, and is fed and healed by the world, as a player is. */
    @Test
    void peacefulFeedsAndHeals() {
        NpcFood food = new NpcFood();
        food.eat(-10, 0.0f);
        TestBody body = new TestBody(NpcFood.Difficulty.PEACEFUL, 15.0f);
        food.addExhaustion(8.5f);
        run(food, body, 100);
        assertEquals(20, food.foodLevel(), "fed back up in peaceful");
        assertTrue(body.health() > 15.0f, "healed in peaceful");
    }

    @Test
    void saturationNeverExceedsFood() {
        NpcFood food = new NpcFood();
        food.eat(-18, 0.0f);
        food.eat(1, 12.0f);
        assertEquals(3, food.foodLevel());
        assertEquals(3.0f, food.saturation(), 1e-6);
    }

    /** Saved and loaded whole; a save from before her food bar is a full stomach. */
    @Test
    void itIsKeptAndAnOldSaveIsFull() {
        NpcFood food = new NpcFood();
        food.eat(-7, 0.0f);
        food.addExhaustion(2.5f);
        NpcFood loaded = NpcFood.load(food.save());
        assertEquals(13, loaded.foodLevel());
        assertEquals(2.5f, loaded.exhaustion(), 1e-6);
        NpcFood fresh = NpcFood.load(new CompoundTag());
        assertEquals(NpcFood.MAX_FOOD, fresh.foodLevel());
        assertEquals(5.0f, fresh.saturation(), 1e-6);
    }

    /** /plasticnpc hunger: the food asked for, kept within the bar, nothing stored up to cushion it. */
    @Test
    void settingTheFoodForTestingLeavesNoSaturation() {
        NpcFood food = new NpcFood();
        food.addExhaustion(3.0f);
        food.set(0);
        assertEquals(0, food.foodLevel());
        assertEquals(0.0f, food.saturation());
        assertEquals(0.0f, food.exhaustion());
        food.set(99);
        assertEquals(NpcFood.MAX_FOOD, food.foodLevel());
    }
}
