package dev.lohrel.plasticmemories.home;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The home deed in a world (ADR 021), run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HomeDeedGameTests {
    private static final BlockPos NPC = new BlockPos(20, 1, 20);

    private HomeDeedGameTests() {
    }

    /** Right-clicked with the deed by whoever placed her, she lives in the home, and stays in it. */
    @GameTest(template = "empty")
    public static void theDeedHousesHerAndSheStaysHoused(GameTestHelper helper) {
        for (int x = 0; x < 40; x++) {
            for (int z = 0; z < 40; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        ServerPlayer owner = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "deed-test"));
        Home home = Home.create(UUID.randomUUID(), owner.getUUID(), helper.getLevel().dimension().location().toString(),
                HomeBox.of(helper.absolutePos(new BlockPos(0, 0, 0)), helper.absolutePos(new BlockPos(39, 10, 39))));
        HomesSavedData.get(helper.getLevel()).put(home);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.setOwner(owner.getUUID());
        ItemStack deed = new ItemStack(NpcEntities.HOME_DEED.get());
        HomeDeedItem.write(deed, new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty()));
        owner.setItemInHand(InteractionHand.MAIN_HAND, deed);

        deed.getItem().interactLivingEntity(deed, owner, npc, InteractionHand.MAIN_HAND);

        helper.assertTrue(npc.homeId().equals(Optional.of(home.id())), "not housed: " + npc.homeId());
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(npc.homeId().equals(Optional.of(home.id())), "lost her home after two seconds: " + npc.homeId());
            helper.succeed();
        });
    }
}
