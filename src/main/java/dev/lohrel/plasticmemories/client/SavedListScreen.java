package dev.lohrel.plasticmemories.client;

import java.io.IOException;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A list of things saved under names on this computer (ADR 032 §7): saved outfits, or saved looks. Save
 * what is being edited under a name, pick one to use, rename or delete one. Using one fills the wardrobe
 * screen only; the NPC changes on its Save.
 */
public final class SavedListScreen extends Screen {
    private static final int ROWS = 8;

    /** What the list holds, and what each button does with it. */
    public interface Kind {
        List<String> names();

        boolean exists(String name);

        /** Whether saving under this name has room (replacing always does). */
        boolean canSave(String name);

        void save(String name) throws IOException;

        void rename(String from, String to) throws IOException;

        void delete(String name) throws IOException;

        /** Puts the named one into the wardrobe screen. */
        void use(String name);

        /** Shown after the name in the list, such as a part this computer does not have; empty for none. */
        String note(String name);

        /** Why Use is off, or empty when it is on. */
        String cannotUse();

        int maxName();

        /** "look" or "outfit", for the screen's words. */
        String noun();
    }

    private final Screen parent;
    private final Kind kind;
    private List<String> saved = List.of();
    private int page;
    private String selected;
    private EditBox nameBox;
    /** What the name box holds across rebuilds: the chosen one's name, then whatever was typed. */
    private String nameDraft = "";
    private String confirmDelete = "";
    /** A name Save was pressed for once although one has it: pressing again replaces that one. */
    private String confirmReplace = "";
    private Component status = Component.empty();

    public SavedListScreen(Screen parent, Component title, Kind kind) {
        super(title);
        this.parent = parent;
        this.kind = kind;
    }

    @Override
    protected void init() {
        saved = kind.names();
        if (selected != null && !saved.contains(selected)) {
            selected = null;
        }
        page = Math.min(page, Math.max(0, (saved.size() - 1) / ROWS));
        int w = Math.min(260, width - 32);
        int x = (width - w) / 2;
        int y = 30;
        for (int i = page * ROWS; i < Math.min(saved.size(), (page + 1) * ROWS); i++) {
            String name = saved.get(i);
            boolean chosen = name.equals(selected);
            String note = kind.note(name);
            String label = (chosen ? "» " : "") + name + (note.isEmpty() ? "" : "  (" + note + ")") + (chosen ? " «" : "");
            addRenderableWidget(Button.builder(Component.literal(label), pressed -> {
                if (chosen) {
                    // Already chosen: keep whatever was typed for it.
                    return;
                }
                selected = name;
                nameDraft = name;
                confirmDelete = "";
                confirmReplace = "";
                status = Component.empty();
                rebuildWidgets();
            }).bounds(x, y, w, 20).build());
            y += 22;
        }
        int bottom = height - 76;
        Button previous = addRenderableWidget(Button.builder(Component.literal("<"), pressed -> {
            page--;
            rebuildWidgets();
        }).bounds(x, bottom, 20, 20).build());
        previous.active = page > 0;
        Button next = addRenderableWidget(Button.builder(Component.literal(">"), pressed -> {
            page++;
            rebuildWidgets();
        }).bounds(x + w - 20, bottom, 20, 20).build());
        next.active = (page + 1) * ROWS < saved.size();
        int third = (w - 48 - 4) / 3;
        Button use = addRenderableWidget(Button.builder(Component.literal("Use"), pressed -> {
            kind.use(selected);
            minecraft.setScreen(parent);
        }).bounds(x + 24, bottom, third, 20).build());
        String cannotUse = kind.cannotUse();
        use.active = selected != null && cannotUse.isEmpty();
        if (!cannotUse.isEmpty()) {
            use.setTooltip(Tooltip.create(Component.literal(cannotUse)));
        }
        Button rename = addRenderableWidget(Button.builder(Component.literal("Rename"), pressed -> rename())
                .bounds(x + 24 + third + 2, bottom, third, 20)
                .tooltip(Tooltip.create(Component.literal("Gives the chosen " + kind.noun() + " the name typed below.")))
                .build());
        rename.active = selected != null;
        Button delete = addRenderableWidget(Button.builder(Component.literal("Delete"), pressed -> delete())
                .bounds(x + 24 + 2 * (third + 2), bottom, w - 48 - 2 * (third + 2), 20).build());
        delete.active = selected != null;

        nameBox = addRenderableWidget(new EditBox(font, x, bottom + 24, w - 104, 20, Component.literal("Name")));
        nameBox.setMaxLength(kind.maxName());
        nameBox.setHint(Component.literal("Name for this " + kind.noun()).withStyle(style -> style.withColor(0x808080)));
        nameBox.setValue(nameDraft);
        nameBox.setResponder(typed -> {
            nameDraft = typed;
            confirmReplace = "";
        });
        addRenderableWidget(Button.builder(Component.literal("Save this " + kind.noun()), pressed -> save())
                .bounds(x + w - 100, bottom + 24, 100, 20)
                .tooltip(Tooltip.create(Component.literal("Keeps the " + kind.noun() + " you are editing under the "
                        + "name typed beside it, on this computer.")))
                .build());
        addRenderableWidget(Button.builder(Component.literal("Back"), pressed -> onClose())
                .bounds(x, bottom + 48, w, 20).build());
    }

    private void save() {
        String name = nameBox.getValue().strip();
        if (kind.exists(name) && !name.equalsIgnoreCase(confirmReplace)) {
            confirmReplace = name;
            status = Component.literal("\"" + name + "\" is saved already. Save again to replace it with the "
                    + kind.noun() + " you are editing.");
            return;
        }
        if (!kind.canSave(name)) {
            status = Component.literal("Too many saved: delete one first.");
            return;
        }
        try {
            kind.save(name);
            status = Component.literal("Saved \"" + name + "\".");
            confirmReplace = "";
            selected = kind.names().stream().filter(each -> each.equalsIgnoreCase(name)).findFirst().orElse(null);
            nameDraft = selected != null ? selected : "";
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not save: " + failure.getMessage());
        }
    }

    private void rename() {
        String to = nameBox.getValue().strip();
        if (to.equals(selected)) {
            status = Component.literal("Type the new name for \"" + selected + "\" below, then press Rename.");
            return;
        }
        try {
            kind.rename(selected, to);
            status = Component.literal("Renamed \"" + selected + "\" to \"" + to + "\".");
            selected = to;
            nameDraft = to;
            confirmDelete = "";
            confirmReplace = "";
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not rename: " + failure.getMessage());
        }
    }

    private void delete() {
        if (!selected.equals(confirmDelete)) {
            confirmDelete = selected;
            status = Component.literal("Press Delete again to delete \"" + selected + "\".");
            return;
        }
        try {
            kind.delete(selected);
            status = Component.literal("Deleted \"" + selected + "\".");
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
            graphics.drawCenteredString(font, "Nothing saved yet: name this " + kind.noun() + " below and save it.",
                    width / 2, 36, 0xA0A0A0);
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
