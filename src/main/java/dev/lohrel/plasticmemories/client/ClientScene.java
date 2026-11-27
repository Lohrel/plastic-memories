package dev.lohrel.plasticmemories.client;

import dev.lohrel.plasticmemories.skill.Place;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What the player and the NPC can see when a message is sent: what is under the crosshair, and
 * the sky. Taken on the client thread at the moment of speaking, and only ever used to tell the
 * dialogue what the NPC is looking at; the server works out its own targets.
 */
record ClientScene(String pointedAt, String sky) {
    private static final double REACH = 64.0;
    /** A name set by command can be any length, and the whole direction is dropped past its limit. */
    private static final int MAX_NAME_LENGTH = 32;

    static ClientScene capture(Minecraft minecraft, UUID npcId) {
        ClientLevel level = minecraft.level;
        Entity camera = minecraft.getCameraEntity();
        if (level == null || camera == null) {
            return new ClientScene("", "");
        }
        return new ClientScene(pointedAt(camera, npcId), sky(level));
    }

    /** The words to add to the NPC's direction for this skill, or empty. */
    String forSkill(SkillId skill, String message) {
        return switch (skill) {
            case LOOK_THERE -> pointedAt.isEmpty() ? "" : "The player is pointing at " + pointedAt + ".";
            case WATCH_SKY -> sky.isEmpty() ? "" : "Above you: " + sky + ".";
            case PET_ANIMAL -> pointedAt.isEmpty() ? "" : "The player is looking at " + pointedAt + ".";
            case SHOW_ME -> "You are taking them to " + Place.of(message).description() + ".";
            default -> "";
        };
    }

    private static String pointedAt(Entity camera, UUID npcId) {
        Vec3 eye = camera.getEyePosition();
        Vec3 view = camera.getViewVector(1.0f);
        HitResult block = camera.pick(REACH, 1.0f, true);
        double reach = block.getType() == HitResult.Type.MISS ? REACH : block.getLocation().distanceTo(eye);
        AABB swept = camera.getBoundingBox().expandTowards(view.scale(reach)).inflate(1.0);
        EntityHitResult creature = ProjectileUtil.getEntityHitResult(camera, eye, eye.add(view.scale(reach)), swept,
                entity -> !entity.getUUID().equals(npcId) && !entity.isSpectator() && entity.isPickable(),
                reach * reach);
        if (creature != null) {
            return describe(creature.getEntity()) + away(creature.getLocation().distanceTo(eye));
        }
        if (block instanceof BlockHitResult hit && block.getType() == HitResult.Type.BLOCK) {
            String name = camera.level().getBlockState(hit.getBlockPos()).getBlock().getName().getString();
            return "a block of " + name.toLowerCase(Locale.ROOT) + away(hit.getLocation().distanceTo(eye));
        }
        return "the open sky";
    }

    private static String describe(Entity entity) {
        // Another player's name is theirs to share, not ours to send to anyone's provider.
        if (entity instanceof Player) {
            return "another player";
        }
        String kind = entity.getType().getDescription().getString().toLowerCase(Locale.ROOT);
        return entity.hasCustomName()
                ? "a " + kind + " called " + shorten(entity.getCustomName().getString())
                : "a " + kind;
    }

    private static String shorten(String name) {
        return name.length() <= MAX_NAME_LENGTH ? name : name.substring(0, MAX_NAME_LENGTH);
    }

    private static String away(double distance) {
        return distance < 3 ? " right next to you" : ", about " + Math.round(distance) + " blocks away";
    }

    /** The weather where the player stands, as ADR 029's marker says it: rain falls as snow in the cold. */
    static String weather(ClientLevel level, BlockPos at) {
        if (!level.isRaining()) {
            return "Clear";
        }
        // Where it does not rain (a desert, the Nether) a storm passes overhead; in the cold it snows.
        return switch (level.getBiome(at).value().getPrecipitationAt(at)) {
            case SNOW -> "Snow";
            case RAIN -> level.isThundering() ? "Thunderstorm" : "Rain";
            case NONE -> "Clear";
        };
    }

    private static String sky(ClientLevel level) {
        long time = level.getDayTime() % 24000L;
        String when;
        if (time >= 22500 || time < 1000) {
            when = "dawn, the sun coming up in the east";
        } else if (time < 11000) {
            when = "daytime, the sun high";
        } else if (time < 13500) {
            when = "sunset, the sun going down in the west";
        } else {
            int phase = level.getMoonPhase();
            when = "night, " + (phase == 0 ? "a full moon" : phase == 4 ? "no moon at all, only stars"
                    : "the moon out and the stars");
        }
        String weather = level.isThundering() ? "a thunderstorm" : level.isRaining() ? "rain" : "a clear sky";
        return when + ", and " + weather;
    }
}
