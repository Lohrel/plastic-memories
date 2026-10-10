package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.inventory.NpcInventoryMenu;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Her player's inventory (ADR 027 §1), in a world: run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NpcInventoryGameTests {
    private static final int LANDING_TICKS = 10;

    private NpcInventoryGameTests() {
    }

    /** A player's pack: hotbar and main inventory, 36 slots, every one kept through a save. */
    @GameTest(template = "empty")
    public static void herPackHoldsWhatAPlayersDoes(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        helper.assertTrue(npc.inventory().getContainerSize() == 36, "a pack of " + npc.inventory().getContainerSize());
        npc.inventory().setItem(3, new ItemStack(Items.BREAD, 2));
        npc.inventory().setItem(35, new ItemStack(Items.IRON_INGOT, 9));

        CompoundTag saved = npc.saveWithoutId(new CompoundTag());
        PlasticNpc loaded = NpcEntities.NPC.get().create(helper.getLevel());
        loaded.load(saved);

        helper.assertTrue(loaded.inventory().getItem(3).is(Items.BREAD), "slot 3 lost");
        helper.assertTrue(loaded.inventory().getItem(35).getCount() == 9, "slot 35 lost");
        helper.succeed();
    }

    /** What she wears protects her, as it would a player. */
    @GameTest(template = "empty")
    public static void armourProtectsHer(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(npc.getArmorValue() == 6, "armour " + npc.getArmorValue());
            helper.succeed();
        });
    }

    /** Whoever placed her and her home's people may open her things; a stranger may not. */
    @GameTest(template = "empty")
    public static void herPeopleMayOpenHerThingsAStrangerMayNot(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer placer = player(helper, "placer");
        ServerPlayer member = player(helper, "member");
        ServerPlayer stranger = player(helper, "stranger");
        npc.setOwner(placer.getUUID());
        BlockPos corner = NPC.east(3);
        dev.lohrel.plasticmemories.home.Home home = GameTestWorld.home(helper, npc, placer, HomeArea.KITCHEN,
                corner, corner.east());
        dev.lohrel.plasticmemories.home.HomesSavedData.get(helper.getLevel()).put(home.withMember(member.getUUID()));

        helper.assertTrue(NpcInventoryAccess.may(placer, npc), "whoever placed her");
        helper.assertTrue(NpcInventoryAccess.may(member, npc), "her home's people");
        helper.assertTrue(!NpcInventoryAccess.may(stranger, npc), "a stranger");
        helper.succeed();
    }

    /** Shift-clicks go where a player's would: armour onto her, the rest into her pack, and back. */
    @GameTest(template = "empty")
    public static void theMenuMovesThingsLikeAPlayersInventory(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = player(helper, "menu");
        player.getInventory().setItem(9, new ItemStack(Items.IRON_CHESTPLATE));
        player.getInventory().setItem(10, new ItemStack(Items.BREAD, 5));
        NpcInventoryMenu menu = new NpcInventoryMenu(0, player.getInventory(), npc, viewer -> true);

        menu.quickMoveStack(player, menu.playerSlot(9));
        menu.quickMoveStack(player, menu.playerSlot(10));
        helper.assertTrue(npc.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "the chestplate is not on her");
        helper.assertTrue(FoodTransfer.count(npc.inventory(), stack -> stack.is(Items.BREAD)) == 5, "the bread is not in her pack");
        helper.assertTrue(!menu.getSlot(menu.armourSlot(EquipmentSlot.HEAD)).mayPlace(new ItemStack(Items.BREAD)),
                "bread on her head");

        int bread = -1;
        for (int slot = 0; slot < npc.inventory().getContainerSize(); slot++) {
            if (npc.inventory().getItem(slot).is(Items.BREAD)) {
                bread = slot;
            }
        }
        menu.quickMoveStack(player, menu.packSlot(bread));
        helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 5, "the bread did not come back");
        // Where the chest art draws its slots: four rows that touch, then the player's.
        helper.assertTrue(menu.getSlot(menu.packSlot(0)).y == 72, "her hotbar at " + menu.getSlot(menu.packSlot(0)).y);
        helper.assertTrue(menu.getSlot(menu.playerSlot(9)).y == 103, "the player's rows at " + menu.getSlot(menu.playerSlot(9)).y);
        helper.assertTrue(menu.getSlot(menu.playerSlot(0)).y == 161, "the player's hotbar at " + menu.getSlot(menu.playerSlot(0)).y);
        helper.succeed();
    }

    /** While someone has her inventory open she stays put, as a villager does while trading. */
    @GameTest(template = "empty")
    public static void sheStandsStillWhileHerThingsAreOpen(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = player(helper, "viewer");
        NpcInventoryMenu menu = new NpcInventoryMenu(0, player.getInventory(), npc, viewer -> true);
        helper.assertTrue(npc.inventoryOpen(), "she strolls off while it is open");
        menu.removed(player);
        helper.assertTrue(!npc.inventoryOpen(), "still held after it closed");
        helper.succeed();
    }

    /** What she wears wears out, as a player's does. */
    @GameTest(template = "empty")
    public static void herArmourWearsOut(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        helper.runAfterDelay(2, () -> {
            npc.hurt(helper.getLevel().damageSources().cactus(), 4.0f);
            helper.assertTrue(npc.getItemBySlot(EquipmentSlot.CHEST).getDamageValue() > 0, "the chestplate took no wear");
            helper.succeed();
        });
    }

    /** A Home Deed held in the off hand still does its work: the empty main hand does not open her things. */
    @GameTest(template = "empty")
    public static void aDeedInTheOffHandIsNotShadowed(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = player(helper, "deed");
        player.setShiftKeyDown(true);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(NpcEntities.HOME_DEED.get()));
        helper.assertTrue(!npc.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND).consumesAction(),
                "the empty main hand took the click from the deed");
        helper.succeed();
    }

    /** At her death everything she has drops, as a player's does: her pack, what she wears and holds, once. */
    @GameTest(template = "empty")
    public static void sheDropsEverythingWhenSheDies(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.BREAD, 3));
        npc.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        npc.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        npc.inventory().setItem(20, new ItemStack(Items.IRON_AXE));
        npc.hold(stack -> stack.is(Items.IRON_AXE));
        helper.runAfterDelay(LANDING_TICKS, () -> {
            // Even where mobs drop no loot: what she has is hers, not loot (set back at once, tests run together).
            var rule = helper.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT);
            rule.set(false, helper.getLevel().getServer());
            npc.kill();
            rule.set(true, helper.getLevel().getServer());
            helper.runAfterDelay(2, () -> {
                List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                        new AABB(helper.absolutePos(NPC)).inflate(4));
                helper.assertTrue(count(drops, Items.BREAD) == 3, "bread " + count(drops, Items.BREAD));
                helper.assertTrue(count(drops, Items.IRON_CHESTPLATE) == 1, "chestplate " + count(drops, Items.IRON_CHESTPLATE));
                helper.assertTrue(count(drops, Items.SHIELD) == 1, "shield " + count(drops, Items.SHIELD));
                helper.assertTrue(count(drops, Items.IRON_AXE) == 1, "the axe in her hand " + count(drops, Items.IRON_AXE));
                helper.succeed();
            });
        });
    }

    private static int count(List<ItemEntity> drops, net.minecraft.world.item.Item item) {
        return drops.stream().filter(drop -> drop.getItem().is(item)).mapToInt(drop -> drop.getItem().getCount()).sum();
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(2)));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
