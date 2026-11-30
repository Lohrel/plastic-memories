package dev.lohrel.plasticmemories.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.appearance.ItemKind;
import dev.lohrel.plasticmemories.appearance.Wardrobe;
import dev.lohrel.plasticmemories.appearance.WardrobeItem;
import dev.lohrel.plasticmemories.client.entity.NpcSkins;
import dev.lohrel.plasticmemories.client.parts.ClientWardrobe;
import dev.lohrel.plasticmemories.client.parts.DrawnParts;
import dev.lohrel.plasticmemories.client.parts.LocalParts;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.NpcAppearance.Sex;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import dev.lohrel.plasticmemories.npc.NpcNames;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.Outfit;
import dev.lohrel.plasticmemories.npc.OutfitSlot;
import dev.lohrel.plasticmemories.npc.PaperDoll;
import dev.lohrel.plasticmemories.npc.PartPixels;
import dev.lohrel.plasticmemories.npc.Picture;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.DoubleConsumer;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Dresses one of our NPCs (ADR 032 §8): her body, and an outfit for each occasion, picked from strips of
 * thumbnails of the built-in parts and the player's own wardrobe. She is shown on the left wearing the
 * tab that is open. One Save dresses her; everything else stays on this computer until then.
 */
public final class NpcWardrobeScreen extends Screen {
    /** How a save went: whether the NPC now has the look, and what to tell the player. */
    public record SaveOutcome(Result result, String message) {
        public enum Result { SAVED, NOT_ALLOWED, TOO_FAST, FAILED }

        public boolean saved() {
            return result == Result.SAVED;
        }
    }

    /** Puts a redrawn item's new picture ({@code to}) in place of its old one on other NPCs. */
    @FunctionalInterface
    public interface OthersUpdate {
        void update(List<UUID> npcs, String from, String to, String itemName);
    }

    /** A redraw just saved, waiting to ask about the other NPCs that wear its old picture. */
    private record Redrawn(String from, String to, String itemName, List<UUID> others) {
    }

    private enum Tab {
        BODY("Body", null), EVERYDAY("Everyday", Occasion.EVERYDAY), SLEEPWEAR("Sleep", Occasion.SLEEPWEAR),
        BATHWEAR("Bath", Occasion.BATHWEAR), SWIMWEAR("Swim", Occasion.SWIMWEAR);

        final String label;
        @Nullable
        final Occasion occasion;

        Tab(String label, @Nullable Occasion occasion) {
            this.label = label;
            this.occasion = occasion;
        }
    }

    /** Where a choice goes: the body's skin or eyes, or one slot of the open occasion. */
    private record Place(ItemKind kind, @Nullable OutfitSlot slot) {
        String label() {
            if (slot == null) {
                return kind == ItemKind.SKIN ? "Skin" : "Eyes";
            }
            return switch (slot) {
                case FULL -> "Full outfit";
                case ACCESSORY_1 -> "Accessory 1";
                case ACCESSORY_2 -> "Accessory 2";
                case ACCESSORY_3 -> "Accessory 3";
                default -> capitalised(slot.name());
            };
        }
    }

    /** One choice in a strip: a part, and the player's own item it is when it is one (two may look alike). */
    private record Choice(String part, @Nullable String itemId) {
    }

    /** One thumbnail on screen this frame. */
    private record Cell(int x, int y, Place place, String part, @Nullable String itemId) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + CELL_W && mouseY >= y && mouseY < y + CELL_H;
        }
    }

    private static final int ROW = 26;
    private static final int CELL_W = 14;
    private static final int CELL_H = 24;
    private static final int LABEL_W = 58;
    private static final float PREVIEW_HEIGHT = 1.8f;
    /** How near another NPC must be to be updated with her (the server's reach for dressing). */
    private static final double REACH = 32.0;

    private final Screen parent;
    private final PlasticNpc npc;
    private final boolean canEdit;
    private final BiFunction<NpcAppearance, String, CompletableFuture<SaveOutcome>> save;
    private final Wardrobe wardrobe;
    private final OthersUpdate othersUpdate;
    private final NpcPreview preview = new NpcPreview();
    private final Thumbnails thumbnails = new Thumbnails();
    private final List<Cell> cells = new ArrayList<>();
    /** Each strip's first thumbnail shown, by tab and place, so paging survives a rebuild. */
    private final Map<String, Integer> firstShown = new LinkedHashMap<>();
    private List<WardrobeItem> items = List.of();
    /** Read again when the screen is shown (back from drawing or importing) and after an item changes. */
    private boolean itemsStale = true;
    private NpcAppearance look;
    private NpcAppearance savedLook;
    private String name;
    private String savedName;
    private Tab tab = Tab.EVERYDAY;
    private int scroll;
    private int rowsShown;
    private int rowCount;
    /** The thumbnail last clicked: what the item bar acts on. */
    @Nullable
    private Cell focus;
    private boolean confirmClose;
    /** A save's answer changed what the controls show; they are built again on the next tick, if still open. */
    private boolean refreshControls;
    @Nullable
    private Redrawn askAbout;
    /** The body an import just made, to open in the drawing editor once back here (ADR 032 §10). */
    @Nullable
    private String finishBody;
    /** Items she wears an older picture of, offered for updating at the top of the list. */
    private List<WardrobeItem> outdated = List.of();
    /** The look {@link #outdated} was worked out for: read again only when it or the items change. */
    @Nullable
    private NpcAppearance outdatedFor;
    /** Items whose update was turned down ("Not now"): not offered again while the screen is open. */
    private final java.util.Set<String> declined = new java.util.HashSet<>();
    private String confirmDelete = "";
    private boolean saving;
    private Button saveButton;
    private Component status;

    public NpcWardrobeScreen(Screen parent, PlasticNpc npc, NpcAppearance look, boolean canEdit, Wardrobe wardrobe,
                             BiFunction<NpcAppearance, String, CompletableFuture<SaveOutcome>> save,
                             OthersUpdate othersUpdate) {
        super(Component.literal("Wardrobe"));
        this.parent = parent;
        this.npc = npc;
        this.look = look;
        this.savedLook = look;
        this.canEdit = canEdit;
        this.wardrobe = wardrobe;
        this.save = save;
        this.othersUpdate = othersUpdate;
        this.name = npc.getName().getString();
        this.savedName = name;
        this.status = Component.literal(canEdit ? "Only saved when you press Save"
                : "Read-only: only operators, the host, or whoever placed this NPC can change it");
    }

    @Override
    public void added() {
        super.added();
        itemsStale = true;
    }

    // Layout.

    private int column() {
        return Math.max(width / 2 - 40, 150);
    }

    private int columnWidth() {
        return Math.min(270, width - column() - 8);
    }

    private int listTop() {
        return 30;
    }

    private int listBottom() {
        return height - 52;
    }

    @Override
    protected void init() {
        // Coming back from another screen (or a rebuild) may have replaced the warning.
        confirmClose = false;
        if (itemsStale) {
            itemsStale = false;
            items = ClientWardrobe.sync();
            outdatedFor = null;
        }
        npc.preview(look);
        npc.previewOccasion(tab.occasion == null ? Occasion.EVERYDAY : tab.occasion);
        preview.addSliders(this::addRenderableWidget, 16, height - 50, Math.max(column() - 30, 120) - 16, 20);
        int x = column();
        int w = columnWidth();
        int tabWidth = (w - 4 * 2) / Tab.values().length;
        for (Tab each : Tab.values()) {
            Button button = addRenderableWidget(Button.builder(Component.literal(each.label), pressed -> {
                tab = each;
                scroll = 0;
                focus = null;
                rebuildWidgets();
            }).bounds(x + each.ordinal() * (tabWidth + 2), 6, tabWidth, 20).build());
            button.active = each != tab;
        }
        cells.clear();
        if (outdatedFor != look) {
            outdatedFor = look;
            outdated = canEdit ? wardrobe.outdatedIn(look).stream().filter(item -> !declined.contains(item.id())).toList()
                    : List.of();
        }
        if (!outdated.isEmpty()) {
            String names = outdated.getFirst().name() + (outdated.size() > 1 ? " and " + (outdated.size() - 1) + " more" : "");
            addRenderableWidget(Button.builder(Component.literal("Newer picture of " + names + ": update"),
                            pressed -> {
                                change(wardrobe.upToDate(look));
                                rebuildWidgets();
                            })
                    .bounds(x, listTop(), w, 20)
                    .tooltip(Tooltip.create(Component.literal("You redrew these since she was dressed in them")))
                    .build());
        }
        List<Runnable> rows = tab == Tab.BODY ? bodyRows(x, w) : outfitRows(x, w);
        rowCount = rows.size();
        // Room left above the item bar for the line naming the thumbnail clicked.
        rowsShown = Math.max(1, (listBottom() - listTop() - 36 - bannerHeight()) / ROW);
        scroll = Math.clamp(scroll, 0, Math.max(0, rowCount - rowsShown));
        for (int i = scroll; i < Math.min(rowCount, scroll + rowsShown); i++) {
            rows.get(i).run();
        }
        itemBar(x, w, listBottom() - 22);
        bottomBar(x, w, height - 26);
    }

    private int rowY(int index) {
        return listTop() + bannerHeight() + (index - scroll) * ROW;
    }

    private int bannerHeight() {
        return outdated.isEmpty() ? 0 : 24;
    }

    // The Body tab.

    private List<Runnable> bodyRows(int x, int w) {
        List<Runnable> rows = new ArrayList<>();
        rows.add(() -> {
            EditBox nameBox = new EditBox(font, x, rowY(0), w, 20, Component.literal("Name"));
            // A name tag allows longer names: never cut one just by opening the screen.
            nameBox.setMaxLength(Math.max(NpcNames.MAX_LENGTH, name.length()));
            nameBox.setValue(name);
            nameBox.setResponder(typed -> {
                name = typed;
                confirmClose = false;
                status = Component.literal("Not saved yet");
            });
            nameBox.setTooltip(Tooltip.create(Component.literal("Her name")));
            control(nameBox);
        });
        rows.add(() -> {
            int y = rowY(1);
            control(CycleButton.<Sex>builder(sex -> Component.literal(capitalised(sex.name())))
                    .withValues(Sex.values()).withInitialValue(look.sex())
                    .create(x, y, w / 2 - 2, 20, Component.literal("Sex"), (button, sex) -> {
                        change(look.withSex(sex));
                        // The chest follows the sex: its controls show the new value.
                        rebuildWidgets();
                    }));
            control(CycleButton.<Boolean>builder(slim -> Component.literal(slim ? "Slim" : "Wide"))
                    .withValues(List.of(false, true)).withInitialValue(look.slimArms())
                    .create(x + w / 2 + 2, y, w / 2 - 2, 20, Component.literal("Arms"),
                            (button, slim) -> change(look.withSlimArms(slim))));
        });
        rows.add(() -> control(new Slider(x, rowY(2), w, "Height", look.height(), NpcAppearance.MIN_HEIGHT,
                NpcAppearance.MAX_HEIGHT, value -> change(look.withSize((float) value, look.build())))));
        rows.add(() -> control(new Slider(x, rowY(3), w, "Build", look.build(), NpcAppearance.MIN_BUILD,
                NpcAppearance.MAX_BUILD, value -> change(look.withSize(look.height(), (float) value)))));
        rows.add(() -> {
            int y = rowY(4);
            control(CycleButton.onOffBuilder(look.chest()).create(x, y, w / 2 - 2, 20, Component.literal("Chest"),
                    (button, shown) -> change(look.withChest(shown))));
            control(new Slider(x + w / 2 + 2, y, w / 2 - 2, "Size", look.chestSize(), NpcAppearance.MIN_CHEST,
                    NpcAppearance.MAX_CHEST, value -> change(look.withChestSize((float) value))));
        });
        rows.add(() -> strip(x, rowY(5), w, new Place(ItemKind.SKIN, null)));
        rows.add(() -> strip(x, rowY(6), w, new Place(ItemKind.EYES, null)));
        return rows;
    }

    // The occasion tabs.

    private List<Runnable> outfitRows(int x, int w) {
        Occasion occasion = tab.occasion;
        List<Runnable> rows = new ArrayList<>();
        boolean own = occasion == Occasion.EVERYDAY || look.outfits().containsKey(occasion);
        if (occasion != Occasion.EVERYDAY) {
            rows.add(() -> {
                CycleButton<Boolean> toggle = CycleButton.<Boolean>builder(on -> Component.literal(on
                                ? "Her own " + tab.label.toLowerCase(Locale.ROOT) + " outfit" : fallbackText(occasion)))
                        .withValues(List.of(false, true)).withInitialValue(own).displayOnlyValue()
                        .create(x, rowY(0), w, 20, Component.literal("Outfit"), (button, on) -> {
                            change(look.withOutfit(occasion, on ? startingOutfit(occasion) : null));
                            rebuildWidgets();
                        });
                toggle.setTooltip(Tooltip.create(Component.literal("Off: what she wears without an outfit of her own. "
                        + "On: choose every slot; \"=\" wears her everyday one.")));
                control(toggle);
            });
        }
        if (own) {
            for (OutfitSlot slot : OutfitSlot.values()) {
                int index = rows.size();
                rows.add(() -> strip(x, rowY(index), w, new Place(ItemKind.of(slot), slot)));
            }
        }
        return rows;
    }

    private static String fallbackText(Occasion occasion) {
        return switch (occasion) {
            case SLEEPWEAR -> "Sleeps in her everyday clothes";
            case BATHWEAR -> "Bathes in the towel";
            default -> "Swims in her underclothes";
        };
    }

    /** A new outfit starts as what she wore without one, slots "as everyday" where it kept them. */
    private static Outfit startingOutfit(Occasion occasion) {
        Outfit outfit = Outfit.EMPTY.with(OutfitSlot.HAIR, Outfit.AS_EVERYDAY);
        return switch (occasion) {
            case SLEEPWEAR -> {
                Outfit all = Outfit.EMPTY;
                for (OutfitSlot slot : OutfitSlot.values()) {
                    all = all.with(slot, Outfit.AS_EVERYDAY);
                }
                yield all;
            }
            case BATHWEAR -> outfit.with(OutfitSlot.FULL, AppearanceParts.TOWEL);
            default -> outfit;
        };
    }

    // Strips of thumbnails.

    /** One place's row: its label, then empty, "as everyday", the built-in parts and the player's own. */
    private void strip(int x, int y, int w, Place place) {
        List<Choice> choices = choices(place);
        int cellsX = x + LABEL_W;
        int drawW = 34;
        int perRow = Math.max(1, (w - LABEL_W - drawW - 2 * 12 - 4) / (CELL_W + 2));
        String key = tab + "/" + place;
        int wornAt = 0;
        for (int i = 0; i < choices.size(); i++) {
            if (choices.get(i).part().equals(current(place))) {
                wornAt = i;
                break;
            }
        }
        int first = Math.clamp(firstShown.getOrDefault(key, Math.max(0, wornAt - perRow / 2)),
                0, Math.max(0, choices.size() - perRow));
        firstShown.put(key, first);
        Button back = addRenderableWidget(Button.builder(Component.literal("<"), pressed -> {
            firstShown.put(key, Math.max(0, first - perRow));
            rebuildWidgets();
        }).bounds(cellsX, y + 2, 12, 20).build());
        back.active = first > 0;
        for (int i = 0; i < perRow && first + i < choices.size(); i++) {
            Choice choice = choices.get(first + i);
            cells.add(new Cell(cellsX + 14 + i * (CELL_W + 2), y, place, choice.part(), choice.itemId()));
        }
        Button forward = addRenderableWidget(Button.builder(Component.literal(">"), pressed -> {
            firstShown.put(key, first + perRow);
            rebuildWidgets();
        }).bounds(cellsX + 14 + perRow * (CELL_W + 2), y + 2, 12, 20).build());
        forward.active = first + perRow < choices.size();
        addRenderableWidget(Button.builder(Component.literal("Draw"), pressed -> drawNew(place))
                .bounds(x + w - drawW, y + 2, drawW, 20)
                .tooltip(Tooltip.create(Component.literal("Draw a new " + place.label().toLowerCase(Locale.ROOT)
                        + " for your wardrobe")))
                .build());
    }

    private List<Choice> choices(Place place) {
        // Empty, "as everyday" and the built-in parts first, then the player's own items.
        List<String> choices = new ArrayList<>();
        if (place.kind() == ItemKind.SKIN) {
            choices.add("");
            choices.addAll(AppearanceParts.SKINS);
        } else if (place.kind() == ItemKind.EYES) {
            choices.add("");
            choices.addAll(AppearanceParts.EYES);
        } else {
            choices.add("");
            if (tab.occasion != Occasion.EVERYDAY) {
                choices.add(Outfit.AS_EVERYDAY);
            }
            for (String builtIn : place.slot().builtIn) {
                // The towel is for the bath, where it is also what she wears without bath wear of her own.
                if (!builtIn.equals(AppearanceParts.TOWEL) || tab.occasion == Occasion.BATHWEAR) {
                    choices.add(builtIn);
                }
            }
        }
        List<Choice> all = new ArrayList<>();
        choices.forEach(part -> all.add(new Choice(part, null)));
        for (WardrobeItem item : items) {
            if (item.kind() == place.kind()) {
                all.add(new Choice(item.pixels(), item.id()));
            }
        }
        String worn = current(place);
        if (all.stream().noneMatch(choice -> choice.part().equals(worn))) {
            // Worn but not in this wardrobe: a part someone else drew, or an older picture.
            all.add(new Choice(worn, null));
        }
        return all;
    }

    /** What the place holds now in the look being edited. */
    private String current(Place place) {
        if (place.slot() == null) {
            return place.kind() == ItemKind.SKIN ? look.skin() : look.eyes();
        }
        return look.outfits().getOrDefault(tab.occasion, Outfit.EMPTY).get(place.slot());
    }

    private void choose(Place place, String part) {
        chooseFor(tab.occasion, place, part);
    }

    /** The part on the place, in the occasion's outfit (the body's places have none). */
    private void chooseFor(@Nullable Occasion occasion, Place place, String part) {
        if (place.slot() == null) {
            change(place.kind() == ItemKind.SKIN ? look.withSkin(part) : look.withEyes(part));
        } else {
            change(look.withOutfit(occasion, look.outfits().getOrDefault(occasion, Outfit.EMPTY)
                    .with(place.slot(), part)));
        }
    }

    // The item bar: what the thumbnail last clicked is, and what can be done with it.

    private void itemBar(int x, int w, int y) {
        Optional<WardrobeItem> own = focus == null ? Optional.empty() : ownItem(focus);
        boolean drawable = focus != null && !focus.part().isEmpty() && !focus.part().equals(Outfit.AS_EVERYDAY);
        int fifth = (w - 8) / 5;
        Button edit = addRenderableWidget(Button.builder(Component.literal("Edit"), pressed -> edit())
                .bounds(x, y, fifth, 20)
                .tooltip(Tooltip.create(Component.literal("Your own: redraw it, everywhere it is worn. Built in or "
                        + "someone else's: draw a copy of your own.")))
                .build());
        edit.active = drawable;
        Button rename = addRenderableWidget(Button.builder(Component.literal("Rename"), pressed -> rename())
                .bounds(x + fifth + 2, y, fifth, 20).build());
        rename.active = own.isPresent();
        Button copy = addRenderableWidget(Button.builder(Component.literal("Copy"), pressed -> copy())
                .bounds(x + 2 * (fifth + 2), y, fifth, 20)
                .tooltip(Tooltip.create(Component.literal("A new item of your own with the same picture"))).build());
        copy.active = drawable;
        Button delete = addRenderableWidget(Button.builder(Component.literal("Delete"), pressed -> delete())
                .bounds(x + 3 * (fifth + 2), y, fifth, 20).build());
        delete.active = own.isPresent();
        Button take = addRenderableWidget(Button.builder(Component.literal("Take"), pressed -> take())
                .bounds(x + 4 * (fifth + 2), y, w - 4 * (fifth + 2), 20)
                .tooltip(Tooltip.create(Component.literal("Into my wardrobe: keep this part as an item of your own")))
                .build());
        take.active = drawable && own.isEmpty() && PartPixels.isDrawnId(focus.part())
                && DrawnParts.local(focus.part()).isPresent();
    }

    private Optional<WardrobeItem> ownItem(Cell cell) {
        if (cell.itemId() != null) {
            return items.stream().filter(item -> item.id().equals(cell.itemId())).findFirst();
        }
        return items.stream().filter(item -> item.kind() == cell.place().kind() && item.pixels().equals(cell.part()))
                .findFirst();
    }

    private void bottomBar(int x, int w, int y) {
        int fifth = (w - 8) / 5;
        addRenderableWidget(Button.builder(Component.literal("Outfits"), pressed -> minecraft.setScreen(
                        new SavedListScreen(this, Component.literal("Saved outfits"), new OutfitList())))
                .bounds(x, y, fifth, 20)
                .tooltip(Tooltip.create(Component.literal("Outfits saved on this computer, for any occasion of any NPC")))
                .build());
        addRenderableWidget(Button.builder(Component.literal("Looks"), pressed -> minecraft.setScreen(
                        new SavedListScreen(this, Component.literal("Saved looks"), new LookList())))
                .bounds(x + fifth + 2, y, fifth, 20)
                .tooltip(Tooltip.create(Component.literal("Whole characters, body and every outfit, saved on this computer")))
                .build());
        addRenderableWidget(Button.builder(Component.literal("Import"), pressed -> minecraft.setScreen(
                        new NpcSkinImportScreen(this, npc, preview, look, wardrobe, imported -> {
                            if (canEdit) {
                                change(imported);
                                // A downloaded skin has no body under its clothes: that is finished next.
                                finishBody = imported.skin();
                            } else {
                                status = Component.literal("Imported into your wardrobe; only someone who may "
                                        + "dress this NPC can put it on her.");
                            }
                        })))
                .bounds(x + 2 * (fifth + 2), y, fifth, 20).build());
        saveButton = addRenderableWidget(Button.builder(Component.literal("Save"), pressed -> save())
                .bounds(x + 3 * (fifth + 2), y, fifth, 20)
                .tooltip(Tooltip.create(Component.literal("Dresses her, for everyone")))
                .build());
        saveButton.active = canEdit && !saving;
        addRenderableWidget(Button.builder(Component.literal("Close"), pressed -> onClose())
                .bounds(x + 4 * (fifth + 2), y, w - 4 * (fifth + 2), 20).build());
    }

    // Acting on items.

    private void drawNew(Place place) {
        openEditor(place, blank(place), null, null);
    }

    private void edit() {
        Optional<WardrobeItem> own = ownItem(focus);
        byte[] pixels = pixelsOf(focus.place(), focus.part());
        if (pixels == null) {
            status = Component.literal("That part is not on this computer yet; try again in a moment.");
            return;
        }
        openEditor(focus.place(), pixels, own.map(WardrobeItem::name).orElse(null),
                own.isPresent() ? focus.part() : null);
    }

    private void copy() {
        byte[] pixels = pixelsOf(focus.place(), focus.part());
        if (pixels == null) {
            status = Component.literal("That part is not on this computer yet; try again in a moment.");
            return;
        }
        String base = ownItem(focus).map(WardrobeItem::name).orElse(focus.place().label());
        keep(focus.place(), freeName(focus.place().kind(), base + " copy"), pixels, "Copied");
    }

    private void take() {
        byte[] pixels = DrawnParts.local(focus.part()).orElse(null);
        if (pixels == null) {
            return;
        }
        String from = NpcNames.clean(npc.getName().getString()).orElse("NPC").replaceAll("[^A-Za-z0-9 _-]", "");
        keep(focus.place(), freeName(focus.place().kind(), "From " + from + " " + focus.place().label()), pixels,
                "Taken into your wardrobe");
    }

    /** Saves pixels as a new item of the player's own under the name, and says so. */
    private void keep(Place place, String itemName, byte[] pixels, String what) {
        try {
            LocalParts.save(place.kind().folder, itemName, pixels);
            status = Component.literal(what + " as \"" + itemName + "\".");
            itemsStale = true;
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not save: " + failure.getMessage());
        }
    }

    /** A name like the one given that no part of this kind has yet, cut to what a part name may be. */
    private String freeName(ItemKind kind, String wanted) {
        String base = wanted.length() > LocalParts.MAX_NAME - 3 ? wanted.substring(0, LocalParts.MAX_NAME - 3).strip()
                : wanted;
        String candidate = base;
        for (int n = 2; exists(kind, candidate); n++) {
            candidate = base + " " + n;
        }
        return candidate;
    }

    private static boolean exists(ItemKind kind, String partName) {
        return LocalParts.list(kind.folder).stream().anyMatch(part -> part.name().equalsIgnoreCase(partName));
    }

    private void rename() {
        WardrobeItem item = ownItem(focus).orElseThrow();
        minecraft.setScreen(new NamePromptScreen(this, Component.literal("New name for \"" + item.name() + "\""),
                item.name(), LocalParts.MAX_NAME, to -> {
                    try {
                        LocalParts.rename(item.kind().folder, item.name(), to);
                        status = Component.literal("Renamed \"" + item.name() + "\" to \"" + to + "\".");
                        return Optional.empty();
                    } catch (IOException | IllegalArgumentException failure) {
                        return Optional.of("Could not rename: " + failure.getMessage());
                    }
                }));
    }

    private void delete() {
        WardrobeItem item = ownItem(focus).orElseThrow();
        if (!item.id().equals(confirmDelete)) {
            confirmDelete = item.id();
            status = Component.literal("Press Delete again to delete \"" + item.name() + "\" from your wardrobe. "
                    + "NPCs and saved looks wearing it keep it.");
            return;
        }
        try {
            LocalParts.delete(item.kind().folder, item.name());
            status = Component.literal("Deleted \"" + item.name() + "\".");
            confirmDelete = "";
            focus = null;
            itemsStale = true;
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not delete: " + failure.getMessage());
        }
    }

    /** Where a new drawing starts: a plain skin for the skin, empty for the rest. */
    @Nullable
    private static byte[] blank(Place place) {
        return place.kind() == ItemKind.SKIN ? NpcSkins.pixelsOf("skin/" + AppearanceParts.SKINS.get(0)) : null;
    }

    @Nullable
    private static byte[] pixelsOf(Place place, String part) {
        return PartPixels.isDrawnId(part) ? DrawnParts.local(part).orElse(null)
                : NpcSkins.pixelsOf(place.kind().folder + "/" + part);
    }

    /**
     * The drawing goes on the place it was drawn for, once saved, and becomes a wardrobe item. Redrawing
     * one of the player's items ({@code redrawing}, its old picture) puts the new one everywhere she wore it.
     */
    private void openEditor(Place place, @Nullable byte[] start, @Nullable String startName, @Nullable String redrawing) {
        minecraft.setScreen(editor(place, start, startName, redrawing));
    }

    private NpcPartEditorScreen editor(Place place, @Nullable byte[] start, @Nullable String startName,
                                       @Nullable String redrawing) {
        Occasion drawnFor = tab.occasion;
        Occasion shownIn = drawnFor == null ? Occasion.EVERYDAY : drawnFor;
        return new NpcPartEditorScreen(this, npc, preview, look, place.kind().folder, shownIn,
                place.slot(), start, startName, (id, savedName, copy) -> {
                    focus = new Cell(0, 0, place, id, null);
                    if (canEdit && redrawing != null && !copy) {
                        change(look.replaceParts(part -> part.equals(redrawing) ? id : part));
                        List<UUID> others = othersWearing(redrawing);
                        if (!others.isEmpty() && !redrawing.equals(id)) {
                            // Asked once back here: the editor still has to hand the screen back.
                            askAbout = new Redrawn(redrawing, id, savedName, others);
                        }
                    } else if (canEdit) {
                        chooseFor(drawnFor, place, id);
                    } else {
                        status = Component.literal("Saved in your wardrobe; only someone who may dress this NPC "
                                + "can put it on her.");
                    }
                });
    }

    // Saving and closing.

    private void save() {
        saving = true;
        confirmClose = false;
        saveButton.active = false;
        status = Component.literal("Saving…");
        boolean renaming = !name.equals(savedName);
        // The server keeps her name when the new one cannot be one; say so rather than just "Saved".
        String keptName = renaming && NpcNames.clean(name).isEmpty()
                ? " Her name was kept: a name is 1 to " + NpcNames.MAX_LENGTH + " plain characters." : "";
        NpcAppearance sent = look;
        String sentName = name;
        save.apply(sent, renaming ? sentName : "").whenComplete((outcome, failure) -> {
            saving = false;
            confirmClose = false;
            saveButton.active = canEdit;
            if (failure == null && outcome.saved()) {
                savedLook = sent;
                savedName = renaming ? NpcNames.clean(sentName).orElse(savedName) : savedName;
                if (name.equals(sentName) && !name.equals(savedName)) {
                    // The name she has now (tidied, or the old one kept): shown, so it is not taken for a change.
                    name = savedName;
                    refreshControls = true;
                }
            }
            status = Component.literal(failure != null ? "Not saved: something went wrong, try again."
                    : outcome.saved() ? outcome.message() + keptName : outcome.message());
        });
    }

    private void change(NpcAppearance next) {
        look = next;
        npc.preview(look);
        confirmClose = false;
        status = Component.literal("Not saved yet");
    }

    /** Every setting is shown; only a player who may change the look can use it. */
    private void control(AbstractWidget widget) {
        widget.active = canEdit;
        addRenderableWidget(widget);
    }

    /** Whether Close would lose something: a look or a name she does not have yet. */
    private boolean unsaved() {
        return canEdit && (!look.sameAs(savedLook) || !name.equals(savedName));
    }

    /** Escape comes here too: changes are only thrown away when asked twice. */
    @Override
    public void onClose() {
        // A save on its way is not lost by leaving: it carries on and the NPC changes when it lands.
        if (unsaved() && !saving && !confirmClose) {
            confirmClose = true;
            status = Component.literal("Not saved. Press Save to dress her, or Close again to throw the changes away.");
            return;
        }
        minecraft.setScreen(parent);
    }

    /** However the screen goes, the preview goes with it, and the thumbnails' textures. */
    @Override
    public void removed() {
        npc.preview(null);
        npc.previewOccasion(null);
        thumbnails.release();
        super.removed();
    }

    // Input and drawing.

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (Cell cell : cells) {
            if (cell.contains(mouseX, mouseY)) {
                focus = cell;
                confirmDelete = "";
                if (canEdit) {
                    choose(cell.place(), cell.part());
                }
                rebuildWidgets();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= column() && mouseY >= listTop() && mouseY < listBottom() - 24 && rowCount > rowsShown) {
            scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, rowCount - rowsShown);
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, 16, 12, 0xFFFFFF);
        int right = Math.max(column() - 30, 120);
        int top = 30;
        int bottom = height - 54;
        // Sized so the tallest NPC fills the box; a shorter one shows as shorter, as it would in the world.
        int scale = Math.max(20, (int) ((bottom - top) * 0.9f / (PREVIEW_HEIGHT * NpcAppearance.MAX_HEIGHT)));
        float centre = 0.0625f + (PREVIEW_HEIGHT * look.height() - npc.getBbHeight()) / 2;
        preview.render(graphics, 16, top, right, bottom, scale, centre, npc);
        graphics.drawString(font, status, 16, height - 20, 0xA0A0A0);
        drawLabels(graphics);
        Cell hovered = null;
        for (Cell cell : cells) {
            drawCell(graphics, cell);
            if (cell.contains(mouseX, mouseY)) {
                hovered = cell;
            }
        }
        if (focus != null) {
            graphics.drawString(font, focusText(), column(), listBottom() - 34, 0xE0E0E0);
        }
        if (rowCount > rowsShown) {
            graphics.drawString(font, "scroll for more", column() + columnWidth() - font.width("scroll for more"),
                    listBottom() - 34, 0x707070);
        }
        if (hovered != null) {
            graphics.renderTooltip(font, Component.literal(partName(hovered.place(), hovered.part())), mouseX, mouseY);
        }
    }

    private void drawLabels(GuiGraphics graphics) {
        List<Place> shown = new ArrayList<>();
        for (Cell cell : cells) {
            if (!shown.contains(cell.place())) {
                shown.add(cell.place());
                graphics.drawString(font, cell.place().label(), column(), cell.y() + 8, 0xC0C0C0);
            }
        }
    }

    private void drawCell(GuiGraphics graphics, Cell cell) {
        boolean worn = cell.part().equals(current(cell.place()));
        boolean focused = focus != null && focus.place().equals(cell.place()) && focus.part().equals(cell.part())
                && (focus.itemId() == null || focus.itemId().equals(cell.itemId()));
        int border = worn ? 0xFFFFFFFF : focused ? 0xFFA0A0A0 : 0xFF303030;
        graphics.fill(cell.x() - 1, cell.y() - 1, cell.x() + CELL_W + 1, cell.y() + CELL_H + 1, border);
        graphics.fill(cell.x(), cell.y(), cell.x() + CELL_W, cell.y() + CELL_H, 0xFF202020);
        if (cell.part().isEmpty() || cell.part().equals(Outfit.AS_EVERYDAY)) {
            String mark = cell.part().isEmpty() ? "-" : "=";
            graphics.drawCenteredString(font, mark, cell.x() + CELL_W / 2, cell.y() + 8, 0xC0C0C0);
            return;
        }
        thumbnails.get(thumbnailLayers(cell), look.slimArms()).ifPresent(texture -> graphics.blit(texture, cell.x() + 1, cell.y(),
                CELL_W - 2, CELL_H, 0, 0, PaperDoll.WIDTH, PaperDoll.HEIGHT, PaperDoll.WIDTH, PaperDoll.HEIGHT));
    }

    /** Her own skin and eyes with the part on: an NPC wearing it, not the part alone. */
    private List<String> thumbnailLayers(Cell cell) {
        List<String> layers = new ArrayList<>();
        String skin = cell.place().kind() == ItemKind.SKIN ? cell.part() : look.skin();
        String eyes = cell.place().kind() == ItemKind.EYES ? cell.part() : look.eyes();
        if (!skin.isEmpty()) {
            layers.add("skin/" + skin);
        }
        if (!eyes.isEmpty()) {
            layers.add("eyes/" + eyes);
        }
        if (cell.place().slot() != null) {
            layers.add(cell.place().kind().folder + "/" + cell.part());
        }
        return layers;
    }

    private String focusText() {
        return focus.place().label() + ": " + partName(focus.place(), focus.part());
    }

    private String partName(Place place, String part) {
        if (part.isEmpty()) {
            return place.kind() == ItemKind.SKIN ? "the game's default skin" : "none";
        }
        if (part.equals(Outfit.AS_EVERYDAY)) {
            return "as everyday";
        }
        if (!PartPixels.isDrawnId(part)) {
            return capitalised(part.replace('_', ' ')) + " (built in)";
        }
        return items.stream().filter(item -> item.pixels().equals(part)).findFirst().map(WardrobeItem::name)
                .orElseGet(() -> wardrobe.itemWearing(part).map(item -> item.name() + " (older picture)")
                        .orElse("Drawn by someone else"));
    }

    /** The other NPCs in reach of this player that wear the picture. */
    private List<UUID> othersWearing(String part) {
        if (minecraft.level == null || minecraft.player == null) {
            return List.of();
        }
        List<UUID> others = new ArrayList<>();
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof PlasticNpc other && other != npc && other.distanceToSqr(minecraft.player) <= REACH * REACH
                    && other.appearance().partsByPlace().containsValue(part)) {
                others.add(other.getUUID());
            }
        }
        return others;
    }

    /** Only while the screen is shown: a rebuild after it closed would put the preview back on her. */
    @Override
    public void tick() {
        super.tick();
        if (finishBody != null) {
            String body = finishBody;
            finishBody = null;
            byte[] pixels = DrawnParts.local(body).orElse(null);
            Optional<WardrobeItem> item = items.stream().filter(each -> each.pixels().equals(body)).findFirst();
            if (pixels != null && item.isPresent()) {
                tab = Tab.BODY;
                Place skin = new Place(ItemKind.SKIN, null);
                focus = new Cell(0, 0, skin, body, item.get().id());
                minecraft.setScreen(editor(skin, pixels, item.get().name(), body).withHint("Her body: paint skin and "
                        + "underclothes where the clothes were. The clothes show faded over it."));
                return;
            }
            status = Component.literal("Imported. Finish her body by hand: on the Body tab, click her skin and Edit.");
        }
        if (askAbout != null) {
            Redrawn redrawn = askAbout;
            askAbout = null;
            int count = redrawn.others().size();
            minecraft.setScreen(new UpdateQuestionScreen(this, Component.literal(count + " other NPC"
                    + (count == 1 ? "" : "s") + " nearby wear" + (count == 1 ? "s" : "") + " \"" + redrawn.itemName()
                    + "\". Update them too? Updating saves each of them now."), answer -> {
                switch (answer) {
                    case ALL -> othersUpdate.update(redrawn.others(), redrawn.from(), redrawn.to(), redrawn.itemName());
                    case NOT_NOW -> {
                        wardrobe.itemWearing(redrawn.to()).ifPresent(item -> declined.add(item.id()));
                        change(look.replaceParts(part -> part.equals(redrawn.to()) ? redrawn.from() : part));
                    }
                    default -> { }
                }
            }));
            return;
        }
        if (refreshControls) {
            refreshControls = false;
            rebuildWidgets();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String capitalised(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.isEmpty() ? lower : Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    // Saved outfits and saved looks, for SavedListScreen.

    private final class OutfitList implements SavedListScreen.Kind {
        /** The outfit of the open tab, or Everyday's from the Body tab. */
        private Occasion occasion() {
            return tab.occasion == null ? Occasion.EVERYDAY : tab.occasion;
        }

        @Override
        public List<String> names() {
            return wardrobe.outfits().stream().map(Wardrobe.SavedOutfit::name).toList();
        }

        @Override
        public boolean exists(String saved) {
            return wardrobe.outfitExists(saved);
        }

        @Override
        public boolean canSave(String saved) {
            return wardrobe.outfitExists(saved) || wardrobe.outfits().size() < Wardrobe.MAX_SAVED;
        }

        @Override
        public void save(String saved) throws IOException {
            wardrobe.saveOutfit(saved, look.outfits().getOrDefault(occasion(), look.worn(occasion())));
        }

        @Override
        public void rename(String from, String to) throws IOException {
            wardrobe.renameOutfit(from, to);
        }

        @Override
        public void delete(String saved) throws IOException {
            wardrobe.deleteOutfit(saved);
        }

        @Override
        public void use(String saved) {
            wardrobe.outfits().stream().filter(outfit -> outfit.name().equals(saved)).findFirst()
                    .ifPresent(outfit -> change(look.withOutfit(occasion(), wardrobe.outfit(outfit))));
        }

        @Override
        public String note(String saved) {
            return "";
        }

        @Override
        public String cannotUse() {
            return canEdit ? "" : "Only operators, the host, or whoever placed this NPC can change how it looks.";
        }

        @Override
        public int maxName() {
            return Wardrobe.MAX_NAME;
        }

        @Override
        public String noun() {
            return "outfit";
        }
    }

    private final class LookList implements SavedListScreen.Kind {
        @Override
        public List<String> names() {
            return wardrobe.looks().stream().map(Wardrobe.SavedLook::name).toList();
        }

        @Override
        public boolean exists(String saved) {
            return wardrobe.lookExists(saved);
        }

        @Override
        public boolean canSave(String saved) {
            return wardrobe.canSaveLook(saved);
        }

        @Override
        public void save(String saved) throws IOException {
            wardrobe.saveLook(saved, look);
        }

        @Override
        public void rename(String from, String to) throws IOException {
            wardrobe.renameLook(from, to);
        }

        @Override
        public void delete(String saved) throws IOException {
            wardrobe.deleteLook(saved);
        }

        @Override
        public void use(String saved) {
            wardrobe.looks().stream().filter(each -> each.name().equals(saved)).findFirst()
                    .ifPresent(each -> change(wardrobe.look(each)));
        }

        @Override
        public String note(String saved) {
            return wardrobe.looks().stream().filter(each -> each.name().equals(saved)).findFirst()
                    .map(each -> AppearanceParts.drawn(wardrobe.look(each)).stream()
                            .anyMatch(id -> DrawnParts.local(id).isEmpty()) ? "a drawn part is not here" : "")
                    .orElse("");
        }

        @Override
        public String cannotUse() {
            return canEdit ? "" : "Only operators, the host, or whoever placed this NPC can change how it looks.";
        }

        @Override
        public int maxName() {
            return Wardrobe.MAX_NAME;
        }

        @Override
        public String noun() {
            return "look";
        }
    }

    /** A labelled slider over a range, reporting the chosen value. */
    private static final class Slider extends AbstractSliderButton {
        private final String label;
        private final float min;
        private final float max;
        private final DoubleConsumer onChange;

        Slider(int x, int y, int width, String label, float current, float min, float max, DoubleConsumer onChange) {
            super(x, y, width, 20, Component.empty(), (current - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.onChange = onChange;
            updateMessage();
        }

        private double current() {
            return min + (max - min) * value;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + Math.round(current() * 100) + "%"));
        }

        @Override
        protected void applyValue() {
            onChange.accept(current());
        }
    }

    /**
     * The thumbnails' textures, made once per set of layers while the screen is open. One with a drawn
     * part not here yet is not kept, so it is made again once the part arrives.
     */
    private static final class Thumbnails {
        private static final int KEPT = 400;
        private final Map<List<String>, ResourceLocation> made = new LinkedHashMap<>(16, 0.75f, true);
        private int next;

        Optional<ResourceLocation> get(List<String> partLayers, boolean slim) {
            // The arms' width is part of what the picture is.
            List<String> layers = new ArrayList<>(partLayers);
            layers.add(slim ? "#slim" : "#wide");
            ResourceLocation known = made.get(layers);
            if (known != null) {
                return Optional.of(known);
            }
            boolean complete = partLayers.stream().map(layer -> layer.substring(layer.indexOf('/') + 1))
                    .filter(PartPixels::isDrawnId).allMatch(part -> DrawnParts.pixels(part).isPresent());
            if (!complete) {
                return Optional.empty();
            }
            try (NativeImage skin = NpcSkins.compose(partLayers, Map.of(), slim, NpcExpression.NEUTRAL)) {
                int[] doll = PaperDoll.front(new Picture() {
                    @Override
                    public int get(int x, int y) {
                        return argb(skin.getPixelRGBA(x, y));
                    }

                    @Override
                    public void set(int x, int y, int value) {
                        skin.setPixelRGBA(x, y, argb(value));
                    }
                }, slim);
                NativeImage image = new NativeImage(PaperDoll.WIDTH, PaperDoll.HEIGHT, true);
                for (int y = 0; y < PaperDoll.HEIGHT; y++) {
                    for (int x = 0; x < PaperDoll.WIDTH; x++) {
                        image.setPixelRGBA(x, y, argb(doll[y * PaperDoll.WIDTH + x]));
                    }
                }
                ResourceLocation location = ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID,
                        "wardrobe/thumbnail_" + next++);
                net.minecraft.client.Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
                made.put(List.copyOf(layers), location);
                while (made.size() > KEPT) {
                    ResourceLocation oldest = made.remove(made.keySet().iterator().next());
                    net.minecraft.client.Minecraft.getInstance().getTextureManager().release(oldest);
                }
                return Optional.of(location);
            }
        }

        void release() {
            made.values().forEach(location -> net.minecraft.client.Minecraft.getInstance().getTextureManager().release(location));
            made.clear();
        }

        /** NativeImage keeps ABGR; the swap goes both ways. */
        private static int argb(int abgr) {
            return (abgr & 0xFF00FF00) | ((abgr & 0xFF) << 16) | ((abgr >>> 16) & 0xFF);
        }
    }
}
