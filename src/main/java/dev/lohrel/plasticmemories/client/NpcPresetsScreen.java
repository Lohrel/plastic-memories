package dev.lohrel.plasticmemories.client;

import dev.lohrel.plasticmemories.appearance.Wardrobe;
import dev.lohrel.plasticmemories.client.parts.ClientWardrobe;
import dev.lohrel.plasticmemories.client.parts.DrawnParts;
import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The player's saved looks (ADR 032 §7, in the wardrobe): save the look being edited under a name, pick
 * one to put back in the appearance editor, rename or delete one. A saved look wears its items' newest
 * pictures. Applying fills the editor only; the NPC changes on the editor's Save.
 */
public final class NpcPresetsScreen extends Screen {
    private static final int ROWS = 8;

    private final Screen parent;
    private final Wardrobe wardrobe;
    private final NpcAppearance current;
    /** Whether the look being edited may be changed: if not, a preset can be kept but not put on. */
    private final boolean canEdit;
    private final Consumer<NpcAppearance> apply;
    private List<Wardrobe.SavedLook> saved = List.of();
    private int page;
    private Wardrobe.SavedLook selected;
    private EditBox nameBox;
    /** What the name box holds across rebuilds: the chosen preset's name, then whatever was typed. */
    private String nameDraft = "";
    private String confirmDelete = "";
    /** A name Save was pressed for once although a preset has it: pressing again replaces that preset. */
    private String confirmReplace = "";
    private Component status = Component.empty();

    public NpcPresetsScreen(Screen parent, Wardrobe wardrobe, NpcAppearance current, boolean canEdit,
                            Consumer<NpcAppearance> apply) {
        super(Component.literal("Saved looks"));
        this.parent = parent;
        this.wardrobe = wardrobe;
        this.current = current;
        this.canEdit = canEdit;
        this.apply = apply;
    }

    @Override
    protected void init() {
        // Parts drawn since the appearance screen opened become items first, so saved looks follow them.
        ClientWardrobe.sync();
        saved = wardrobe.looks();
        if (selected != null) {
            // Found again by name: renaming or deleting changed the list.
            String name = selected.name();
            selected = saved.stream().filter(preset -> preset.name().equals(name)).findFirst().orElse(null);
        }
        page = Math.min(page, Math.max(0, (saved.size() - 1) / ROWS));
        int w = Math.min(260, width - 32);
        int x = (width - w) / 2;
        int y = 30;
        for (int i = page * ROWS; i < Math.min(saved.size(), (page + 1) * ROWS); i++) {
            Wardrobe.SavedLook preset = saved.get(i);
            boolean chosen = selected != null && selected.name().equals(preset.name());
            String label = (chosen ? "» " : "") + preset.name()
                    + (missingPart(wardrobe.look(preset)) ? "  (a drawn part is not here)" : "") + (chosen ? " «" : "");
            addRenderableWidget(Button.builder(Component.literal(label), pressed -> {
                if (chosen) {
                    // Already chosen: keep whatever was typed for it.
                    return;
                }
                selected = preset;
                nameDraft = preset.name();
                confirmDelete = "";
                confirmReplace = "";
                status = Component.empty();
                rebuildWidgets();
            }).bounds(x, y, w, 20).build());
            y += 22;
        }
        int bottom = height - 76;
        Button previous = Button.builder(Component.literal("<"), pressed -> {
            page--;
            rebuildWidgets();
        }).bounds(x, bottom, 20, 20).build();
        previous.active = page > 0;
        addRenderableWidget(previous);
        Button next = Button.builder(Component.literal(">"), pressed -> {
            page++;
            rebuildWidgets();
        }).bounds(x + w - 20, bottom, 20, 20).build();
        next.active = (page + 1) * ROWS < saved.size();
        addRenderableWidget(next);
        int third = (w - 48 - 4) / 3;
        Button use = Button.builder(Component.literal("Use"), pressed -> {
            apply.accept(wardrobe.look(selected));
            minecraft.setScreen(parent);
        }).bounds(x + 24, bottom, third, 20).build();
        use.active = selected != null && canEdit;
        if (!canEdit) {
            use.setTooltip(Tooltip.create(Component.literal(
                    "Only operators, the host, or whoever placed this NPC can change how it looks.")));
        }
        addRenderableWidget(use);
        Button rename = Button.builder(Component.literal("Rename"), pressed -> rename())
                .bounds(x + 24 + third + 2, bottom, third, 20)
                .tooltip(Tooltip.create(Component.literal("Gives the chosen look the name typed below.")))
                .build();
        rename.active = selected != null;
        addRenderableWidget(rename);
        Button delete = Button.builder(Component.literal("Delete"), pressed -> delete())
                .bounds(x + 24 + 2 * (third + 2), bottom, w - 48 - 2 * (third + 2), 20).build();
        delete.active = selected != null;
        addRenderableWidget(delete);

        nameBox = addRenderableWidget(new EditBox(font, x, bottom + 24, w - 104, 20, Component.literal("Name")));
        nameBox.setMaxLength(Wardrobe.MAX_NAME);
        nameBox.setHint(Component.literal("Name for this look").withStyle(style -> style.withColor(0x808080)));
        nameBox.setValue(nameDraft);
        nameBox.setResponder(typed -> {
            nameDraft = typed;
            confirmReplace = "";
        });
        addRenderableWidget(Button.builder(Component.literal("Save this look"), pressed -> save())
                .bounds(x + w - 100, bottom + 24, 100, 20)
                .tooltip(Tooltip.create(Component.literal("Keeps the look you are editing under the name typed "
                        + "beside it, on this computer.")))
                .build());
        addRenderableWidget(Button.builder(Component.literal("Back"), pressed -> onClose())
                .bounds(x, bottom + 48, w, 20).build());
    }

    /** A drawn part the preset uses that this computer has neither drawn nor been sent (the server may still have it). */
    private static boolean missingPart(NpcAppearance look) {
        return AppearanceParts.drawn(look).stream().anyMatch(id -> DrawnParts.local(id).isEmpty());
    }

    private void save() {
        String name = nameBox.getValue().strip();
        if (wardrobe.lookExists(name) && !name.equalsIgnoreCase(confirmReplace)) {
            confirmReplace = name;
            status = Component.literal("\"" + name + "\" is saved already. Save again to replace it with the look "
                    + "you are editing.");
            return;
        }
        try {
            wardrobe.saveLook(name, current);
            status = Component.literal("Saved \"" + name + "\".");
            confirmReplace = "";
            selected = wardrobe.looks().stream().filter(preset -> preset.name().equalsIgnoreCase(name)).findFirst()
                    .orElse(null);
            nameDraft = selected != null ? selected.name() : "";
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not save: " + failure.getMessage());
        }
    }

    private void rename() {
        String to = nameBox.getValue().strip();
        if (to.equals(selected.name())) {
            status = Component.literal("Type the new name for \"" + selected.name() + "\" below, then press Rename.");
            return;
        }
        try {
            wardrobe.renameLook(selected.name(), to);
            status = Component.literal("Renamed \"" + selected.name() + "\" to \"" + to + "\".");
            selected = new Wardrobe.SavedLook(to, selected.look(), selected.items());
            nameDraft = to;
            confirmDelete = "";
            confirmReplace = "";
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not rename: " + failure.getMessage());
        }
    }

    private void delete() {
        if (!selected.name().equals(confirmDelete)) {
            confirmDelete = selected.name();
            status = Component.literal("Press Delete again to delete \"" + selected.name() + "\".");
            return;
        }
        try {
            wardrobe.deleteLook(selected.name());
            status = Component.literal("Deleted \"" + selected.name() + "\".");
            selected = null;
            nameDraft = "";
            confirmDelete = "";
            rebuildWidgets();
        } catch (IOException failure) {
            status = Component.literal("Could not delete: " + failure.getMessage());
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        if (saved.isEmpty()) {
            graphics.drawCenteredString(font, "No saved looks yet: name this one below and save it.", width / 2, 36,
                    0xA0A0A0);
        }
        graphics.drawCenteredString(font, status, width / 2, height - 90, 0xA0A0A0);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
