package dev.lohrel.plasticmemories.server;

import static dev.lohrel.plasticmemories.server.GameTestWorld.NPC;
import static dev.lohrel.plasticmemories.server.GameTestWorld.floor;

import com.mojang.authlib.GameProfile;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.entity.NpcFishingHook;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.entity.PlasticNpcHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** FISH as a player fishes (ADR 027 §1), in a world: run by {@code ./gradlew runGameTestServer}. */
@GameTestHolder(PlasticMemories.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FishGameTests {
    private static final int LANDING_TICKS = 10;

    private FishGameTests() {
    }

    /**
     * She casts the game's own hook, held by hands of her own, reels in what bites (the game hears of
     * each catch, as of a player's), and brings it; her rod wears a point a catch, and no hook is left out.
     */
    @GameTest(template = "empty", timeoutTicks = 20 * 90)
    public static void sheCastsTheGamesHookAndReelsInWhatBites(GameTestHelper helper) {
        floor(helper);
        GameTestWorld.pond(helper, NPC.west(3));
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        PlasticNpcHandle npc = new PlasticNpcHandle(entity);
        // Lure III: bites come within seconds, so the test does not wait half a minute a catch.
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.LURE), 3);
        entity.inventory().setItem(0, rod);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fish-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(2)));
        player.moveTo(at.x, at.y, at.z);
        List<Player> fishers = new ArrayList<>();
        Consumer<ItemFishedEvent> heard = event -> {
            if (event.getHookEntity() instanceof NpcFishingHook hook && hook.angler() == entity) {
                fishers.add(event.getEntity());
            }
        };
        NeoForge.EVENT_BUS.addListener(heard);
        NpcTask[] task = new NpcTask[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = FishTask.start(player, npc, 1L);
                helper.assertTrue(start.started(), "fishing did not start: " + start.failure());
                task[0] = start.task();
            } else if (task[0].tick()) {
                NeoForge.EVENT_BUS.unregister(heard);
                helper.assertTrue(fishers.size() == 2, "the game heard of " + fishers.size() + " catches, not 2");
                helper.assertTrue(fishers.stream().allMatch(fisher -> fisher instanceof HandsPlayer),
                        "a catch was not made by her hands");
                helper.assertTrue(GameTestWorld.givenAll(player) >= 2, "she brought " + GameTestWorld.givenAll(player));
                helper.assertTrue(rod.getDamageValue() >= 2, "her rod took " + rod.getDamageValue() + " wear");
                helper.assertTrue(entity.experience() >= 2, "two catches paid her " + entity.experience());
                helper.assertTrue(helper.getLevel().getEntitiesOfClass(NpcFishingHook.class,
                        new AABB(helper.absolutePos(NPC)).inflate(16)).isEmpty(), "her hook was left out");
                helper.succeed();
            }
        });
    }

    /** A client's copy of her hook goes where the server says, not hang where it was cast (no client here: driven by hand). */
    @GameTest(template = "empty")
    public static void herHookIsShownWhereTheServerSaysItIs(GameTestHelper helper) {
        NpcFishingHook hook = new NpcFishingHook(NpcEntities.FISHING_HOOK.get(), helper.getLevel());
        Vec3 cast = helper.absoluteVec(Vec3.atCenterOf(NPC.above(2)));
        Vec3 water = helper.absoluteVec(Vec3.atCenterOf(NPC.west(3)));
        hook.moveTo(cast.x, cast.y, cast.z);
        hook.lerpTo(water.x, water.y, water.z, 0.0f, 0.0f, 3);
        helper.assertTrue(hook.lerpTargetX() == water.x && hook.lerpTargetY() == water.y
                && hook.lerpTargetZ() == water.z, "the server's word on where her hook is was thrown away");
        for (int step = 0; step < 3; step++) {
            hook.followServer();
        }
        helper.assertTrue(hook.position().distanceTo(water) < 1.0e-6,
                "her hook did not get where the server says it is: " + hook.position() + " not " + water);
        helper.succeed();
    }

    /** Asked something else mid-cast, she reels her line in: no hook is left out in the water. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void aCastCancelledMidwayLeavesNoHook(GameTestHelper helper) {
        midCast(helper, (entity, task) -> {
            task.cancel();
            helper.assertTrue(hooks(helper).isEmpty(), "her hook was left out");
            helper.succeed();
        });
    }

    /** Her rod taken from her mid-cast: the hook is gone with it, and the rod comes away unworn. */
    @GameTest(template = "empty", timeoutTicks = 20 * 20)
    public static void herRodTakenMidCastTakesTheHookWithIt(GameTestHelper helper) {
        midCast(helper, (entity, task) -> {
            ItemStack rod = entity.inventory().removeItemNoUpdate(entity.selectedSlot());
            for (int tick = 0; tick < 3; tick++) {
                task.tick();
            }
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(hooks(helper).isEmpty(), "the hook stayed out without her rod");
                helper.assertTrue(rod.getDamageValue() == 0, "the taken rod took " + rod.getDamageValue() + " wear");
                helper.succeed();
            });
        });
    }

    /** Has her cast, then hands her and the task to the check once her hook is in the water. */
    private static void midCast(GameTestHelper helper, java.util.function.BiConsumer<PlasticNpc, NpcTask> check) {
        floor(helper);
        GameTestWorld.pond(helper, NPC.west(3));
        PlasticNpc entity = helper.spawn(NpcEntities.NPC.get(), NPC);
        entity.inventory().setItem(0, new ItemStack(Items.FISHING_ROD));
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "cast-test"));
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(NPC.east(2)));
        player.moveTo(at.x, at.y, at.z);
        NpcTask[] task = new NpcTask[1];
        boolean[] checked = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getTick() < LANDING_TICKS || checked[0]) {
                return;
            }
            if (task[0] == null) {
                TaskStartResult start = FishTask.start(player, new PlasticNpcHandle(entity), 1L);
                helper.assertTrue(start.started(), "fishing did not start: " + start.failure());
                task[0] = start.task();
                return;
            }
            task[0].tick();
            if (!hooks(helper).isEmpty()) {
                checked[0] = true;
                check.accept(entity, task[0]);
            }
        });
    }

    private static List<NpcFishingHook> hooks(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(NpcFishingHook.class, new AABB(helper.absolutePos(NPC)).inflate(16),
                hook -> !hook.isRemoved());
    }
}
