package dev.lohrel.plasticmemories.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.client.parts.LocalParts;
import dev.lohrel.plasticmemories.client.parts.PartImages;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The player's own parts for one layer (ADR 018): look at one, put it on, draw over it, rename or
 * delete it. Looks and presets already wearing a deleted part keep it; they name it by its pixels.
 */
public final class NpcPartLibraryScreen extends Screen {
    private static final int MAX_ROWS = 8;
    private static final int MAX_PREVIEW = 128;
    private static final int TOP = 30;
    private static final ResourceLocation PREVIEW = ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID,
            "part_library/preview");

    private final Screen parent;
    private final String layer;
    private final boolean canEdit;
    private final Consumer<String> use;
    private final Consumer<LocalParts.LocalPart> edit;
    private final Runnable create;
    private final Runnable changed;
    private List<LocalParts.LocalPart> parts = List.of();
    private int page;
    private LocalParts.LocalPart selected;
    private DynamicTexture preview;
    /** As many as fit above the buttons, at any GUI scale. */
    private int rows = MAX_ROWS;
    private EditBox nameBox;
    /** What the rename box holds: the selected part's name to start with, then what was typed. */
    private String nameDraft = "";
    private String confirmDelete = "";
    private Component status = Component.empty();

    /**
     * @param use     told the chosen part's name in a look
     * @param edit    opens the drawing editor on a part
     * @param create  opens the drawing editor on a blank part
     * @param changed told when a part was renamed or deleted, so the lists that show them are read again
     */
    public NpcPartLibraryScreen(Screen parent, String layer, boolean canEdit, Consumer<String> use,
                                Consumer<LocalParts.LocalPart> edit, Runnable create, Runnable changed) {
        super(Component.literal("Your " + layer + " parts"));
        this.parent = parent;
        this.layer = layer;
        this.canEdit = canEdit;
        this.use = use;
        this.edit = edit;
        this.create = create;
        this.changed = changed;
    }

    /** Coming back (from the editor), a half-confirmed delete is forgotten. */
    @Override
    public void added() {
        super.added();
        confirmDelete = "";
        status = Component.empty();
    }

    @Override
    protected void init() {
        parts = LocalParts.list(layer);
        if (selected != null) {
            // Found again by name: renaming or deleting it changed the list.
            selected = parts.stream().filter(part -> part.name().equals(selected.name())).findFirst().orElse(null);
        }
        showPreview();
        int bottom = height - 76;
        // Down to the status line above the buttons.
        rows = Math.max(1, Math.min(MAX_ROWS, (bottom - 16 - TOP) / 22));
        page = Math.min(page, Math.max(0, (parts.size() - 1) / rows));
        int w = Math.min(200, width / 2 - 24);
        int x = width / 2 - w - 8;
        int y = TOP;
        for (int i = page * rows; i < Math.min(parts.size(), (page + 1) * rows); i++) {
            LocalParts.LocalPart part = parts.get(i);
            boolean chosen = selected != null && selected.name().equals(part.name());
            addRenderableWidget(Button.builder(Component.literal(chosen ? "» " + part.name() + " «" : part.name()), pressed -> {
                if (chosen) {
                    // Already chosen: keep whatever was typed for it.
                    return;
                }
                selected = part;
                nameDraft = part.name();
                confirmDelete = "";
                status = Component.empty();
                rebuildWidgets();
            }).bounds(x, y, w, 20).build());
            y += 22;
        }
        Button previous = addRenderableWidget(Button.builder(Component.literal("<"), pressed -> {
            page--;
            rebuildWidgets();
        }).bounds(x, bottom, 20, 20).build());
        previous.active = page > 0;
        Button next = addRenderableWidget(Button.builder(Component.literal(">"), pressed -> {
            page++;
            rebuildWidgets();
        }).bounds(x + w - 20, bottom, 20, 20).build());
        next.active = (page + 1) * rows < parts.size();

        int right = width / 2 + 8;
        int third = (w - 4) / 3;
        Button useButton = addRenderableWidget(Button.builder(Component.literal("Use"), pressed -> {
            use.accept(selected.id());
            minecraft.setScreen(parent);
        }).bounds(right, bottom, third, 20).build());
        useButton.active = selected != null && canEdit;
        Button editButton = addRenderableWidget(Button.builder(Component.literal("Edit"), pressed -> edit.accept(selected))
                .bounds(right + third + 2, bottom, third, 20).build());
        editButton.active = selected != null;
        Button deleteButton = addRenderableWidget(Button.builder(Component.literal("Delete"), pressed -> delete())
                .bounds(right + 2 * (third + 2), bottom, w - 2 * (third + 2), 20).build());
        deleteButton.active = selected != null;

        nameBox = addRenderableWidget(new EditBox(font, right, bottom + 24, w - 64, 20, Component.literal("Name")));
        nameBox.setMaxLength(LocalParts.MAX_NAME);
        nameBox.setHint(Component.literal("New name").withStyle(style -> style.withColor(0x808080)));
        nameBox.setValue(nameDraft);
        nameBox.setResponder(typed -> nameDraft = typed);
        Button renameButton = addRenderableWidget(Button.builder(Component.literal("Rename"), pressed -> rename())
                .bounds(right + w - 60, bottom + 24, 60, 20).build());
        renameButton.active = selected != null;

        addRenderableWidget(Button.builder(Component.literal("New"), pressed -> create.run())
                .bounds(x, bottom + 24, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), pressed -> onClose())
                .bounds(x, bottom + 48, 2 * w + 16, 20).build());
    }

    private void rename() {
        String to = nameBox.getValue().strip();
        if (to.equals(selected.name())) {
            status = Component.literal("Type the new name for \"" + selected.name() + "\" below, then press Rename.");
            return;
        }
        try {
            LocalParts.rename(layer, selected.name(), to);
            status = Component.literal("Renamed \"" + selected.name() + "\" to \"" + to + "\".");
            selected = new LocalParts.LocalPart(to, selected.id(), selected.pixels());
            nameDraft = to;
            changed.run();
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not rename: " + failure.getMessage());
        }
    }

    private void delete() {
        if (!selected.name().equals(confirmDelete)) {
            confirmDelete = selected.name();
            status = Component.literal("Press Delete again to delete \"" + selected.name()
                    + "\". Looks already wearing it keep it.");
            return;
        }
        try {
            LocalParts.delete(layer, selected.name());
            status = Component.literal("Deleted \"" + selected.name() + "\".");
            selected = null;
            nameDraft = "";
            confirmDelete = "";
            changed.run();
            rebuildWidgets();
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not delete: " + failure.getMessage());
        }
    }

    /** The selected part as it is drawn: the flat 64x64 layout, the way the drawing editor shows it. */
    private void showPreview() {
        if (selected == null) {
            return;
        }
        if (preview == null) {
            preview = new DynamicTexture(PartImages.toImage(selected.pixels()));
            minecraft.getTextureManager().register(PREVIEW, preview);
        } else {
            try (NativeImage image = PartImages.toImage(selected.pixels())) {
                preview.getPixels().copyFrom(image);
            }
        }
        preview.upload();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        if (parts.isEmpty()) {
            // Over the list, centred on it as init places it.
            int listWidth = Math.min(200, width / 2 - 24);
            graphics.drawCenteredString(font, "No parts of your own yet: draw one with New.",
                    width / 2 - 8 - listWidth / 2, TOP + 6, 0xA0A0A0);
        }
        if (selected != null && preview != null) {
            int x = width / 2 + 8;
            int size = Math.max(32, Math.min(MAX_PREVIEW, height - 76 - 16 - TOP));
            graphics.fill(x - 1, TOP - 1, x + size + 1, TOP + size + 1, 0xFF404040);
            graphics.blit(PREVIEW, x, TOP, size, size, 0, 0, 64, 64, 64, 64);
        }
        graphics.drawCenteredString(font, status, width / 2, height - 90, 0xA0A0A0);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        if (preview != null) {
            minecraft.getTextureManager().release(PREVIEW);
            preview = null;
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
