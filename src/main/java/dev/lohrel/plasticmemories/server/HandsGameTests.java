package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;
import static dev.lohrel.plasticmemories.server.GameTestWorld.tree;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Her hands are a player's (ADR 027 §1), in a world: run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HandsGameTests {
    private static final int LANDING_TICKS = 10;

    private HandsGameTests() {
    }

    /** Her main hand is the hotbar slot she holds: taking something up moves it there, and it is kept. */
    @GameTest(template = "empty")
    public static void herMainHandIsTheSlotSheHolds(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        npc.inventory().setItem(0, new ItemStack(Items.BREAD, 2));
        npc.inventory().setItem(20, new ItemStack(Items.IRON_AXE));
        helper.assertTrue(npc.getMainHandItem().is(Items.BREAD), "her hand is not her first hotbar slot");

        ItemStack axe = npc.hold(stack -> stack.is(Items.IRON_AXE));
        helper.assertTrue(npc.selectedSlot() == 1 && npc.inventory().getItem(20).isEmpty(),
                "the axe went to slot " + npc.selectedSlot() + ", not the free one beside the bread");
        helper.assertTrue(axe == npc.inventory().getItem(1) && npc.getMainHandItem() == axe,
                "what she holds is not the axe from her pack");

        npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
        helper.assertTrue(npc.inventory().getItem(1).is(Items.STICK), "her hand is not her slot");
        CompoundTag saved = npc.saveWithoutId(new CompoundTag());
        PlasticNpc loaded = NpcEntities.NPC.get().create(helper.getLevel());
        loaded.load(saved);
        helper.assertTrue(loaded.selectedSlot() == 1 && loaded.getMainHandItem().is(Items.STICK),
                "the slot she held was not kept");
        helper.succeed();
    }

    /** As the game's pick-block: with no free hotbar slot, the first one not enchanted makes room. */
    @GameTest(template = "empty")
    public static void aFullHotbarMakesRoomInTheFirstPlainSlot(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.SHARPNESS), 1);
        npc.inventory().setItem(0, sword);
        for (int slot = 1; slot < PlasticNpc.HOTBAR; slot++) {
            npc.inventory().setItem(slot, new ItemStack(Items.DIRT));
        }
        npc.inventory().setItem(30, new ItemStack(Items.IRON_AXE));

        npc.hold(stack -> stack.is(Items.IRON_AXE));

        helper.assertTrue(npc.selectedSlot() == 1 && npc.getMainHandItem().is(Items.IRON_AXE),
                "the axe went to slot " + npc.selectedSlot());
        helper.assertTrue(npc.inventory().getItem(0) == sword, "the enchanted sword was moved");
        helper.assertTrue(npc.inventory().getItem(30).is(Items.DIRT), "the dirt did not take the axe's place");
        helper.succeed();
    }

    /** No axe, no chopping; no rod, no fishing: a tree and water are there, but nothing is conjured. */
    @GameTest(template = "empty")
    public static void withoutHerOwnToolsSheSaysSo(GameTestHelper helper) {
        floor(helper);
        tree(helper, NPC.east(4), 3);
        BlockPos water = NPC.west(4);
        helper.setBlock(water.below(), Blocks.WATER);
        PlasticNpcHandle npc = new PlasticNpcHandle(helper.spawn(NpcEntities.NPC.get(), NPC));
        ServerPlayer player = player(helper, "tools-test");
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult chop = ChopTask.start(player, npc, 1L, GameTestWorld.SEARCH_RANGE);
            helper.assertTrue(!chop.started() && chop.failure() == SkillResultCode.NO_TOOL,
                    "chopping without an axe: " + chop.failure());
            TaskStartResult fish = FishTask.start(player, npc, 2L);
            helper.assertTrue(!fish.started() && fish.failure() == SkillResultCode.NO_TOOL,
                    "fishing without a rod: " + fish.failure());
            helper.succeed();
        });
    }

    /** Food held out to her she takes into her own hand, and eats from there. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void sheTakesTheFoodHeldOutToHerInHand(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ServerPlayer player = player(helper, "hand-test");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 3));
        NpcTask[] task = new NpcTask[1];
        boolean[] held = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = EatTask.start(player, npc, 1L);
                helper.assertTrue(start.started(), "eating did not start: " + start.failure());
                task[0] = start.task();
                return;
            }
            boolean done = task[0].tick();
            held[0] |= entity.getMainHandItem().is(Items.BREAD);
            if (done) {
                helper.assertTrue(held[0], "she never held the bread she ate");
                helper.assertTrue(player.getMainHandItem().getCount() == 2, "the player has "
                        + player.getMainHandItem().getCount());
                helper.assertTrue(FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.BREAD)) == 0,
                        "she kept the bread she was handed");
                helper.succeed();
            }
        });
    }

    /** An axe she holds for someone is theirs: she never chops with it, only with one of her own. */
    @GameTest(template = "empty")
    public static void sheNeverWorksWithAToolSheHoldsForSomeone(GameTestHelper helper) {
        floor(helper);
        tree(helper, NPC.east(4), 3);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ItemStack theirs = new ItemStack(Items.IRON_AXE);
        entity.inventory().setItem(0, theirs);
        entity.heldFor().took(UUID.randomUUID(), theirs, entity.inventory());
        ServerPlayer player = player(helper, "theirs-test");
        helper.runAfterDelay(LANDING_TICKS, () -> {
            TaskStartResult only = ChopTask.start(player, npc, 1L, GameTestWorld.SEARCH_RANGE);
            helper.assertTrue(!only.started() && only.failure() == SkillResultCode.NO_TOOL,
                    "with only someone else's axe: " + only.failure());
            entity.inventory().setItem(20, new ItemStack(Items.STONE_AXE));
            TaskStartResult own = ChopTask.start(player, npc, 2L, GameTestWorld.SEARCH_RANGE);
            helper.assertTrue(own.started(), "with her own axe too: " + own.failure());
            helper.assertTrue(entity.getMainHandItem().is(Items.STONE_AXE), "she took up the axe she holds for them");
            own.task().abortQuietly();
            helper.succeed();
        });
    }

    /** An axe worn out on the tree breaks, as a player's would, and the wood still comes. */
    @GameTest(template = "empty", timeoutTicks = 20 * 40)
    public static void anAxeThatBreaksOnTheTreeStillBringsTheWood(GameTestHelper helper) {
        floor(helper);
        tree(helper, NPC.east(4), 3);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        axe.setDamageValue(axe.getMaxDamage() - 1);
        entity.inventory().setItem(0, axe);
        ServerPlayer player = player(helper, "worn-axe-test");
        until(helper, () -> ChopTask.start(player, npc, 1L, GameTestWorld.SEARCH_RANGE), () -> {
            helper.assertTrue(GameTestWorld.given(player, Items.OAK_LOG) == 3,
                    "the player has " + GameTestWorld.given(player, Items.OAK_LOG) + " of the 3 logs");
            helper.assertTrue(FoodTransfer.count(entity.inventory(), NpcTools::axe) == 0, "the worn-out axe did not break");
        });
    }

    /** A rod worn out on a catch breaks, and she brings what she caught rather than saying she has no rod. */
    @GameTest(template = "empty", timeoutTicks = 20 * 30)
    public static void aRodThatBreaksOnACatchStillBringsIt(GameTestHelper helper) {
        floor(helper);
        for (int dx = 0; dx < 3; dx++) {
            for (int dz = 0; dz < 3; dz++) {
                helper.setBlock(NPC.west(3 + dx).north(1 - dz).below(), Blocks.WATER);
            }
        }
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        // Lure III: a five-second cast, so the test does not wait twenty.
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.LURE), 3);
        rod.setDamageValue(rod.getMaxDamage() - 1);
        entity.inventory().setItem(0, rod);
        ServerPlayer player = player(helper, "worn-rod-test");
        until(helper, () -> FishTask.start(player, npc, 1L), () -> {
            helper.assertTrue(GameTestWorld.givenAll(player) > 0, "she brought nothing of her catch");
            helper.assertTrue(FoodTransfer.count(entity.inventory(), NpcTools::rod) == 0, "the worn-out rod did not break");
        });
    }

    /**
     * An axe in her off hand goes into her pack and her hand; nothing leaves her pack for it, as only her
     * pack is handed from: hands are swapped only with a full pack, and never what she holds for someone.
     */
    @GameTest(template = "empty")
    public static void anAxeInHerOffHandGoesIntoHerPack(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle handle = new PlasticNpcHandle(npc);
        npc.inventory().setItem(0, new ItemStack(Items.BREAD));
        npc.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.IRON_AXE));
        ItemStack axe = handle.hold(NpcTools.ownAxe(handle));
        helper.assertTrue(!axe.isEmpty() && npc.getMainHandItem() == axe && npc.selectedSlot() == 1,
                "the axe is not in the free slot beside the bread");
        helper.assertTrue(npc.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty() && npc.inventory().getItem(0).is(Items.BREAD),
                "the bread left her pack");

        // A full pack, and in her hand logs she holds for someone: they stay where they can be handed over.
        for (int slot = 0; slot < npc.inventory().getContainerSize(); slot++) {
            npc.inventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        ItemStack logs = new ItemStack(Items.OAK_LOG, 3);
        npc.inventory().setItem(npc.selectedSlot(), logs);
        npc.heldFor().took(UUID.randomUUID(), logs, npc.inventory());
        npc.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.IRON_AXE));
        helper.assertTrue(handle.hold(NpcTools.ownAxe(handle)).isEmpty() && npc.getMainHandItem() == logs,
                "someone's logs went to her off hand");

        // Her own dirt in hand instead: with nowhere else for it, hands are swapped.
        npc.inventory().setItem(npc.selectedSlot(), new ItemStack(Items.DIRT, 64));
        ItemStack swapped = handle.hold(NpcTools.ownAxe(handle));
        helper.assertTrue(!swapped.isEmpty() && npc.getMainHandItem() == swapped
                && npc.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.DIRT), "hands were not swapped");
        helper.succeed();
    }

    /** A tool used where it lies (MCA's villagers) wears and breaks just the same. */
    @GameTest(template = "empty")
    public static void wearLandsOnAToolWhereItLies(GameTestHelper helper) {
        floor(helper);
        PlasticNpc npc = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle handle = new PlasticNpcHandle(npc);
        ItemStack worn = new ItemStack(Items.IRON_AXE);
        worn.setDamageValue(worn.getMaxDamage() - 1);
        ItemStack fresh = new ItemStack(Items.STONE_AXE);
        npc.inventory().setItem(20, worn);
        npc.inventory().setItem(21, fresh);

        NpcTools.wear(handle, worn, 1);
        NpcTools.wear(handle, fresh, 2);

        helper.assertTrue(npc.inventory().getItem(20).isEmpty(), "the worn-out axe did not break");
        helper.assertTrue(npc.inventory().getItem(21).getDamageValue() == 2, "the fresh axe took "
                + npc.inventory().getItem(21).getDamageValue());
        helper.succeed();
    }

    /** With no room in her pack for what is held out, she eats it from their hand. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void withAFullPackSheEatsFromTheirHand(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        for (int slot = 0; slot < entity.inventory().getContainerSize(); slot++) {
            entity.inventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        ServerPlayer player = player(helper, "full-pack-test");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 3));
        until(helper, () -> EatTask.start(player, new PlasticNpcHandle(entity), 1L), () -> {
            helper.assertTrue(player.getMainHandItem().getCount() == 2, "the player has " + player.getMainHandItem().getCount());
            helper.assertTrue(FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.DIRT)) == 36 * 64,
                    "her pack changed");
        });
    }

    /** In creative, as when feeding an animal, the food held out stays; she eats the one she was handed. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void aCreativePlayerKeepsWhatTheyHoldOut(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = player(helper, "creative-test");
        player.setGameMode(GameType.CREATIVE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 3));
        until(helper, () -> EatTask.start(player, new PlasticNpcHandle(entity), 1L), () -> {
            helper.assertTrue(player.getMainHandItem().getCount() == 3, "the player has " + player.getMainHandItem().getCount());
            helper.assertTrue(FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.BREAD)) == 0,
                    "she did not eat the bread she was handed");
        });
    }

    /** Food handed to her is hers: eating it leaves what she holds for the player whole. */
    @GameTest(template = "empty", timeoutTicks = 20 * 15)
    public static void eatingWhatSheWasHandedLeavesTheirShare(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        ServerPlayer player = player(helper, "share-test");
        ItemStack theirs = new ItemStack(Items.BREAD, 5);
        entity.inventory().setItem(0, theirs);
        entity.heldFor().took(player.getUUID(), theirs, entity.inventory());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 1));
        until(helper, () -> EatTask.start(player, new PlasticNpcHandle(entity), 1L), () -> {
            int held = entity.heldFor().allowance(player.getUUID(), entity.inventory(), false)
                    .total(stack -> stack.is(Items.BREAD));
            helper.assertTrue(held == 5, "she holds " + held + " of their 5 bread for them");
            helper.assertTrue(FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.BREAD)) == 5,
                    "she ate one of theirs");
        });
    }

    /**
     * She hands things over as a player does: tossed at the player's feet, for them alone, and only once a
     * player's pickup delay has passed; nothing goes straight into their pockets.
     */
    @GameTest(template = "empty")
    public static void whatSheHandsOverIsTossedAtTheirFeet(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ServerPlayer asker = player(helper, "toss-test");
        ServerPlayer passerby = player(helper, "passerby-test");
        ItemStack bread = new ItemStack(Items.BREAD, 3);
        entity.inventory().setItem(0, bread);
        entity.heldFor().took(asker.getUUID(), bread, entity.inventory());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            int tossed = NpcToss.allowed(npc, asker, 3, stack -> stack.is(Items.BREAD),
                    entity.heldFor().allowance(asker.getUUID(), entity.inventory(), false),
                    given -> entity.heldFor().gave(asker.getUUID(), given)).count();
            helper.assertTrue(tossed == 3 && FoodTransfer.count(entity.inventory(), stack -> stack.is(Items.BREAD)) == 0,
                    "tossed " + tossed + " of her 3 bread");
            helper.assertTrue(asker.getInventory().countItem(Items.BREAD) == 0 && GameTestWorld.given(asker, Items.BREAD) == 3,
                    "the bread went into their pockets, or nowhere");
            List<ItemEntity> lying = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    asker.getBoundingBox().inflate(8), drop -> drop.getItem().is(Items.BREAD));
            lying.forEach(drop -> drop.playerTouch(passerby));
            lying.forEach(drop -> drop.playerTouch(asker));
            helper.assertTrue(passerby.getInventory().countItem(Items.BREAD) == 0, "a passer-by took it");
            helper.assertTrue(asker.getInventory().countItem(Items.BREAD) == 0, "picked up before a player's delay");
            helper.runAfterDelay(NpcToss.PICKUP_DELAY + 1, () -> {
                lying.stream().filter(ItemEntity::isAlive).forEach(drop -> drop.playerTouch(asker));
                helper.assertTrue(asker.getInventory().countItem(Items.BREAD) == 3, "the asker could not pick it up");
                helper.succeed();
            });
        });
    }

    /**
     * Only what their pockets have room for she tosses: the rest she keeps, rather than leave it to lie
     * and vanish; with no room at all she gives nothing and says so.
     */
    @GameTest(template = "empty")
    public static void sheTossesOnlyWhatTheirPocketsHaveRoomFor(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ServerPlayer asker = player(helper, "pockets-test");
        for (int slot = 0; slot < 36; slot++) {
            asker.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        asker.getInventory().setItem(5, new ItemStack(Items.BREAD, 62));
        ItemStack bread = new ItemStack(Items.BREAD, 3);
        entity.inventory().setItem(0, bread);
        entity.heldFor().took(asker.getUUID(), bread, entity.inventory());
        helper.runAfterDelay(LANDING_TICKS, () -> {
            NpcToss.Tossed some = NpcToss.allowed(npc, asker, 3, stack -> stack.is(Items.BREAD),
                    entity.heldFor().allowance(asker.getUUID(), entity.inventory(), false),
                    given -> entity.heldFor().gave(asker.getUUID(), given));
            helper.assertTrue(some.count() == 2 && some.full(), "room for 2, tossed " + some.count());
            helper.assertTrue(entity.inventory().getItem(0).getCount() == 1, "she did not keep the one with no room");
            // They pick the two up: now their pockets are full.
            asker.getInventory().setItem(5, new ItemStack(Items.BREAD, 64));
            NpcToss.Tossed none = NpcToss.allowed(npc, asker, 1, stack -> stack.is(Items.BREAD),
                    entity.heldFor().allowance(asker.getUUID(), entity.inventory(), false),
                    given -> entity.heldFor().gave(asker.getUUID(), given));
            helper.assertTrue(none.count() == 0 && none.full(), "no room, yet tossed " + none.count());
            helper.assertTrue(entity.heldFor().allowance(asker.getUUID(), entity.inventory(), false)
                    .total(stack -> stack.is(Items.BREAD)) == 1, "the kept bread is no longer held for them");
            helper.succeed();
        });
    }

    /** What the world will not take (a mod refusing the item) stays in her pack, and is not given. */
    @GameTest(template = "empty")
    public static void aTossTheWorldRefusesStaysHers(GameTestHelper helper) {
        floor(helper);
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        ServerPlayer asker = player(helper, "refused-toss-test");
        ItemStack bread = new ItemStack(Items.BREAD, 3);
        entity.inventory().setItem(0, bread);
        entity.heldFor().took(asker.getUUID(), bread, entity.inventory());
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.EntityJoinLevelEvent> limiter = event -> {
            if (event.getEntity() instanceof ItemEntity item && asker.getUUID().equals(item.getTarget())) {
                event.setCanceled(true);
            }
        };
        helper.runAfterDelay(LANDING_TICKS, () -> {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(limiter);
            NpcToss.Tossed tossed;
            try {
                tossed = NpcToss.allowed(npc, asker, 3, stack -> stack.is(Items.BREAD),
                        entity.heldFor().allowance(asker.getUUID(), entity.inventory(), false),
                        given -> entity.heldFor().gave(asker.getUUID(), given));
            } finally {
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(limiter);
            }
            helper.assertTrue(tossed.count() == 0, "counted as tossed: " + tossed.count());
            helper.assertTrue(entity.inventory().getItem(0).getCount() == 3, "the refused bread is gone");
            helper.assertTrue(entity.heldFor().allowance(asker.getUUID(), entity.inventory(), false)
                    .total(stack -> stack.is(Items.BREAD)) == 3, "recorded as given");
            helper.succeed();
        });
    }

    /** Starts a task once she has landed, ticks it to its end, then checks. */
    private static void until(GameTestHelper helper, Supplier<TaskStartResult> start, Runnable check) {
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult started = start.get();
                helper.assertTrue(started.started(), "the task did not start: " + started.failure());
                task[0] = started.task();
            } else if (task[0].tick()) {
                check.run();
                helper.succeed();
            }
        });
    }

    /** A fake player of its own (tests run side by side), two blocks from her. */
    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(2)));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
