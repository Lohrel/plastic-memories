package dev.lohrel.plasticmemories.client;

import dev.lohrel.plasticmemories.appearance.AppearancePreset;
import dev.lohrel.plasticmemories.appearance.AppearancePresets;
import dev.lohrel.plasticmemories.client.parts.DrawnParts;
import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The player's saved looks (ADR 018): save the look being edited under a name, or pick one to put back
 * in the appearance editor. Applying fills the editor only; the NPC changes on the editor's Save.
 */
public final class NpcPresetsScreen extends Screen {
    private static final int ROWS = 8;

    private final Screen parent;
    private final AppearancePresets presets;
    private final NpcAppearance current;
    private final Consumer<NpcAppearance> apply;
    private List<AppearancePreset> saved = List.of();
    private int page;
    private AppearancePreset selected;
    private EditBox nameBox;
    private String confirmDelete = "";
    private Component status = Component.empty();

    public NpcPresetsScreen(Screen parent, AppearancePresets presets, NpcAppearance current,
                            Consumer<NpcAppearance> apply) {
        super(Component.literal("Saved looks"));
        this.parent = parent;
        this.presets = presets;
        this.current = current;
        this.apply = apply;
    }

    @Override
    protected void init() {
        saved = presets.list();
        page = Math.min(page, Math.max(0, (saved.size() - 1) / ROWS));
        int w = Math.min(260, width - 32);
        int x = (width - w) / 2;
        int y = 30;
        for (int i = page * ROWS; i < Math.min(saved.size(), (page + 1) * ROWS); i++) {
            AppearancePreset preset = saved.get(i);
            String label = preset.name() + (missingPart(preset.look()) ? "  (a drawn part is not here)" : "");
            Button row = Button.builder(Component.literal(label), pressed -> {
                selected = preset;
                confirmDelete = "";
                rebuildWidgets();
            }).bounds(x, y, w, 20).build();
            row.active = selected == null || !selected.name().equals(preset.name());
            addRenderableWidget(row);
            y += 22;
        }
        if (saved.isEmpty()) {
            status = Component.literal("No saved looks yet: name this one below and save it.");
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
        Button use = Button.builder(Component.literal("Use"), pressed -> {
            apply.accept(selected.look());
            minecraft.setScreen(parent);
        }).bounds(x + 24, bottom, (w - 48) / 2 - 2, 20).build();
        use.active = selected != null;
        addRenderableWidget(use);
        Button delete = Button.builder(Component.literal("Delete"), pressed -> delete())
                .bounds(x + 24 + (w - 48) / 2 + 2, bottom, (w - 48) / 2 - 2, 20).build();
        delete.active = selected != null;
        addRenderableWidget(delete);

        nameBox = addRenderableWidget(new EditBox(font, x, bottom + 24, w - 104, 20, Component.literal("Name")));
        nameBox.setMaxLength(AppearancePresets.MAX_NAME);
        nameBox.setHint(Component.literal("Name for this look").withStyle(style -> style.withColor(0x808080)));
        addRenderableWidget(Button.builder(Component.literal("Save this look"), pressed -> save())
                .bounds(x + w - 100, bottom + 24, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), pressed -> onClose())
                .bounds(x, bottom + 48, w, 20).build());
    }

    /** A drawn part the preset uses that this computer has neither drawn nor been sent (the server may still have it). */
    private static boolean missingPart(NpcAppearance look) {
        return AppearanceParts.drawn(look).stream().anyMatch(id -> DrawnParts.local(id).isEmpty());
    }

    private void save() {
        try {
            presets.save(nameBox.getValue(), current);
            status = Component.literal("Saved \"" + nameBox.getValue().strip() + "\".");
            nameBox.setValue("");
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not save: " + failure.getMessage());
        }
    }

    private void delete() {
        if (!selected.name().equals(confirmDelete)) {
            confirmDelete = selected.name();
            status = Component.literal("Press Delete again to delete \"" + selected.name() + "\".");
            return;
        }
        try {
            presets.delete(selected.name());
            status = Component.literal("Deleted \"" + selected.name() + "\".");
            selected = null;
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
