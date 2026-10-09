package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.npc.HomeContents;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What she knows of her home (ADR 025), in a world, run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HomeGameTests {
    private HomeGameTests() {
    }

    /** The home's people are told what each area holds and what she carries, largest counts first. */
    @GameTest(template = "empty")
    public static void theHomesPeopleAreToldWhatItHolds(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ChestBlockEntity kitchen = (ChestBlockEntity) helper.getBlockEntity(chest);
        kitchen.setItem(0, new ItemStack(Items.APPLE, 5));
        kitchen.setItem(1, new ItemStack(Items.APPLE, 7));
        kitchen.setItem(2, new ItemStack(Items.BREAD, 3));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.CARROT, 2));
        ServerPlayer owner = player(helper);
        GameTestWorld.home(helper, npc, owner, HomeArea.KITCHEN, chest.west(), chest.east());

        HomeContents known = HomeKnowledge.of(helper.getLevel(), new PlasticNpcHandle(npc), owner);

        helper.assertTrue(known.access() == HomeContents.Access.MEMBER, "expected MEMBER, got " + known.access());
        helper.assertTrue(known.areas().get(HomeArea.KITCHEN).equals(List.of(
                new HomeContents.Stack("minecraft:apple", 12), new HomeContents.Stack("minecraft:bread", 3))),
                "kitchen: " + known.areas().get(HomeArea.KITCHEN));
        helper.assertTrue(known.carried().equals(List.of(new HomeContents.Stack("minecraft:carrot", 2))),
                "carried: " + known.carried());
        helper.succeed();
    }

    /** Someone who does not belong to her home learns only that: nothing of what it holds. */
    @GameTest(template = "empty")
    public static void aStrangerIsNotToldWhatHerHomeHolds(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 9));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        GameTestWorld.home(helper, npc, player(helper), HomeArea.STORAGE, chest.west(), chest.east());

        HomeContents known = HomeKnowledge.of(helper.getLevel(), new PlasticNpcHandle(npc), player(helper));

        helper.assertTrue(known.access() == HomeContents.Access.STRANGER, "expected STRANGER, got " + known.access());
        helper.assertTrue(known.areas().isEmpty(), "a stranger was told: " + known.areas());
        helper.succeed();
    }

    /** Her home in another world is not before her: she says so, and is not told the chests around her. */
    @GameTest(template = "empty")
    public static void aHomeInAnotherWorldIsAway(GameTestHelper helper) {
        floor(helper);
        BlockPos chest = NPC.east(3);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 9));
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer owner = player(helper);
        dev.lohrel.plasticmemories.home.Home elsewhere = dev.lohrel.plasticmemories.home.Home.create(
                        UUID.randomUUID(), owner.getUUID(), "minecraft:the_nether",
                        dev.lohrel.plasticmemories.home.HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(10, 70, 10)))
                .withArea(HomeArea.KITCHEN, dev.lohrel.plasticmemories.home.HomeBox.of(new BlockPos(0, 60, 0),
                        new BlockPos(4, 63, 4)));
        dev.lohrel.plasticmemories.home.HomesSavedData.get(helper.getLevel()).put(elsewhere);
        npc.moveInto(elsewhere);

        HomeContents known = HomeKnowledge.of(helper.getLevel(), new PlasticNpcHandle(npc), owner);
        HomeContents toAStranger = HomeKnowledge.of(helper.getLevel(), new PlasticNpcHandle(npc), player(helper));

        helper.assertTrue(known.access() == HomeContents.Access.AWAY, "expected AWAY, got " + known.access());
        helper.assertTrue(known.areas().isEmpty(), "told of: " + known.areas());
        helper.assertTrue(toAStranger.access() == HomeContents.Access.AWAY,
                "a stranger: expected AWAY (she looks around her), got " + toAStranger.access());
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "home-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(2)));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
