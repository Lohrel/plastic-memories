package dev.lohrel.plasticmemories.home;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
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

    /** Play, 2026-11-28: sneak-clicking a kitchen's floor from inside it clears the kitchen (it used to miss). */
    @GameTest(template = "empty")
    public static void sneakClickingAKitchensFloorClearsTheKitchen(GameTestHelper helper) {
        helper.setBlock(new BlockPos(6, 0, 6), Blocks.STONE);
        ServerPlayer owner = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "deed-test"));
        // As in play: the home and its kitchen start above the floor; the kitchen is the air of a room.
        Home home = Home.create(UUID.randomUUID(), owner.getUUID(), helper.getLevel().dimension().location().toString(),
                        HomeBox.of(helper.absolutePos(new BlockPos(0, 1, 0)), helper.absolutePos(new BlockPos(39, 10, 39))))
                .withArea(HomeArea.KITCHEN, HomeBox.of(helper.absolutePos(new BlockPos(5, 1, 5)),
                        helper.absolutePos(new BlockPos(8, 2, 8))));
        HomesSavedData.get(helper.getLevel()).put(home);
        ItemStack deed = new ItemStack(NpcEntities.HOME_DEED.get());
        HomeDeedItem.write(deed, new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty()));
        owner.setItemInHand(InteractionHand.MAIN_HAND, deed);
        owner.setShiftKeyDown(true);
        BlockPos floor = helper.absolutePos(new BlockPos(6, 0, 6));

        deed.useOn(new UseOnContext(owner, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));

        Home after = HomesSavedData.get(helper.getLevel()).home(home.id()).orElseThrow();
        helper.assertTrue(after.boxes(HomeArea.KITCHEN).isEmpty(), "the kitchen is still marked");
        helper.assertTrue(HomeDeedItem.read(deed).confirmUntil() == 0, "it asked to delete the home instead");
        helper.succeed();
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
