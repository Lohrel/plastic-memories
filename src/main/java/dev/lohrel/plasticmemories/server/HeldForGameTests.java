package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;
import static dev.lohrel.plasticmemories.server.GameTestWorld.tree;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What she holds for whom (ADR 027 §2), across skills, in a world: run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HeldForGameTests {
    private static final int LANDING_TICKS = 10;

    private HeldForGameTests() {
    }

    /** The record lives on the entity: every handle to her, ours or another mod's, sees the same one. */
    @GameTest(template = "empty")
    public static void everyHandleSeesTheSameRecord(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        NpcHandle ours = new PlasticNpcHandle(npc);
        NpcHandle anyMods = new NpcHandle() {
            @Override
            public UUID id() {
                return npc.getUUID();
            }

            @Override
            public net.minecraft.world.entity.Mob entity() {
                return npc;
            }

            @Override
            public net.minecraft.world.Container inventory() {
                return npc.inventory();
            }

            @Override
            public boolean canAssignSkill(ServerPlayer player) {
                return true;
            }

            @Override
            public boolean availableForSkill() {
                return true;
            }

            @Override
            public dev.lohrel.plasticmemories.npc.NpcState stateFor(ServerPlayer player) {
                throw new UnsupportedOperationException();
            }
        };
        helper.assertTrue(ours.heldFor() == anyMods.heldFor() && anyMods.heldFor() == anyMods.heldFor(),
                "a fresh record on each call forgets what she took");
        helper.succeed();
    }

    /** Asked to chop by someone else, she hands over the wood she cut, never the logs she holds for another. */
    @GameTest(template = "empty", timeoutTicks = 20 * 40)
    public static void choppingHandsOverOnlyWhatWasCut(GameTestHelper helper) {
        floor(helper);
        tree(helper, NPC.east(4), 3);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        UUID other = UUID.randomUUID();
        entity.inventory().setItem(0, new ItemStack(Items.OAK_LOG, 4));
        entity.heldFor().took(other, new ItemStack(Items.OAK_LOG, 4), entity.inventory());
        entity.inventory().setItem(1, new ItemStack(Items.IRON_AXE));
        ServerPlayer asker = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "held-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.south(2)));
        asker.moveTo(at.x, at.y, at.z);
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = ChopTask.start(asker, npc, 1L, GameTestWorld.SEARCH_RANGE);
                helper.assertTrue(start.started(), "did not set off: " + start.failure());
                task[0] = start.task();
            } else if (task[0].tick()) {
                int given = asker.getInventory().countItem(Items.OAK_LOG);
                int kept = FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.OAK_LOG));
                helper.assertTrue(given == 3, "the asker has " + given + " logs; the tree had 3");
                helper.assertTrue(kept == 4, "she kept " + kept + " of the 4 held for another");
                // Her own axe (ADR 027 §1) took a point of wear a log, as a player's would.
                int wear = entity.inventory().getItem(1).getDamageValue();
                helper.assertTrue(wear == 3, "her axe took " + wear + " wear for 3 logs");
                helper.succeed();
            }
        });
    }
}
