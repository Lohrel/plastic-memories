package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.npc.Occasion;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** She changes into the outfit for the moment by herself (ADR 032 §3): run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OutfitOccasionGameTests {
    private OutfitOccasionGameTests() {
    }

    /** In water over her waist she wears her swimwear; dry, after a few seconds, her everyday clothes again. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void deepWaterIsSwimwear(GameTestHelper helper) {
        floor(helper);
        // A pool three deep, walled in so she cannot swim out.
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = 0; y < 4; y++) {
                    boolean wall = Math.abs(x) == 2 || Math.abs(z) == 2;
                    helper.setBlock(NPC.offset(x, y, z), wall ? Blocks.STONE : Blocks.WATER);
                }
            }
        }
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC.above());
        helper.assertTrue(npc.occasion() == Occasion.EVERYDAY, "dressed for swimming before any tick");
        helper.succeedWhen(() -> helper.assertTrue(npc.occasion() == Occasion.SWIMWEAR,
                "in deep water she wears " + npc.occasion()));
    }

    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void asleepIsSleepwear(GameTestHelper helper) {
        floor(helper);
        // The game wakes a sleeper whose bed is gone, so she needs a real one.
        helper.setBlock(NPC, Blocks.RED_BED);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC.east());
        BlockPos bed = helper.absolutePos(NPC);
        helper.runAfterDelay(5, () -> npc.startSleeping(bed));
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(npc.occasion() == Occasion.SLEEPWEAR, "asleep she wears " + npc.occasion());
            npc.stopSleeping();
        });
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(npc.occasion() == Occasion.EVERYDAY, "awake she wears " + npc.occasion());
            helper.succeed();
        });
    }
}
