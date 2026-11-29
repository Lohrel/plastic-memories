package dev.lohrel.plasticmemories.npc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * How one of our NPCs looks (ADR 017): its size, the parts it is dressed in, and its sex. Every
 * value is checked where it is made, so an appearance that exists is one the game can draw.
 *
 * @param skin an empty skin means undressed: the game's default player skin is used instead
 */
public record NpcAppearance(
        float height,
        float build,
        String skin,
        String eyes,
        String hair,
        String clothes,
        boolean slimArms,
        boolean chest,
        float chestSize,
        Sex sex,
        String bathwear) {

    public static final int VERSION = 1;
    /** Down to 40%, about a child's size. */
    public static final float MIN_HEIGHT = 0.4f;
    /** 1.8 × 1.1 = 1.98 blocks: the tallest NPC still walks through a door and a two-high tunnel. */
    public static final float MAX_HEIGHT = 1.1f;
    public static final float MIN_BUILD = 0.4f;
    public static final float MAX_BUILD = 1.25f;
    public static final float MIN_CHEST = 0.6f;
    public static final float MAX_CHEST = 1.4f;
    public static final NpcAppearance DEFAULT =
            new NpcAppearance(1.0f, 1.0f, "", "", "", "", false, false, 1.0f, Sex.UNSPECIFIED, "");

    public enum Sex {
        UNSPECIFIED, FEMALE, MALE
    }

    public NpcAppearance {
        height = clamp(height, MIN_HEIGHT, MAX_HEIGHT);
        build = clamp(build, MIN_BUILD, MAX_BUILD);
        chestSize = clamp(chestSize, MIN_CHEST, MAX_CHEST);
        skin = AppearanceParts.known(AppearanceParts.SKINS, skin);
        eyes = AppearanceParts.known(AppearanceParts.EYES, eyes);
        hair = AppearanceParts.known(AppearanceParts.HAIR, hair);
        clothes = AppearanceParts.known(AppearanceParts.CLOTHES, clothes);
        sex = sex == null ? Sex.UNSPECIFIED : sex;
        // Empty is the towel; any clothes, built in or drawn, can be worn in the bath instead.
        bathwear = AppearanceParts.known(AppearanceParts.CLOTHES, bathwear);
    }

    /** Whether anyone has dressed this NPC; if not, it wears one of the game's default skins. */
    public boolean dressed() {
        return !skin.isEmpty();
    }

    /**
     * The parts to stack, bottom first, as paths under textures/npc/. In the bath the bath wear (the
     * towel, unless other was chosen) is worn instead of the clothes: the base skin's underclothes stay
     * underneath either way.
     */
    public List<String> layers(boolean bathing) {
        List<String> layers = new ArrayList<>();
        layers.add("skin/" + skin);
        if (!eyes.isEmpty()) {
            layers.add("eyes/" + eyes);
        }
        if (!hair.isEmpty()) {
            layers.add("hair/" + hair);
        }
        if (bathing) {
            layers.add("clothes/" + (bathwear.isEmpty() ? AppearanceParts.TOWEL : bathwear));
        } else if (!clothes.isEmpty()) {
            layers.add("clothes/" + clothes);
        }
        return List.copyOf(layers);
    }

    public NpcAppearance withSkin(String part) {
        return new NpcAppearance(height, build, part, eyes, hair, clothes, slimArms, chest, chestSize, sex, bathwear);
    }

    public NpcAppearance withHair(String part) {
        return new NpcAppearance(height, build, skin, eyes, part, clothes, slimArms, chest, chestSize, sex, bathwear);
    }

    public NpcAppearance withChest(boolean shown) {
        return new NpcAppearance(height, build, skin, eyes, hair, clothes, slimArms, shown, chestSize, sex, bathwear);
    }

    /** Choosing a sex also sets the chest to that sex's usual default, which can then be changed. */
    public NpcAppearance withSex(Sex chosen) {
        return new NpcAppearance(height, build, skin, eyes, hair, clothes, slimArms, chosen == Sex.FEMALE,
                chestSize, chosen, bathwear);
    }

    /** The same look to the eye: a slider moved and put back lands within half a percent, not on the same float. */
    public boolean sameAs(NpcAppearance other) {
        return close(height, other.height) && close(build, other.build) && close(chestSize, other.chestSize)
                && skin.equals(other.skin) && eyes.equals(other.eyes) && hair.equals(other.hair)
                && clothes.equals(other.clothes) && slimArms == other.slimArms && chest == other.chest
                && sex == other.sex && bathwear.equals(other.bathwear);
    }

    private static boolean close(float a, float b) {
        return Math.abs(a - b) < 0.005f;
    }

    /** What she wears in the bath; empty for the towel. */
    public NpcAppearance withBathwear(String part) {
        return new NpcAppearance(height, build, skin, eyes, hair, clothes, slimArms, chest, chestSize, sex, part);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.putFloat("Height", height);
        tag.putFloat("Build", build);
        tag.putString("Skin", skin);
        tag.putString("Eyes", eyes);
        tag.putString("Hair", hair);
        tag.putString("Clothes", clothes);
        tag.putBoolean("SlimArms", slimArms);
        tag.putBoolean("Chest", chest);
        tag.putFloat("ChestSize", chestSize);
        tag.putString("Sex", sex.name());
        tag.putString("Bathwear", bathwear);
        return tag;
    }

    /** Anything missing or unreadable falls back to the default, rather than failing the NPC's load. */
    public static NpcAppearance load(CompoundTag tag) {
        if (tag.isEmpty()) {
            return DEFAULT;
        }
        return new NpcAppearance(
                tag.contains("Height") ? tag.getFloat("Height") : 1.0f,
                tag.contains("Build") ? tag.getFloat("Build") : 1.0f,
                tag.getString("Skin"), tag.getString("Eyes"), tag.getString("Hair"), tag.getString("Clothes"),
                tag.getBoolean("SlimArms"), tag.getBoolean("Chest"),
                tag.contains("ChestSize") ? tag.getFloat("ChestSize") : 1.0f,
                sexNamed(tag.getString("Sex")),
                // Absent in looks saved before bath wear existed: the towel, as before.
                tag.getString("Bathwear"));
    }

    /** Part names are short (a drawn part's is 34); the cap keeps a hostile packet from sending a novel. */
    private static final int MAX_PART_NAME = 40;

    public static void write(FriendlyByteBuf buffer, NpcAppearance look) {
        buffer.writeFloat(look.height);
        buffer.writeFloat(look.build);
        buffer.writeUtf(look.skin, MAX_PART_NAME);
        buffer.writeUtf(look.eyes, MAX_PART_NAME);
        buffer.writeUtf(look.hair, MAX_PART_NAME);
        buffer.writeUtf(look.clothes, MAX_PART_NAME);
        buffer.writeBoolean(look.slimArms);
        buffer.writeBoolean(look.chest);
        buffer.writeFloat(look.chestSize);
        buffer.writeVarInt(look.sex.ordinal());
        buffer.writeUtf(look.bathwear, MAX_PART_NAME);
    }

    public static NpcAppearance read(FriendlyByteBuf buffer) {
        float height = buffer.readFloat();
        float build = buffer.readFloat();
        String skin = buffer.readUtf(MAX_PART_NAME);
        String eyes = buffer.readUtf(MAX_PART_NAME);
        String hair = buffer.readUtf(MAX_PART_NAME);
        String clothes = buffer.readUtf(MAX_PART_NAME);
        boolean slimArms = buffer.readBoolean();
        boolean chest = buffer.readBoolean();
        float chestSize = buffer.readFloat();
        int sex = buffer.readVarInt();
        String bathwear = buffer.readUtf(MAX_PART_NAME);
        Sex[] sexes = Sex.values();
        return new NpcAppearance(height, build, skin, eyes, hair, clothes, slimArms, chest, chestSize,
                sex >= 0 && sex < sexes.length ? sexes[sex] : Sex.UNSPECIFIED, bathwear);
    }

    private static Sex sexNamed(String name) {
        for (Sex sex : Sex.values()) {
            if (sex.name().equals(name)) {
                return sex;
            }
        }
        return Sex.UNSPECIFIED;
    }

    /** NaN, sent by a broken or hostile client, becomes the normal size (1.0) rather than slipping through. */
    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return 1.0f;
        }
        return Math.clamp(value, min, max);
    }
}
