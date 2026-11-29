package dev.lohrel.plasticmemories.client;

import dev.lohrel.plasticmemories.appearance.AppearancePresets;
import dev.lohrel.plasticmemories.client.entity.NpcSkins;
import dev.lohrel.plasticmemories.client.parts.DrawnParts;
import dev.lohrel.plasticmemories.client.parts.LocalParts;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.NpcAppearance.Sex;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.NpcNames;
import dev.lohrel.plasticmemories.npc.PartPixels;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Dresses one of our NPCs (ADR 017), with the NPC itself shown on the left as each choice is made.
 * Nothing changes for anyone else until Save; the server checks the look and who is asking.
 */
public final class NpcAppearanceScreen extends Screen {
    /** An NPC's height in blocks at 100%, as its hitbox has it. */
    private static final float PREVIEW_HEIGHT = 1.8f;
    /** Spacing of the controls' rows. */
    private static final int ROW = 22;
    private final Screen parent;
    private final PlasticNpc npc;
    private final boolean canEdit;
    private final BiFunction<NpcAppearance, String, CompletableFuture<SaveOutcome>> save;
    private final AppearancePresets presets;
    private NpcAppearance look;
    /** The look as the NPC has it: what Close would leave her in. */
    private NpcAppearance savedLook;
    /** Her name as typed; sent with the look only if it was changed (she may have been renamed meanwhile). */
    private String name;
    private String savedName;
    /** Close was pressed once with changes not saved: pressing again throws them away. */
    private boolean confirmClose;
    /** The player's own parts by layer: read when the screen opens, and again after a drawing is saved. */
    private final Map<String, List<LocalParts.LocalPart>> ownParts = new HashMap<>();
    private boolean ownPartsStale = true;
    private final NpcPreview preview = new NpcPreview();
    private Component status;
    /** Set when a choice changes other controls (sex sets the chest); they are rebuilt on the next tick. */
    private boolean refreshControls;
    /** A save is on its way: its parts go first, so pressing again would only race it (and be refused). */
    private boolean saving;
    private Button saveButton;

    public NpcAppearanceScreen(Screen parent, PlasticNpc npc, NpcAppearance look, boolean canEdit,
                               AppearancePresets presets,
                               BiFunction<NpcAppearance, String, CompletableFuture<SaveOutcome>> save) {
        // Her name has its own box, and may change while the screen is open.
        super(Component.literal("Appearance"));
        this.parent = parent;
        this.npc = npc;
        this.look = look;
        this.savedLook = look;
        this.name = npc.getName().getString();
        this.savedName = name;
        this.canEdit = canEdit;
        this.save = save;
        this.presets = presets;
        this.status = canEdit
                ? Component.literal("Only saved when you press Save")
                : Component.literal("Read-only: only operators, the host, or whoever placed this NPC can change it");
    }

    @Override
    protected void init() {
        // A rebuild (back from another screen, or the sex setting the chest) may have replaced the warning.
        confirmClose = false;
        // The turn and tilt bars under the NPC, on the left (see render for the NPC's box).
        preview.addSliders(this::addRenderableWidget, 16, height - 50, Math.max(width / 2 - 30, 140) - 16, 20);
        // Here rather than in the constructor: coming back from the part editor or the presets list
        // builds the screen again, after the other screen cleared the preview.
        npc.preview(look);
        if (ownPartsStale) {
            ownPartsStale = false;
            ownParts.clear();
            for (String layer : LocalParts.LAYERS) {
                ownParts.put(layer, LocalParts.list(layer));
            }
        }
        int column = Math.max(width / 2 - 20, 150);
        int w = Math.min(200, width - column - 16);
        EditBox nameBox = new EditBox(font, column, 8, w, 20, Component.literal("Name"));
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
        int y = 34;
        // Rows 22 apart, Sex and Arms side by side: the whole column fits a 1080p screen at GUI scale 4.
        control(CycleButton.<Sex>builder(sex -> Component.literal(capitalised(sex.name())))
                .withValues(Sex.values()).withInitialValue(look.sex())
                .create(column, y, w / 2 - 2, 20, Component.literal("Sex"), (button, sex) -> {
                    change(look.withSex(sex));
                    refreshControls = true;
                }));
        control(CycleButton.<Boolean>builder(slim -> Component.literal(slim ? "Slim" : "Wide"))
                .withValues(List.of(false, true)).withInitialValue(look.slimArms())
                .create(column + w / 2 + 2, y, w / 2 - 2, 20, Component.literal("Arms"),
                        (button, slim) -> change(copy(look, look.skin(), look.eyes(), look.hair(), look.clothes(),
                                slim, look.chest(), look.chestSize()))));
        y += ROW;
        control(new Slider(column, y, w, "Height", look.height(), NpcAppearance.MIN_HEIGHT, NpcAppearance.MAX_HEIGHT,
                value -> change(with(look, Field.HEIGHT, value))));
        y += ROW;
        control(new Slider(column, y, w, "Build", look.build(), NpcAppearance.MIN_BUILD, NpcAppearance.MAX_BUILD,
                value -> change(with(look, Field.BUILD, value))));
        y += ROW;
        y = part(column, y, w, "Skin", AppearanceParts.SKINS, look.skin(), "game default", Field.SKIN);
        y = part(column, y, w, "Eyes", AppearanceParts.EYES, look.eyes(), "none", Field.EYES);
        y = part(column, y, w, "Hair", AppearanceParts.HAIR, look.hair(), "none", Field.HAIR);
        y = part(column, y, w, "Clothes", AppearanceParts.CLOTHES, look.clothes(), "none", Field.CLOTHES);
        // Worn instead of the clothes in the bath; drawn in the clothes folder, like clothes.
        y = part(column, y, w, "Bath", AppearanceParts.CLOTHES, look.bathwear(), "towel", Field.BATHWEAR);
        control(CycleButton.onOffBuilder(look.chest())
                .create(column, y, w / 2 - 2, 20, Component.literal("Chest"),
                        (button, shown) -> change(look.withChest(shown))));
        control(new Slider(column + w / 2 + 2, y, w / 2 - 2, "Size", look.chestSize(), NpcAppearance.MIN_CHEST,
                NpcAppearance.MAX_CHEST, value -> change(with(look, Field.CHEST_SIZE, value))));
        y += ROW + 4;
        int quarter = (w - 6) / 4;
        addRenderableWidget(Button.builder(Component.literal("Presets"), button -> minecraft.setScreen(
                        new NpcPresetsScreen(this, presets, look, canEdit, chosen -> {
                            if (canEdit) {
                                change(chosen);
                            }
                        })))
                .bounds(column, y, quarter, 20).build());
        // Importing saves parts and a preset on this computer; the look reaches the NPC only on Save.
        addRenderableWidget(Button.builder(Component.literal("Import"), button -> minecraft.setScreen(
                        new NpcSkinImportScreen(this, npc, preview, look, presets, imported -> {
                            ownPartsStale = true;
                            if (canEdit) {
                                change(imported);
                            } else {
                                status = Component.literal("Imported as parts and a preset; only someone who may "
                                        + "dress this NPC can put them on it.");
                            }
                        })))
                .bounds(column + quarter + 2, y, quarter, 20).build());
        saveButton = Button.builder(Component.literal("Save"), button -> save())
                .bounds(column + 2 * (quarter + 2), y, quarter, 20).build();
        saveButton.active = canEdit && !saving;
        addRenderableWidget(saveButton);
        addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
                .bounds(column + 3 * (quarter + 2), y, w - 3 * (quarter + 2), 20).build());
    }

    private void save() {
        saving = true;
        confirmClose = false;
        saveButton.active = false;
        status = Component.literal("Saving…");
        // Answered on the game thread (ConversationOrchestrator). The field, not a local: the screen
        // may have been rebuilt meanwhile, with a new button.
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

    /** Every setting is shown; only a player who may change the look can use it. */
    private void control(AbstractWidget widget) {
        widget.active = canEdit;
        addRenderableWidget(widget);
    }

    /**
     * One layer's row: the built-in parts, then the player's own, then (if the look wears one this
     * computer does not have as a file) the drawn part it wears; and a button to draw.
     */
    private int part(int x, int y, int w, String label, List<String> parts, String current, String none, Field field) {
        String layer = layerOf(field);
        Map<String, String> names = new HashMap<>();
        List<String> values = new ArrayList<>();
        values.add("");
        values.addAll(parts);
        for (LocalParts.LocalPart own : ownParts.getOrDefault(layer, List.of())) {
            if (!values.contains(own.id())) {
                values.add(own.id());
                names.put(own.id(), own.name());
            }
        }
        if (PartPixels.isDrawnId(current) && !values.contains(current)) {
            values.add(current);
        }
        control(CycleButton.<String>builder(part -> Component.literal(part.isEmpty() ? none
                        : PartPixels.isDrawnId(part) ? names.getOrDefault(part, "Drawn part") + " (drawn)"
                        : pretty(part)))
                .withValues(values).withInitialValue(current)
                .create(x, y, w - 66, 20, Component.literal(label), (button, part) -> change(withPart(look, field, part))));
        control(Button.builder(Component.literal("Draw"), button -> draw(field, names))
                .bounds(x + w - 64, y, 42, 20).build());
        // The library only manages files on this computer, so it opens even for a look that cannot be changed.
        addRenderableWidget(Button.builder(Component.literal("…"), button -> openLibrary(field))
                .tooltip(Tooltip.create(Component.literal("Your " + layer + " parts: "
                        + (canEdit ? "use, edit, rename, delete" : "edit, rename, delete"))))
                .bounds(x + w - 20, y, 20, 20).build());
        return y + ROW;
    }

    private void openLibrary(Field field) {
        String layer = layerOf(field);
        minecraft.setScreen(new NpcPartLibraryScreen(this, layer, canEdit,
                id -> {
                    ownPartsStale = true;
                    change(withPart(look, field, id));
                },
                part -> openEditor(minecraft.screen, field, part.pixels(), part.name()),
                () -> openEditor(minecraft.screen, field, blank(field), null),
                () -> ownPartsStale = true));
    }

    /** Opens the part editor on this layer, starting from the part worn now (or a plain skin, for the skin). */
    private void draw(Field field, Map<String, String> names) {
        String layer = layerOf(field);
        String current = switch (field) {
            case SKIN -> look.skin();
            case BATHWEAR -> look.bathwear();
            case EYES -> look.eyes();
            case HAIR -> look.hair();
            default -> look.clothes();
        };
        byte[] start = current.isEmpty() ? blank(field)
                : PartPixels.isDrawnId(current) ? DrawnParts.local(current).orElse(null)
                : NpcSkins.pixelsOf(layer + "/" + current);
        openEditor(this, field, start, names.get(current));
    }

    /** Where a new drawing starts: a plain skin for the skin, the towel for bath wear, empty for the rest. */
    private static byte[] blank(Field field) {
        return switch (field) {
            case SKIN -> NpcSkins.pixelsOf("skin/" + AppearanceParts.SKINS.get(0));
            case BATHWEAR -> NpcSkins.pixelsOf("clothes/" + AppearanceParts.TOWEL);
            default -> null;
        };
    }

    /**
     * Saving puts the drawing on the NPC being dressed, whichever screen the editor goes back to; for
     * a look this player may not change, it is only kept as a part.
     */
    private void openEditor(Screen back, Field field, byte[] start, String startName) {
        minecraft.setScreen(new NpcPartEditorScreen(back, npc, preview, look, layerOf(field), start, startName,
                id -> {
                    ownPartsStale = true;
                    if (canEdit) {
                        change(withPart(look, field, id));
                    } else {
                        status = Component.literal("Saved as a part on this computer; only someone who may "
                                + "dress this NPC can put it on.");
                    }
                }));
    }

    private static String layerOf(Field field) {
        return switch (field) {
            case SKIN -> "skin";
            case EYES -> "eyes";
            case HAIR -> "hair";
            default -> "clothes";
        };
    }

    private void change(NpcAppearance next) {
        look = next;
        npc.preview(look);
        confirmClose = false;
        status = Component.literal("Not saved yet");
    }

    /** Whether Close would lose something: a look or a name she does not have yet. */
    private boolean unsaved() {
        return canEdit && (!look.sameAs(savedLook) || !name.equals(savedName));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        // At the left: the name box takes the top of the right-hand column.
        graphics.drawString(font, title, 16, 14, 0xFFFFFF);
        int right = Math.max(width / 2 - 30, 140);
        int top = 30;
        int bottom = height - 54;
        // Sized so the tallest NPC fills the box; a shorter one shows as shorter, as it would in the world.
        int scale = Math.max(20, (int) ((bottom - top) * 0.9f / (PREVIEW_HEIGHT * NpcAppearance.MAX_HEIGHT)));
        // The game centres the NPC on its real hitbox; this centres it on the look being previewed.
        float centre = 0.0625f + (PREVIEW_HEIGHT * look.height() - npc.getBbHeight()) / 2;
        preview.render(graphics, 16, top, right, bottom, scale, centre, npc);
        graphics.drawString(font, status, 16, height - 20, 0xA0A0A0);
    }

    @Override
    public void tick() {
        super.tick();
        if (refreshControls) {
            refreshControls = false;
            rebuildWidgets();
        }
    }

    /** The world keeps running behind the editor, in single player too: the NPC is part of it. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Escape comes here too: changes are only thrown away when asked twice. */
    @Override
    public void onClose() {
        if (unsaved() && !confirmClose) {
            confirmClose = true;
            status = Component.literal("Not saved. Press Save to dress her, or Close again to throw the changes away.");
            return;
        }
        minecraft.setScreen(parent);
    }

    /** However the screen goes (Close, Escape, another screen opening), the preview goes with it. */
    @Override
    public void removed() {
        npc.preview(null);
        super.removed();
    }

    /** How a save went: whether the NPC now has the look, and what to tell the player. */
    public record SaveOutcome(boolean saved, String message) {
    }

    private enum Field { HEIGHT, BUILD, CHEST_SIZE, SKIN, EYES, HAIR, CLOTHES, BATHWEAR }

    private static NpcAppearance with(NpcAppearance l, Field field, double value) {
        float v = (float) value;
        return new NpcAppearance(field == Field.HEIGHT ? v : l.height(), field == Field.BUILD ? v : l.build(),
                l.skin(), l.eyes(), l.hair(), l.clothes(), l.slimArms(), l.chest(),
                field == Field.CHEST_SIZE ? v : l.chestSize(), l.sex(), l.bathwear());
    }

    private static NpcAppearance withPart(NpcAppearance l, Field field, String part) {
        if (field == Field.BATHWEAR) {
            return l.withBathwear(part);
        }
        return copy(l, field == Field.SKIN ? part : l.skin(), field == Field.EYES ? part : l.eyes(),
                field == Field.HAIR ? part : l.hair(), field == Field.CLOTHES ? part : l.clothes(),
                l.slimArms(), l.chest(), l.chestSize());
    }

    private static NpcAppearance copy(NpcAppearance l, String skin, String eyes, String hair, String clothes,
                                      boolean slim, boolean chest, float chestSize) {
        return new NpcAppearance(l.height(), l.build(), skin, eyes, hair, clothes, slim, chest, chestSize, l.sex(),
                l.bathwear());
    }

    private static String pretty(String part) {
        return capitalised(part.replace('_', ' '));
    }

    private static String capitalised(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.isEmpty() ? lower : Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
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
}
