package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Her experience, earned and dropped as a player's (ADR 027 §1), in a world: run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExperienceGameTests {
    private static final int LANDING_TICKS = 10;

    private ExperienceGameTests() {
    }

    /** Ore broken by her hands pays her its experience, as the orbs would fly to a player: none is left lying. */
    @GameTest(template = "empty", timeoutTicks = 20 * 10)
    public static void oreSheBreaksPaysHerItsExperience(GameTestHelper helper) {
        floor(helper);
        BlockPos ore = NPC.east();
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventoryOpened();
        ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
        entity.inventory().setItem(0, pick);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "ore-test"));
        Digging[] digging = new Digging[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (digging[0] == null) {
                helper.setBlock(ore, Blocks.DIAMOND_ORE);
                digging[0] = new Digging(helper.absolutePos(ore));
            }
            if (digging[0].tick(npc, player, pick, drop -> { }, kept -> { }) == Digging.Step.BROKEN) {
                helper.assertTrue(entity.experience() >= 3, "diamond ore paid her " + entity.experience());
                helper.assertTrue(orbs(helper).isEmpty(), "its experience was left lying as orbs");
                entity.inventoryClosed();
                helper.succeed();
            }
        });
    }

    /**
     * What a furnace kept for its cooking is hers when she takes from it, as a player's taking pops it, and
     * then spent: neither she nor a player who takes from it next is paid for it again.
     */
    @GameTest(template = "empty")
    public static void aFurnacesKeptExperienceIsHersOnce(GameTestHelper helper) {
        floor(helper);
        BlockPos at = NPC.east(2);
        helper.setBlock(at, Blocks.FURNACE);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        AbstractFurnaceBlockEntity furnace = (AbstractFurnaceBlockEntity) helper.getBlockEntity(at);
        var cookedBeef = helper.getLevel().getRecipeManager().byKey(ResourceLocation.withDefaultNamespace("cooked_beef"))
                .orElseThrow();
        for (int meal = 0; meal < 6; meal++) {
            furnace.setRecipeUsed(cookedBeef);
        }
        NpcHands.takeFurnaceExperience(npc, furnace);
        int paid = entity.experience();
        helper.assertTrue(paid >= 2, "six cooked beef paid her " + paid);
        helper.assertTrue(orbs(helper).isEmpty(), "its experience was left lying as orbs");

        NpcHands.takeFurnaceExperience(npc, furnace);
        helper.assertTrue(entity.experience() == paid, "paid again: " + entity.experience() + " after " + paid);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "furnace-test"));
        Vec3 there = helper.absoluteVec(Vec3.atCenterOf(NPC));
        player.moveTo(there.x, there.y, there.z);
        furnace.awardUsedRecipesAndPopExperience(player);
        helper.assertTrue(orbs(helper).isEmpty(), "a player taking from it next is paid for her cooking");
        helper.succeed();
    }

    /** A Mending tool in her hand mends from what she earns before she keeps the rest, as a player's does. */
    @GameTest(template = "empty")
    public static void aMendingToolMendsFromWhatSheEarns(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        axe.enchant(helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING), 1);
        axe.setDamageValue(50);
        entity.inventory().setItem(0, axe);
        entity.giveExperience(10);
        helper.assertTrue(axe.getDamageValue() == 30, "Mending mended " + (50 - axe.getDamageValue()) + ", not 20");
        helper.assertTrue(entity.experience() == 0, "she kept " + entity.experience() + " the mending spent");
        helper.succeed();
    }

    /** An orb that others of its value merged into is paid in full: its value as many times as it stands for. */
    @GameTest(template = "empty")
    public static void aMergedOrbIsPaidInFull(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        Vec3 at = helper.absoluteVec(Vec3.atCenterOf(NPC.east()));
        ExperienceOrb merged = new ExperienceOrb(helper.getLevel(), at.x, at.y, at.z, 5);
        merged.count = 3;
        helper.getLevel().addFreshEntity(merged);
        NpcHands.earn(new PlasticNpcHandle(entity), List.of(merged));
        helper.assertTrue(entity.experience() == 15, "a merged orb of 3 x 5 paid " + entity.experience());
        helper.succeed();
    }

    /** At her death she drops what a player would: seven points a level, at most a hundred. */
    @GameTest(template = "empty", timeoutTicks = 20 * 5)
    public static void sheDropsAPlayersExperienceAtDeath(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        // 100 points: level 7, which a player drops as 49.
        entity.giveExperience(100);
        int[] dropped = {-1};
        // What is dropped, counted as the game counts it: orbs of one value merge, and their count is theirs.
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent> heard =
                event -> {
                    if (event.getEntity() == entity) {
                        dropped[0] = event.getDroppedExperience();
                    }
                };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(heard);
        helper.runAfterDelay(LANDING_TICKS, () -> {
            entity.kill();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(heard);
            helper.assertTrue(dropped[0] == 49, "she dropped " + dropped[0] + " points, not 49");
            helper.assertTrue(!orbs(helper).isEmpty(), "no orbs where she died");
            helper.succeed();
        });
    }

    private static List<ExperienceOrb> orbs(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, new AABB(helper.absolutePos(NPC)).inflate(6));
    }
}
