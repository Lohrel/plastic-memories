package dev.lohrel.plasticmemories.npc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * How one of our NPCs looks: its body (ADR 017) and an outfit per occasion (ADR 032). Every value is
 * checked where it is made, so an appearance that exists is one the game can draw.
 *
 * @param skin    an empty skin means undressed: the game's default player skin is used instead
 * @param outfits the occasions she has an outfit for; one left out falls back (see {@link #worn})
 */
public record NpcAppearance(
        float height,
        float build,
        String skin,
        String eyes,
        boolean slimArms,
        boolean chest,
        float chestSize,
        Sex sex,
        Map<Occasion, Outfit> outfits) {

    /** 2: outfits per occasion (ADR 032). 1: one clothes layer, hair and bath wear. */
    public static final int VERSION = 2;
    /** Down to 40%, about a child's size. */
    public static final float MIN_HEIGHT = 0.4f;
    /** 1.8 × 1.1 = 1.98 blocks: the tallest NPC still walks through a door and a two-high tunnel. */
    public static final float MAX_HEIGHT = 1.1f;
    public static final float MIN_BUILD = 0.4f;
    public static final float MAX_BUILD = 1.25f;
    public static final float MIN_CHEST = 0.6f;
    public static final float MAX_CHEST = 1.4f;
    public static final NpcAppearance DEFAULT =
            new NpcAppearance(1.0f, 1.0f, "", "", false, false, 1.0f, Sex.UNSPECIFIED, Map.of());

    public enum Sex {
        UNSPECIFIED, FEMALE, MALE
    }

    public NpcAppearance {
        height = clamp(height, MIN_HEIGHT, MAX_HEIGHT);
        build = clamp(build, MIN_BUILD, MAX_BUILD);
        chestSize = clamp(chestSize, MIN_CHEST, MAX_CHEST);
        skin = AppearanceParts.known(AppearanceParts.SKINS, skin);
        eyes = AppearanceParts.known(AppearanceParts.EYES, eyes);
        sex = sex == null ? Sex.UNSPECIFIED : sex;
        EnumMap<Occasion, Outfit> kept = new EnumMap<>(Occasion.class);
        if (outfits != null) {
            for (Map.Entry<Occasion, Outfit> entry : outfits.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    kept.put(entry.getKey(), entry.getValue());
                }
            }
        }
        // Everyday has nothing to be "as", and an empty Everyday is the same as none.
        Outfit everyday = kept.getOrDefault(Occasion.EVERYDAY, Outfit.EMPTY).withoutAsEveryday();
        if (everyday.parts().isEmpty()) {
            kept.remove(Occasion.EVERYDAY);
        } else {
            kept.put(Occasion.EVERYDAY, everyday);
        }
        outfits = Collections.unmodifiableMap(kept);
    }

    /**
     * A look in the shape of version 1: one clothes layer (worn as Everyday's full outfit), hair, and
     * bath wear (empty for the towel). Loading an old save, and the appearance screen until the wardrobe
     * screen replaces it, go through here.
     */
    public NpcAppearance(float height, float build, String skin, String eyes, String hair, String clothes,
                         boolean slimArms, boolean chest, float chestSize, Sex sex, String bathwear) {
        this(height, build, skin, eyes, slimArms, chest, chestSize, sex, legacyOutfits(hair, clothes, bathwear));
    }

    private static Map<Occasion, Outfit> legacyOutfits(String hair, String clothes, String bathwear) {
        EnumMap<Occasion, Outfit> outfits = new EnumMap<>(Occasion.class);
        outfits.put(Occasion.EVERYDAY, Outfit.EMPTY.with(OutfitSlot.HAIR, hair).with(OutfitSlot.FULL, clothes));
        Outfit bath = bathOutfit(bathwear, Outfit.EMPTY);
        if (bath != null) {
            outfits.put(Occasion.BATHWEAR, bath);
        }
        return outfits;
    }

    /** Bath wear as version 1 had it: a full outfit, with her everyday hair; null (the towel) when empty. */
    private static Outfit bathOutfit(String bathwear, Outfit before) {
        String part = AppearanceParts.known(AppearanceParts.CLOTHES, bathwear);
        if (part.isEmpty()) {
            return null;
        }
        Outfit bath = before.with(OutfitSlot.FULL, part);
        return before.get(OutfitSlot.HAIR).isEmpty() ? bath.with(OutfitSlot.HAIR, Outfit.AS_EVERYDAY) : bath;
    }

    /** Whether anyone has dressed this NPC; if not, it wears one of the game's default skins. */
    public boolean dressed() {
        return !skin.isEmpty();
    }

    /**
     * What she actually wears for the occasion: "as everyday" slots filled in, and an occasion she has
     * no outfit for falling back (ADR 032 §2): Sleepwear to Everyday, Bathwear to the towel and Swimwear
     * to the underclothes, both with her everyday hair. A bath outfit with nothing on the body is the
     * towel too: a bath is never without something on (ADR 017).
     */
    public Outfit worn(Occasion occasion) {
        Outfit everyday = outfits.getOrDefault(Occasion.EVERYDAY, Outfit.EMPTY);
        if (occasion == Occasion.EVERYDAY) {
            return everyday;
        }
        Outfit set = outfits.get(occasion);
        if (set != null) {
            Outfit worn = set.over(everyday);
            boolean bare = worn.get(OutfitSlot.FULL).isEmpty() && worn.get(OutfitSlot.TOP).isEmpty()
                    && worn.get(OutfitSlot.BOTTOM).isEmpty();
            return occasion == Occasion.BATHWEAR && bare ? worn.with(OutfitSlot.FULL, AppearanceParts.TOWEL) : worn;
        }
        Outfit hairOnly = Outfit.EMPTY.with(OutfitSlot.HAIR, everyday.get(OutfitSlot.HAIR));
        return switch (occasion) {
            case SLEEPWEAR -> everyday;
            case BATHWEAR -> hairOnly.with(OutfitSlot.FULL, AppearanceParts.TOWEL);
            default -> hairOnly;
        };
    }

    /**
     * The parts to stack for the occasion, bottom first, as paths under textures/npc/ (a drawn part's
     * folder only says what it is). A full outfit is worn instead of top and bottom. The base skin's
     * underclothes stay underneath whatever is worn.
     */
    public List<String> layers(Occasion occasion) {
        List<String> layers = new ArrayList<>();
        layers.add("skin/" + skin);
        if (!eyes.isEmpty()) {
            layers.add("eyes/" + eyes);
        }
        Outfit worn = worn(occasion);
        boolean full = !worn.get(OutfitSlot.FULL).isEmpty();
        for (OutfitSlot slot : OutfitSlot.values()) {
            String part = worn.get(slot);
            if (part.isEmpty() || full && (slot == OutfitSlot.TOP || slot == OutfitSlot.BOTTOM)) {
                continue;
            }
            layers.add(slot.folder + "/" + part);
        }
        return List.copyOf(layers);
    }

    public NpcAppearance withSkin(String part) {
        return new NpcAppearance(height, build, part, eyes, slimArms, chest, chestSize, sex, outfits);
    }

    public NpcAppearance withEyes(String part) {
        return new NpcAppearance(height, build, skin, part, slimArms, chest, chestSize, sex, outfits);
    }

    public NpcAppearance withSize(float newHeight, float newBuild) {
        return new NpcAppearance(newHeight, newBuild, skin, eyes, slimArms, chest, chestSize, sex, outfits);
    }

    public NpcAppearance withSlimArms(boolean slim) {
        return new NpcAppearance(height, build, skin, eyes, slim, chest, chestSize, sex, outfits);
    }

    public NpcAppearance withChest(boolean shown) {
        return new NpcAppearance(height, build, skin, eyes, slimArms, shown, chestSize, sex, outfits);
    }

    public NpcAppearance withChestSize(float size) {
        return new NpcAppearance(height, build, skin, eyes, slimArms, chest, size, sex, outfits);
    }

    /** Choosing a sex also sets the chest to that sex's usual default, which can then be changed. */
    public NpcAppearance withSex(Sex chosen) {
        return new NpcAppearance(height, build, skin, eyes, slimArms, chosen == Sex.FEMALE, chestSize, chosen,
                outfits);
    }

    /** The occasion's outfit replaced; null takes it away, so it falls back (see {@link #worn}). */
    public NpcAppearance withOutfit(Occasion occasion, Outfit outfit) {
        EnumMap<Occasion, Outfit> next = new EnumMap<>(Occasion.class);
        next.putAll(outfits);
        if (outfit == null) {
            next.remove(occasion);
        } else {
            next.put(occasion, outfit);
        }
        return new NpcAppearance(height, build, skin, eyes, slimArms, chest, chestSize, sex, next);
    }

    /**
     * Every part the look holds, by where: "SKIN", "EYES", and occasion and slot ("EVERYDAY.TOP"), for
     * the occasions she has an outfit for. Empty places and "as everyday" are left out.
     */
    public Map<String, String> partsByPlace() {
        Map<String, String> parts = new java.util.LinkedHashMap<>();
        if (!skin.isEmpty()) {
            parts.put("SKIN", skin);
        }
        if (!eyes.isEmpty()) {
            parts.put("EYES", eyes);
        }
        outfits.forEach((occasion, outfit) -> outfit.parts().forEach((slot, part) -> {
            if (!part.equals(Outfit.AS_EVERYDAY)) {
                parts.put(occasion.name() + "." + slot.name(), part);
            }
        }));
        return parts;
    }

    /** The part at a place partsByPlace names; an unknown place changes nothing. */
    public NpcAppearance withPartAt(String place, String part) {
        if (place.equals("SKIN")) {
            return withSkin(part);
        }
        if (place.equals("EYES")) {
            return withEyes(part);
        }
        int dot = place.indexOf('.');
        try {
            Occasion occasion = Occasion.valueOf(place.substring(0, Math.max(0, dot)));
            OutfitSlot slot = OutfitSlot.valueOf(place.substring(dot + 1));
            return withOutfit(occasion, outfits.getOrDefault(occasion, Outfit.EMPTY).with(slot, part));
        } catch (IllegalArgumentException unknown) {
            return this;
        }
    }

    /** Every part put through {@code change}, in place. */
    public NpcAppearance replaceParts(java.util.function.UnaryOperator<String> change) {
        NpcAppearance look = this;
        for (Map.Entry<String, String> entry : partsByPlace().entrySet()) {
            String next = change.apply(entry.getValue());
            if (!next.equals(entry.getValue())) {
                look = look.withPartAt(entry.getKey(), next);
            }
        }
        return look;
    }

    // The one-clothes-layer view (version 1's), for the appearance screen until the wardrobe screen.

    /** Everyday's hair. */
    public String hair() {
        return worn(Occasion.EVERYDAY).get(OutfitSlot.HAIR);
    }

    /** Everyday's full outfit. */
    public String clothes() {
        return worn(Occasion.EVERYDAY).get(OutfitSlot.FULL);
    }

    /** The one clothes layer an older build can show her in: her full outfit, or else her top. */
    public String olderBuildsClothes() {
        String full = clothes();
        return full.isEmpty() ? worn(Occasion.EVERYDAY).get(OutfitSlot.TOP) : full;
    }

    /** The full outfit she bathes in; empty for the towel. */
    public String bathwear() {
        String part = worn(Occasion.BATHWEAR).get(OutfitSlot.FULL);
        return part.equals(AppearanceParts.TOWEL) ? "" : part;
    }

    public NpcAppearance withHair(String part) {
        return withOutfit(Occasion.EVERYDAY, outfits.getOrDefault(Occasion.EVERYDAY, Outfit.EMPTY)
                .with(OutfitSlot.HAIR, part));
    }

    public NpcAppearance withClothes(String part) {
        return withOutfit(Occasion.EVERYDAY, outfits.getOrDefault(Occasion.EVERYDAY, Outfit.EMPTY)
                .with(OutfitSlot.FULL, part));
    }

    /** What she wears in the bath; empty for the towel. */
    public NpcAppearance withBathwear(String part) {
        Outfit before = outfits.getOrDefault(Occasion.BATHWEAR, Outfit.EMPTY).with(OutfitSlot.FULL, "");
        Outfit bath = bathOutfit(part, before);
        if (bath != null) {
            return withOutfit(Occasion.BATHWEAR, bath);
        }
        // Back to the towel (worn by a bath outfit with nothing on the body). One with nothing left but
        // her everyday hair is the same as none: none, as before the robe was chosen.
        String hair = before.get(OutfitSlot.HAIR);
        boolean likeNone = before.with(OutfitSlot.HAIR, "").parts().isEmpty()
                && (hair.isEmpty() || hair.equals(Outfit.AS_EVERYDAY));
        return withOutfit(Occasion.BATHWEAR, likeNone ? null : before);
    }

    /** The same look to the eye: a slider moved and put back lands within half a percent, not on the same float. */
    public boolean sameAs(NpcAppearance other) {
        return close(height, other.height) && close(build, other.build) && close(chestSize, other.chestSize)
                && skin.equals(other.skin) && eyes.equals(other.eyes) && slimArms == other.slimArms
                && chest == other.chest && sex == other.sex && outfits.equals(other.outfits);
    }

    private static boolean close(float a, float b) {
        return Math.abs(a - b) < 0.005f;
    }

    /**
     * Every occasion and every slot is written, empty ones too: the world's copy is merged over the old
     * one (NpcSaveData), so a slot left out would keep what it held before. Hair, Clothes and Bathwear
     * are version 1's, for an older build to show her by (it cannot change a newer look).
     */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.putFloat("Height", height);
        tag.putFloat("Build", build);
        tag.putString("Skin", skin);
        tag.putString("Eyes", eyes);
        tag.putBoolean("SlimArms", slimArms);
        tag.putBoolean("Chest", chest);
        tag.putFloat("ChestSize", chestSize);
        tag.putString("Sex", sex.name());
        tag.putString("Hair", hair());
        tag.putString("Clothes", olderBuildsClothes());
        tag.putString("Bathwear", bathwear());
        CompoundTag all = new CompoundTag();
        for (Occasion occasion : Occasion.values()) {
            Outfit outfit = outfits.get(occasion);
            CompoundTag one = new CompoundTag();
            one.putBoolean("Set", outfit != null);
            for (OutfitSlot slot : OutfitSlot.values()) {
                one.putString(slot.name(), outfit == null ? "" : outfit.get(slot));
            }
            all.put(occasion.name(), one);
        }
        tag.put("Outfits", all);
        return tag;
    }

    /** Anything missing or unreadable falls back to the default, rather than failing the NPC's load. */
    public static NpcAppearance load(CompoundTag tag) {
        if (tag.isEmpty()) {
            return DEFAULT;
        }
        float height = tag.contains("Height") ? tag.getFloat("Height") : 1.0f;
        float build = tag.contains("Build") ? tag.getFloat("Build") : 1.0f;
        float chestSize = tag.contains("ChestSize") ? tag.getFloat("ChestSize") : 1.0f;
        Sex sex = sexNamed(tag.getString("Sex"));
        if (!tag.contains("Outfits")) {
            // Version 1. Bath wear is absent in looks saved before it existed: the towel, as before.
            return new NpcAppearance(height, build, tag.getString("Skin"), tag.getString("Eyes"),
                    tag.getString("Hair"), tag.getString("Clothes"), tag.getBoolean("SlimArms"),
                    tag.getBoolean("Chest"), chestSize, sex, tag.getString("Bathwear"));
        }
        CompoundTag all = tag.getCompound("Outfits");
        EnumMap<Occasion, Outfit> outfits = new EnumMap<>(Occasion.class);
        for (Occasion occasion : Occasion.values()) {
            CompoundTag one = all.getCompound(occasion.name());
            if (!one.getBoolean("Set")) {
                continue;
            }
            EnumMap<OutfitSlot, String> parts = new EnumMap<>(OutfitSlot.class);
            for (OutfitSlot slot : OutfitSlot.values()) {
                parts.put(slot, one.getString(slot.name()));
            }
            outfits.put(occasion, new Outfit(parts));
        }
        return new NpcAppearance(height, build, tag.getString("Skin"), tag.getString("Eyes"),
                tag.getBoolean("SlimArms"), tag.getBoolean("Chest"), chestSize, sex, outfits);
    }

    /** Part names are short (a drawn part's is 34); the cap keeps a hostile packet from sending a novel. */
    private static final int MAX_PART_NAME = 40;

    public static void write(FriendlyByteBuf buffer, NpcAppearance look) {
        buffer.writeFloat(look.height);
        buffer.writeFloat(look.build);
        buffer.writeUtf(look.skin, MAX_PART_NAME);
        buffer.writeUtf(look.eyes, MAX_PART_NAME);
        buffer.writeBoolean(look.slimArms);
        buffer.writeBoolean(look.chest);
        buffer.writeFloat(look.chestSize);
        buffer.writeVarInt(look.sex.ordinal());
        // A fixed shape, every occasion and slot in order: nothing for a hostile packet to make long.
        for (Occasion occasion : Occasion.values()) {
            Outfit outfit = look.outfits.get(occasion);
            buffer.writeBoolean(outfit != null);
            if (outfit != null) {
                for (OutfitSlot slot : OutfitSlot.values()) {
                    buffer.writeUtf(outfit.get(slot), MAX_PART_NAME);
                }
            }
        }
    }

    public static NpcAppearance read(FriendlyByteBuf buffer) {
        float height = buffer.readFloat();
        float build = buffer.readFloat();
        String skin = buffer.readUtf(MAX_PART_NAME);
        String eyes = buffer.readUtf(MAX_PART_NAME);
        boolean slimArms = buffer.readBoolean();
        boolean chest = buffer.readBoolean();
        float chestSize = buffer.readFloat();
        int sex = buffer.readVarInt();
        EnumMap<Occasion, Outfit> outfits = new EnumMap<>(Occasion.class);
        for (Occasion occasion : Occasion.values()) {
            if (buffer.readBoolean()) {
                EnumMap<OutfitSlot, String> parts = new EnumMap<>(OutfitSlot.class);
                for (OutfitSlot slot : OutfitSlot.values()) {
                    parts.put(slot, buffer.readUtf(MAX_PART_NAME));
                }
                outfits.put(occasion, new Outfit(parts));
            }
        }
        Sex[] sexes = Sex.values();
        return new NpcAppearance(height, build, skin, eyes, slimArms, chest, chestSize,
                sex >= 0 && sex < sexes.length ? sexes[sex] : Sex.UNSPECIFIED, outfits);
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
