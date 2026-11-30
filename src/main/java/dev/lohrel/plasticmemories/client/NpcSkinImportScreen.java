package dev.lohrel.plasticmemories.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.appearance.Wardrobe;
import dev.lohrel.plasticmemories.client.parts.ClientWardrobe;
import dev.lohrel.plasticmemories.appearance.Brush;
import dev.lohrel.plasticmemories.appearance.LayerSorting;
import dev.lohrel.plasticmemories.appearance.SkinImport;
import dev.lohrel.plasticmemories.appearance.SkinImport.Layer;
import dev.lohrel.plasticmemories.client.entity.NpcSkins;
import dev.lohrel.plasticmemories.client.parts.LocalParts;
import dev.lohrel.plasticmemories.client.parts.SkinFiles;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.OutfitSlot;
import dev.lohrel.plasticmemories.npc.Outfit;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import dev.lohrel.plasticmemories.npc.SkinLayout;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

/**
 * Imports a normal skin as our four layers (ADR 020). First a skin is chosen (dropped on the window or
 * picked from the import folder); then its pixels, already sorted by a first guess, are moved between
 * layers with a brush, a wand and a selection, while the NPC beside the canvas wears the result.
 * Saving writes the layers as parts and a preset, and puts the look in the appearance editor.
 */
public final class NpcSkinImportScreen extends Screen {
    /** What each layer is tinted with in the owners view: easy to tell apart on any skin. */
    private static final Map<Layer, Integer> TINT = new EnumMap<>(Map.of(
            Layer.SKIN, 0xFF40C040, Layer.EYES, 0xFF4060FF, Layer.HAIR, 0xFFFFD040, Layer.TOP, 0xFFE040E0,
            Layer.BOTTOM, 0xFF40D0D0, Layer.SHOES, 0xFFFF8030));

    private enum Tool {
        BRUSH("Brush", GLFW.GLFW_KEY_B), WAND("Wand", GLFW.GLFW_KEY_W), SELECT("Select", GLFW.GLFW_KEY_M),
        TONE("Tone", GLFW.GLFW_KEY_T);

        final String label;
        final int key;

        Tool(String label, int key) {
            this.label = label;
            this.key = key;
        }
    }

    /** OWNERS tints each pixel by its layer; RESULT stacks the layers; the rest show one layer alone. */
    private enum View { OWNERS, RESULT, SKIN, EYES, BOTTOM, SHOES, TOP, HAIR }

    private final Screen parent;
    private final PlasticNpc npc;
    private final NpcPreview preview;
    private final NpcAppearance look;
    private final Wardrobe wardrobe;
    private final Consumer<NpcAppearance> apply;

    private LayerSorting sorting;
    /** The skin as read, arms as drawn: sorting starts again from it when the arms are switched. */
    private int[] raw;
    private boolean slim;
    /** Set by a first Back or Escape while sorting; a second leaves and loses the sorting. */
    private boolean confirmBack;
    private String skinName = "";
    private int page;
    private Component status = Component.empty();

    private Tool tool = Tool.WAND;
    private Layer target = Layer.TOP;
    private View view = View.OWNERS;
    private int brushSize = 1;
    private boolean stroking;
    private int[] lastPixel;
    private int[] selectFrom;
    private int[] selection;
    private boolean texturesStale = true;
    private String confirmReplace = "";

    private int zoom;
    private int canvasX;
    private int canvasY;
    private int previewX;
    private int previewWidth;
    private int previewBottom;
    private EditBox nameBox;
    private final List<Button> toolButtons = new ArrayList<>();
    private final Map<Layer, Button> layerButtons = new EnumMap<>(Layer.class);

    private ResourceLocation viewTexture;
    private ResourceLocation previewTexture;
    private DynamicTexture viewImage;
    private DynamicTexture previewImage;

    public NpcSkinImportScreen(Screen parent, PlasticNpc npc, NpcPreview preview, NpcAppearance look,
                               Wardrobe wardrobe, Consumer<NpcAppearance> apply) {
        super(Component.literal("Import a skin: " + npc.getName().getString()));
        this.parent = parent;
        this.npc = npc;
        this.preview = preview;
        this.look = look;
        this.wardrobe = wardrobe;
        this.apply = apply;
    }

    @Override
    protected void init() {
        if (sorting == null) {
            initChoosing();
        } else {
            initSorting();
        }
    }

    /** Choosing a skin: the import folder's files, a page at a time, and the way to drop one in. */
    private void initChoosing() {
        List<Path> files = SkinFiles.listed();
        int w = Math.min(260, width - 32);
        int x = (width - w) / 2;
        int y = 58;
        // As many as fit between the heading and the buttons, with room for the status line.
        int perPage = Math.max(1, (height - 50 - 14 - y) / 22);
        page = Math.min(page, Math.max(0, (files.size() - 1) / perPage));
        for (int i = page * perPage; i < Math.min(files.size(), (page + 1) * perPage); i++) {
            Path file = files.get(i);
            addRenderableWidget(Button.builder(Component.literal(file.getFileName().toString()), pressed -> load(file))
                    .bounds(x, y, w, 20).build());
            y += 22;
        }
        int bottom = height - 50;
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
        next.active = (page + 1) * perPage < files.size();
        addRenderableWidget(next);
        addRenderableWidget(Button.builder(Component.literal("Open import folder"),
                        pressed -> Util.getPlatform().openPath(SkinFiles.folder()))
                .bounds(x + 24, bottom, w - 48, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), pressed -> onClose())
                .bounds(x, bottom + 24, w, 20).build());
    }

    /** Sorting: canvas | tools | the NPC, as in the part editor. */
    private void initSorting() {
        canvasX = 10;
        canvasY = 24;
        zoom = Math.max(2, Math.min((height - 40) / 64, (width - 246) / 64));
        int toolsX = canvasX + 64 * zoom + 10;
        int toolsWidth = Math.clamp((width - toolsX - 16) * 3 / 5, 120, 170);
        previewX = toolsX + toolsWidth + 8;
        previewWidth = Math.max(60, width - previewX - 10);
        int row = height >= 320 ? 22 : height >= 260 ? 18 : 16;
        int buttonHeight = row - 2;
        int half = (toolsWidth - 2) / 2;
        int quarter = (toolsWidth - 6) / 4;

        toolButtons.clear();
        int y = canvasY;
        for (Tool each : Tool.values()) {
            Button button = Button.builder(Component.literal(each.label), pressed -> chooseTool(each))
                    .bounds(toolsX + each.ordinal() * (quarter + 2), y, quarter, buttonHeight).build();
            toolButtons.add(addRenderableWidget(button));
        }
        y += row + 4;
        layerButtons.clear();
        // Three to a row: six layers in the two rows four used to take.
        int third = (toolsWidth - 4) / 3;
        for (Layer each : Layer.values()) {
            int column = each.ordinal() % 3;
            // Room on the left of each for its tint square, drawn in render.
            Button button = Button.builder(Component.literal(pretty(each.name())), pressed -> target = each)
                    .bounds(toolsX + column * (third + 2) + 10, y, third - 10, buttonHeight).build();
            layerButtons.put(each, addRenderableWidget(button));
            if (column == 2) {
                y += row;
            }
        }
        y += 4;
        addRenderableWidget(CycleButton.<View>builder(shown -> Component.literal("View: " + pretty(shown.name())))
                .withValues(View.values()).withInitialValue(view).displayOnlyValue()
                .create(toolsX, y, toolsWidth, buttonHeight, Component.literal("View"), (button, shown) -> {
                    view = shown;
                    texturesStale = true;
                }));
        y += row;
        addRenderableWidget(CycleButton.<Integer>builder(size -> Component.literal("Size " + size))
                .withValues(List.of(1, 2, 3, 4)).withInitialValue(brushSize).displayOnlyValue()
                .create(toolsX, y, half, buttonHeight, Component.literal("Brush size"), (button, size) -> brushSize = size));
        addRenderableWidget(CycleButton.booleanBuilder(Component.literal("Slim arms"), Component.literal("Wide arms"))
                .withInitialValue(slim).displayOnlyValue()
                .create(toolsX + half + 2, y, half, buttonHeight, Component.literal("Arms"), (button, isSlim) -> {
                    // The arms are laid out differently: sorting starts again from the skin as read.
                    slim = isSlim;
                    sorting = sorted(SkinFiles.forArms(raw, slim));
                    status = Component.literal("Arms switched: sorting started again from the skin.");
                    npc.preview(previewLook());
                    texturesStale = true;
                }));
        y += row;
        addRenderableWidget(Button.builder(Component.literal("Undo"), pressed -> undo())
                .bounds(toolsX, y, half, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.literal("Redo"), pressed -> redo())
                .bounds(toolsX + half + 2, y, half, buttonHeight).build());
        y += row;
        addRenderableWidget(Button.builder(Component.literal("Move sel."), pressed -> moveSelection())
                .bounds(toolsX, y, half, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.literal("Deselect"), pressed -> selection = null)
                .bounds(toolsX + half + 2, y, half, buttonHeight).build());

        int saveY = height - 14 - row;
        int nameY = saveY - row;
        int turnY = nameY - row;
        previewBottom = turnY - 4;
        preview.addSliders(this::addRenderableWidget, previewX, turnY, previewWidth, buttonHeight);
        String typed = nameBox != null ? nameBox.getValue() : skinName;
        nameBox = addRenderableWidget(new EditBox(font, previewX, nameY, previewWidth, buttonHeight, Component.literal("Name")));
        // Room for " clothes" after it, inside a part name's limit (SkinImport.validName).
        nameBox.setMaxLength(24);
        nameBox.setHint(Component.literal("Name").withStyle(style -> style.withColor(0x808080)));
        nameBox.setValue(typed);
        // A changed name must be confirmed afresh before it replaces anything.
        nameBox.setResponder(text -> confirmReplace = "");
        int previewHalf = (previewWidth - 2) / 2;
        addRenderableWidget(Button.builder(Component.literal("Save"), pressed -> save())
                .bounds(previewX, saveY, previewHalf, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), pressed -> onClose())
                .bounds(previewX + previewHalf + 2, saveY, previewHalf, buttonHeight).build());

        if (viewImage == null) {
            viewImage = new DynamicTexture(new NativeImage(64, 64, true));
            previewImage = new DynamicTexture(new NativeImage(64, 64, true));
            viewTexture = ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "skin_import/view");
            previewTexture = ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "skin_import/preview");
            minecraft.getTextureManager().register(viewTexture, viewImage);
            minecraft.getTextureManager().register(previewTexture, previewImage);
        }
        npc.preview(previewLook());
        npc.previewTexture(previewTexture);
        texturesStale = true;
    }

    private NpcAppearance previewLook() {
        return look.withSlimArms(slim);
    }

    private static String pretty(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    /** Dropping a PNG on the window, from the file manager. */
    @Override
    public void onFilesDrop(List<Path> files) {
        if (sorting != null) {
            status = Component.literal("Go Back first to import another skin; this one is not saved.");
            return;
        }
        files.stream().filter(file -> file.toString().toLowerCase(Locale.ROOT).endsWith(".png"))
                .findFirst().ifPresentOrElse(this::load,
                        () -> status = Component.literal("That is not a PNG file."));
    }

    private void load(Path file) {
        SkinFiles.Skin skin = SkinFiles.read(file);
        if (skin == null) {
            status = Component.literal("Not a skin: it must be a 64x64 or 64x32 PNG.");
            return;
        }
        raw = skin.pixels();
        slim = skin.slim();
        sorting = sorted(SkinFiles.forArms(raw, slim));
        confirmBack = false;
        confirmReplace = "";
        skinName = SkinImport.validName(skin.name()) ? skin.name() : "";
        nameBox = null;
        status = Component.literal("A first guess: fix it with the wand, brush or selection, then Save.");
        rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (sorting == null) {
            graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
            graphics.drawCenteredString(font, "Drag a skin PNG onto this window, or pick one from the import folder:",
                    width / 2, 32, 0xC0C0C0);
            graphics.drawCenteredString(font, status, width / 2, height - 62, 0xFF8080);
            return;
        }
        if (texturesStale) {
            refreshTextures();
        }
        drawCanvas(graphics, mouseX, mouseY);
        Button chosen = toolButtons.get(tool.ordinal());
        graphics.renderOutline(chosen.getX() - 1, chosen.getY() - 1, chosen.getWidth() + 2, chosen.getHeight() + 2,
                0xFFFFFF55);
        for (Layer each : Layer.values()) {
            Button button = layerButtons.get(each);
            graphics.fill(button.getX() - 9, button.getY() + 3, button.getX() - 2, button.getY() + button.getHeight() - 3,
                    TINT.get(each));
            if (each == target) {
                graphics.renderOutline(button.getX() - 1, button.getY() - 1, button.getWidth() + 2,
                        button.getHeight() + 2, 0xFFFFFF55);
            }
        }
        if (previewBottom - canvasY > 30) {
            preview.render(graphics, previewX, canvasY, previewX + previewWidth, previewBottom,
                    Math.max(10, (int) ((previewBottom - canvasY) * 0.9f / (1.8f * NpcAppearance.MAX_HEIGHT))),
                    0.0625f + (1.8f * look.height() - npc.getBbHeight()) / 2, npc);
        }
        String line = font.plainSubstrByWidth(status.getString(), width - canvasX - 4);
        graphics.drawString(font, line, canvasX, height - 11, 0xA0A0A0);
    }

    private void drawCanvas(GuiGraphics graphics, int mouseX, int mouseY) {
        int size = 64 * zoom;
        graphics.fill(canvasX - 1, canvasY - 1, canvasX + size + 1, canvasY + size + 1, 0xFF101010);
        // Batched: thousands of small fills, one draw instead of one each.
        graphics.drawManaged(() -> {
            for (SkinLayout.Face face : SkinLayout.FACES) {
                if (face.box().flat()) {
                    continue;
                }
                for (int ty = face.y(); ty < face.y() + face.height(); ty++) {
                    for (int tx = face.x(); tx < face.x() + face.width(); tx++) {
                        graphics.fill(canvasX + tx * zoom, canvasY + ty * zoom, canvasX + (tx + 1) * zoom,
                                canvasY + (ty + 1) * zoom, ((tx >> 1) + (ty >> 1)) % 2 == 0 ? 0xFF9A9A9A : 0xFF7E7E7E);
                    }
                }
            }
        });
        RenderSystem.enableBlend();
        graphics.blit(viewTexture, canvasX, canvasY, size, size, 0, 0, 64, 64, 64, 64);
        RenderSystem.disableBlend();
        for (SkinLayout.Face face : SkinLayout.FACES) {
            if (!face.box().flat()) {
                graphics.renderOutline(canvasX + face.x() * zoom, canvasY + face.y() * zoom, face.width() * zoom,
                        face.height() * zoom, 0x50FFFFFF);
            }
        }
        if (selection != null) {
            int x = canvasX + selection[0] * zoom;
            int y = canvasY + selection[1] * zoom;
            int w = (selection[2] - selection[0] + 1) * zoom;
            int h = (selection[3] - selection[1] + 1) * zoom;
            graphics.renderOutline(x - 1, y - 1, w + 2, h + 2, 0xFFFFFFFF);
            graphics.renderOutline(x, y, w, h, 0xFF000000);
        }
        int[] hovered = texel(mouseX, mouseY);
        if (hovered != null) {
            List<int[]> points = tool == Tool.BRUSH
                    ? new Brush(brushSize, Brush.Shape.SQUARE, Brush.Mode.NORMAL).footprint(hovered[0], hovered[1])
                    : List.of(hovered);
            for (int[] point : points) {
                if (point[0] >= 0 && point[1] >= 0 && point[0] < 64 && point[1] < 64) {
                    graphics.renderOutline(canvasX + point[0] * zoom - 1, canvasY + point[1] * zoom - 1,
                            zoom + 2, zoom + 2, 0xFFFFFFFF);
                }
            }
            Layer owner = sorting.owner(hovered[0], hovered[1]);
            String where = SkinLayout.faceAt(hovered[0], hovered[1]).filter(face -> !face.box().flat())
                    .map(SkinLayout.Face::label).orElse("not part of a skin")
                    + (owner == null ? "" : ": " + pretty(owner.name()));
            graphics.drawString(font, font.plainSubstrByWidth(where, previewX - canvasX - 8), canvasX, 8, 0xC0C0C0);
        } else {
            graphics.drawString(font, title, canvasX, 8, 0xFFFFFF);
        }
    }

    private void refreshTextures() {
        texturesStale = false;
        Map<Layer, int[]> layers = new EnumMap<>(Layer.class);
        for (Layer each : Layer.values()) {
            layers.put(each, sorting.layer(each));
        }
        NativeImage pixels = viewImage.getPixels();
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                pixels.setPixelRGBA(x, y, toAbgr(viewColour(layers, x, y)));
            }
        }
        viewImage.upload();
        Map<String, byte[]> given = new HashMap<>();
        for (Layer each : Layer.values()) {
            given.put(each.folder, SkinImport.toRgba(layers.get(each)));
        }
        try (NativeImage dressed = NpcSkins.compose(
                List.of("skin/import", "eyes/import", "bottom/import", "shoes/import", "top/import", "hair/import"),
                given, slim, NpcExpression.NEUTRAL)) {
            previewImage.getPixels().copyFrom(dressed);
        }
        previewImage.upload();
    }

    private int viewColour(Map<Layer, int[]> layers, int x, int y) {
        int i = y * 64 + x;
        return switch (view) {
            case OWNERS -> {
                Layer owner = sorting.owner(x, y);
                yield owner == null ? 0 : mix(sorting.source(x, y), TINT.get(owner));
            }
            case RESULT -> {
                int colour = 0;
                for (Layer each : Layer.values()) {
                    colour = over(colour, layers.get(each)[i]);
                }
                yield colour;
            }
            default -> layers.get(Layer.valueOf(view.name()))[i];
        };
    }

    /** The pixel's colour pulled a little under half way toward its layer's tint, keeping its alpha. */
    private static int mix(int colour, int tint) {
        int result = colour & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int c = (colour >> shift) & 0xFF;
            int t = (tint >> shift) & 0xFF;
            result |= (c + (t - c) * 45 / 100) << shift;
        }
        return result;
    }

    private static int over(int below, int above) {
        int alpha = above >>> 24;
        if (alpha == 255 || (below >>> 24) == 0) {
            return alpha == 0 ? below : above;
        }
        if (alpha == 0) {
            return below;
        }
        int result = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int b = (below >> shift) & 0xFF;
            int a = (above >> shift) & 0xFF;
            result |= ((a * alpha + b * (255 - alpha)) / 255) << shift;
        }
        return result;
    }

    private static int toAbgr(int argb) {
        return (argb & 0xFF00FF00) | (argb & 0xFF) << 16 | (argb >> 16) & 0xFF;
    }

    @Nullable
    private int[] texel(double mouseX, double mouseY) {
        int tx = (int) Math.floor((mouseX - canvasX) / zoom);
        int ty = (int) Math.floor((mouseY - canvasY) / zoom);
        return tx >= 0 && ty >= 0 && tx < 64 && ty < 64 ? new int[] {tx, ty} : null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button) || sorting == null) {
            return true;
        }
        int[] at = texel(mouseX, mouseY);
        if (at == null || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        setFocused(null);
        // Back asks again after anything else is done: the question was about leaving then.
        confirmBack = false;
        switch (tool) {
            case WAND -> {
                sorting.wand(at[0], at[1], target);
                changed();
            }
            case TONE -> {
                int picked = sorting.source(at[0], at[1]);
                if ((picked >>> 24) == 0) {
                    status = Component.literal("That pixel is clear: pick a coloured one.");
                } else {
                    sorting.setTone(picked);
                    status = Component.literal("Skin tone taken: the skin layer's gaps are filled with it.");
                    changed();
                }
            }
            case SELECT -> {
                selectFrom = at;
                selection = new int[] {at[0], at[1], at[0], at[1]};
            }
            case BRUSH -> {
                stroking = true;
                lastPixel = at;
                sorting.beginStroke();
                dab(at[0], at[1]);
                changed();
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (sorting != null && selectFrom != null) {
            int x = Math.clamp((int) Math.floor((mouseX - canvasX) / zoom), 0, 63);
            int y = Math.clamp((int) Math.floor((mouseY - canvasY) / zoom), 0, 63);
            selection = new int[] {Math.min(selectFrom[0], x), Math.min(selectFrom[1], y),
                    Math.max(selectFrom[0], x), Math.max(selectFrom[1], y)};
            return true;
        }
        if (!stroking) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        int[] at = texel(mouseX, mouseY);
        if (at != null) {
            int[] from = lastPixel != null ? lastPixel : at;
            line(from[0], from[1], at[0], at[1]);
            changed();
        }
        lastPixel = at;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        stroking = false;
        selectFrom = null;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void dab(int x, int y) {
        for (int[] point : new Brush(brushSize, Brush.Shape.SQUARE, Brush.Mode.NORMAL).footprint(x, y)) {
            sorting.assign(point[0], point[1], target);
        }
    }

    /** A dragged stroke joined up, so a quick mouse leaves no gaps (Bresenham). */
    private void line(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int error = dx + dy;
        while (true) {
            dab(x0, y0);
            if (x0 == x1 && y0 == y1) {
                return;
            }
            int twice = 2 * error;
            if (twice >= dy) {
                error += dy;
                x0 += sx;
            }
            if (twice <= dx) {
                error += dx;
                y0 += sy;
            }
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (sorting != null) {
            if (hasControlDown() && keyCode == GLFW.GLFW_KEY_Z) {
                if (hasShiftDown()) {
                    redo();
                } else {
                    undo();
                }
                return true;
            }
            if (hasControlDown() && keyCode == GLFW.GLFW_KEY_Y) {
                redo();
                return true;
            }
            if (!(getFocused() instanceof EditBox)) {
                for (Tool each : Tool.values()) {
                    if (keyCode == each.key) {
                        chooseTool(each);
                        return true;
                    }
                }
                if (keyCode >= GLFW.GLFW_KEY_1 && keyCode < GLFW.GLFW_KEY_1 + Layer.values().length) {
                    target = Layer.values()[keyCode - GLFW.GLFW_KEY_1];
                    return true;
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void chooseTool(Tool chosen) {
        tool = chosen;
        confirmBack = false;
        status = Component.literal(switch (chosen) {
            case BRUSH -> "Brush (B): paint pixels into the chosen layer. 1-6 pick the layer, in the order shown.";
            case WAND -> "Wand (W): one click moves a patch of one colour.";
            case SELECT -> "Select (M): drag, then Move sel.";
            case TONE -> "Tone (T): click the skin colour to fill the skin's gaps with.";
        });
    }

    private void moveSelection() {
        if (selection == null) {
            status = Component.literal("Select an area first (M, then drag).");
            return;
        }
        sorting.assignRect(selection[0], selection[1], selection[2], selection[3], target);
        changed();
    }

    private void undo() {
        stroking = false;
        if (sorting.undo()) {
            changed();
        }
    }

    private void redo() {
        stroking = false;
        if (sorting.redo()) {
            changed();
        }
    }

    private void changed() {
        texturesStale = true;
        confirmBack = false;
    }

    /** Where an import of this name kept its clothes before they were split into top, bottom and shoes. */
    private static java.nio.file.Path oldClothes(String name) {
        return LocalParts.folder("clothes").resolve(name + " clothes.png");
    }

    /** Sorted by the first guess, with the built-in underclothes under the clothes (ADR 032 §10). */
    private static LayerSorting sorted(int[] skin) {
        LayerSorting sorting = new LayerSorting(skin);
        byte[] light = NpcSkins.pixelsOf("skin/" + AppearanceParts.SKINS.get(0));
        if (light != null) {
            int[] argb = new int[64 * 64];
            for (int i = 0; i < argb.length; i++) {
                argb[i] = (light[i * 4 + 3] & 0xFF) << 24 | (light[i * 4] & 0xFF) << 16 | (light[i * 4 + 1] & 0xFF) << 8
                        | (light[i * 4 + 2] & 0xFF);
            }
            sorting.setUnderclothes(SkinImport.underclothes(argb));
        }
        return sorting;
    }

    /** Saves the layers as parts ("Mia skin", ...), empty ones left out, and a preset; then back, dressed. */
    private void save() {
        String name = nameBox.getValue().strip();
        if (!SkinImport.validName(name)) {
            status = Component.literal("Name it first: up to 24 letters, digits, spaces, - or _.");
            return;
        }
        boolean presetExists = wardrobe.lookExists(name);
        // Checked before anything is written: no parts left behind without their saved look.
        if (!wardrobe.canSaveLook(name)) {
            status = Component.literal("Too many saved looks: delete one in Presets first.");
            return;
        }
        boolean exists = presetExists || Files.exists(oldClothes(name));
        for (Layer each : Layer.values()) {
            exists |= Files.exists(LocalParts.folder(each.folder).resolve(name + " " + each.folder + ".png"));
        }
        if (exists && !name.equalsIgnoreCase(confirmReplace)) {
            confirmReplace = name;
            status = Component.literal("\"" + name + "\" exists. Save again to replace it.");
            return;
        }
        try {
            // An import of this name from before clothes were split: its one clothes part is replaced too.
            Files.deleteIfExists(oldClothes(name));
            Map<Layer, String> ids = new EnumMap<>(Layer.class);
            for (Layer each : Layer.values()) {
                int[] pixels = sorting.layer(each);
                if (each != Layer.SKIN && SkinImport.empty(pixels)) {
                    // Replacing an import that had this layer: its old part would be left over.
                    Files.deleteIfExists(LocalParts.folder(each.folder).resolve(name + " " + each.folder + ".png"));
                    ids.put(each, "");
                } else {
                    ids.put(each, LocalParts.save(each.folder, name + " " + each.folder, SkinImport.toRgba(pixels)));
                }
            }
            // Her everyday outfit becomes the skin's clothes: top, bottom and shoes, no full outfit over them.
            // All of it: a hat or accessory she wore before would sit over the imported hair and clothes.
            Outfit everyday = Outfit.EMPTY
                    .with(OutfitSlot.HAIR, ids.get(Layer.HAIR)).with(OutfitSlot.TOP, ids.get(Layer.TOP))
                    .with(OutfitSlot.BOTTOM, ids.get(Layer.BOTTOM)).with(OutfitSlot.SHOES, ids.get(Layer.SHOES))
                    .with(OutfitSlot.FULL, "");
            NpcAppearance imported = look.withSkin(ids.get(Layer.SKIN)).withEyes(ids.get(Layer.EYES))
                    .withOutfit(Occasion.EVERYDAY, everyday).withSlimArms(slim);
            // The new parts become items first, so the saved look names them and follows their redraws.
            ClientWardrobe.sync();
            wardrobe.saveLook(name, imported);
            apply.accept(imported);
            minecraft.setScreen(parent);
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not save: " + failure.getMessage());
        }
    }

    @Override
    public void onClose() {
        if (sorting != null) {
            // Back from sorting goes to choosing another skin (asked first: the sorting is lost);
            // from choosing, to the appearance editor.
            if (!confirmBack) {
                confirmBack = true;
                status = Component.literal("Not saved. Back again to leave this skin.");
                return;
            }
            sorting = null;
            status = Component.empty();
            npc.previewTexture(null);
            npc.preview(null);
            rebuildWidgets();
            return;
        }
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        npc.previewTexture(null);
        npc.preview(null);
        if (viewTexture != null) {
            minecraft.getTextureManager().release(viewTexture);
            minecraft.getTextureManager().release(previewTexture);
        }
        super.removed();
    }
}
