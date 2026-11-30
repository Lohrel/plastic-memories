package dev.lohrel.plasticmemories.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.appearance.Brush;
import dev.lohrel.plasticmemories.appearance.HexColour;
import dev.lohrel.plasticmemories.appearance.PixelCanvas;
import dev.lohrel.plasticmemories.appearance.RecentColours;
import dev.lohrel.plasticmemories.client.entity.NpcSkins;
import dev.lohrel.plasticmemories.appearance.ItemKind;
import dev.lohrel.plasticmemories.appearance.SlotArea;
import dev.lohrel.plasticmemories.client.parts.ClientWardrobe;
import dev.lohrel.plasticmemories.client.parts.LocalParts;
import dev.lohrel.plasticmemories.client.parts.PartImages;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.npc.ChestArea;
import dev.lohrel.plasticmemories.npc.FaceArea;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.Outfit;
import dev.lohrel.plasticmemories.npc.OutfitSlot;
import dev.lohrel.plasticmemories.npc.SkinLayout;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Draws one layer of an NPC's look (ADR 018) on the unfolded 64x64 skin layout, with the NPC beside it
 * wearing the drawing as it is made. The other layers show faded under the canvas. The drawing is saved
 * as a PNG in the player's own folder; nothing reaches the NPC until the appearance editor's Save.
 *
 * <p>Three columns: the canvas; the tools with the colours under them; the NPC, with the name and
 * Save under it.
 */
public final class NpcPartEditorScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger(NpcPartEditorScreen.class);
    private static final int[] PALETTE = {
            0xFF000000, 0xFF7F7F7F, 0xFFC0C0C0, 0xFFFFFFFF, 0xFFECC8AA, 0xFFCDA078, 0xFFA06E4B, 0xFF64412D,
            0xFF5F3C23, 0xFFE1BE6E, 0xFF96371E, 0xFFB4465A, 0xFF466E96, 0xFF3C8C46, 0xFF6E508C, 0xFFE6C832};
    /** Every kind of layer in the order a look stacks them (NpcAppearance.layers), bottom first. */
    private static final List<String> STACK = List.of("skin", "eyes", "bottom", "shoes", "top", "clothes", "hair",
            "hat", "accessory");

    private enum Tool {
        PENCIL("Pencil", GLFW.GLFW_KEY_B), ERASER("Eraser", GLFW.GLFW_KEY_E), FILL("Fill", GLFW.GLFW_KEY_G),
        PICKER("Pick", GLFW.GLFW_KEY_I), SELECT("Select", GLFW.GLFW_KEY_M);

        final String label;
        final int key;

        Tool(String label, int key) {
            this.label = label;
            this.key = key;
        }
    }

    private final Screen parent;
    private final PlasticNpc npc;
    private final NpcAppearance look;
    private final String layer;
    /** The outfit the drawing is worn in, and its slot (none for the body's skin and eyes). */
    private final Occasion occasion;
    @Nullable
    private final OutfitSlot slot;
    @Nullable
    private final String startName;
    private final Saved onSaved;

    /** Told what was saved: the part's name in a look, the item's name, and whether it was a new copy. */
    @FunctionalInterface
    public interface Saved {
        void saved(String id, String name, boolean copy);
    }
    private final PixelCanvas canvas;
    private final RecentColours recent = new RecentColours();
    private final ColourPicker picker = new ColourPicker(this::pickedColour);
    private final NpcPreview preview;

    private Tool tool = Tool.PENCIL;
    private int brushSize = 1;
    private Brush.Shape brushShape = Brush.Shape.SQUARE;
    private Brush.Mode brushMode = Brush.Mode.NORMAL;
    private int colour = 0xFF64412D;
    private boolean changed;
    private boolean texturesStale = true;
    private boolean stroking;
    private int strokeButton;
    /** The brush this stroke paints with, fixed when it starts: the right button always erases plainly. */
    private Brush strokeBrush;
    private boolean hinted;
    private int[] lastPixel;
    /** Where a selection drag began, or null when not selecting. */
    private int[] selectFrom;
    private boolean selectMoved;
    /** Set while the hex box is written from code, so its change handler does not echo back. */
    private boolean writingHex;
    private String confirmReplace = "";
    private boolean confirmDiscard;
    private Component status = Component.empty();

    private int zoom;
    private int canvasX;
    private int canvasY;
    private int colourX;
    private int previewX;
    private int previewWidth;
    private int previewBottom;
    private int swatch;
    private int paletteX;
    private int paletteY;
    private int recentY;
    private EditBox hexBox;
    private EditBox nameBox;
    private final List<Button> toolButtons = new ArrayList<>();
    /** The kind of item drawn, when it keeps to an area of the body (a top, shoes); null when it does not. */
    @Nullable
    private final ItemKind kept;
    /** "Paint anywhere": the area lifted, for the rare item that needs it, such as a long coat. */
    private boolean anywhere;

    private ResourceLocation canvasTexture;
    private ResourceLocation onionTexture;
    private ResourceLocation previewTexture;
    private DynamicTexture canvasImage;
    private DynamicTexture onionImage;
    private DynamicTexture previewImage;
    /** The look's other layers, stacked once per face shown: those under the drawing and those over it. */
    private final Map<NpcExpression, byte[][]> beside = new EnumMap<>(NpcExpression.class);
    /** The face the NPC beside the canvas shows, to try the expressions out. */
    private NpcExpression previewFace = NpcExpression.NEUTRAL;

    /**
     * @param start the pixels to begin from, or null for a blank canvas
     * @param startName the player's own part this drawing began as, if any: saving under it needs no
     *                  confirmation, and saving under another name renames it
     * @param onSaved told the saved part's name in a look
     */
    public NpcPartEditorScreen(Screen parent, PlasticNpc npc, NpcPreview preview, NpcAppearance look, String layer,
                               Occasion occasion, @Nullable OutfitSlot slot,
                               @Nullable byte[] start, @Nullable String startName, Saved onSaved) {
        super(Component.literal("Draw " + layer + ": " + npc.getName().getString()));
        this.parent = parent;
        this.npc = npc;
        this.preview = preview;
        this.look = look;
        this.layer = layer;
        this.occasion = occasion;
        this.slot = slot;
        ItemKind kind = ItemKind.byFolder(layer).orElse(ItemKind.ACCESSORY);
        this.kept = kind == ItemKind.SKIN || kind == ItemKind.EYES || kind == ItemKind.ACCESSORY ? null : kind;
        this.startName = startName;
        this.onSaved = onSaved;
        this.canvas = start == null ? PixelCanvas.blank() : PixelCanvas.fromRgba(start);
        // On the eyes layer, the expression faces start as the game makes them from the eyes (ADR 019).
        canvas.setEyesLayer(layer.equals("eyes"));
        // The chest's own area starts as the torso at double size, ready to be touched up (ChestArea).
        canvas.adoptDerivedAreas();
        picker.set(colour);
        applyArea();
    }

    /** A line to show under the drawing as it opens, instead of the usual hint. */
    public NpcPartEditorScreen withHint(String text) {
        hinted = true;
        status = Component.literal(text);
        return this;
    }

    private void applyArea() {
        canvas.setArea(kept == null || anywhere ? null : (x, y) -> SlotArea.allows(kept, x, y));
    }

    @Override
    protected void init() {
        canvasX = 10;
        canvasY = 24;
        // As big as fits beside the two narrowest columns (tools 120, the NPC 80, and the gaps).
        zoom = Math.max(2, Math.min((height - 40) / 64, (width - 246) / 64));
        int toolsX = canvasX + 64 * zoom + 10;
        int toolsWidth = Math.clamp((width - toolsX - 16) * 3 / 5, 120, 170);
        previewX = toolsX + toolsWidth + 8;
        previewWidth = Math.max(60, width - previewX - 10);
        // Shorter rows on short screens (1280x720 on auto GUI scale is 240 high), so the colours fit.
        int row = height >= 320 ? 22 : height >= 260 ? 18 : 16;
        int buttonHeight = row - 2;
        int third = (toolsWidth - 4) / 3;
        int half = (toolsWidth - 2) / 2;

        // The tools column: buttons, three to a row, then the colours under them at the same width.
        toolButtons.clear();
        int y = canvasY;
        for (Tool each : Tool.values()) {
            int column = each.ordinal() % 3;
            Button button = Button.builder(Component.literal(each.label), pressed -> chooseTool(each))
                    .bounds(toolsX + column * (third + 2), y, third, buttonHeight).build();
            toolButtons.add(addRenderableWidget(button));
            if (column == 2) {
                y += row;
            }
        }
        addRenderableWidget(CycleButton.booleanBuilder(Component.literal("Mirrored"), Component.literal("No mirror"))
                .withInitialValue(canvas.mirror()).displayOnlyValue()
                .create(toolsX + 2 * (third + 2), y, third, buttonHeight, Component.literal("Mirror"),
                        (button, on) -> canvas.setMirror(on)))
                .setTooltip(Tooltip.create(Component.literal("Paint both sides of the body at once")));
        y += row;
        addRenderableWidget(CycleButton.<Integer>builder(size -> Component.literal("Size " + size))
                .withValues(List.of(1, 2, 3, 4)).withInitialValue(brushSize).displayOnlyValue()
                .create(toolsX, y, third, buttonHeight, Component.literal("Brush size"),
                        (button, size) -> brushSize = size));
        addRenderableWidget(CycleButton.<Brush.Shape>builder(shape -> Component.literal(pretty(shape.name())))
                .withValues(Brush.Shape.values()).withInitialValue(brushShape).displayOnlyValue()
                .create(toolsX + third + 2, y, third, buttonHeight, Component.literal("Shape"),
                        (button, shape) -> brushShape = shape));
        addRenderableWidget(CycleButton.<Brush.Mode>builder(mode -> Component.literal(pretty(mode.name())))
                .withValues(Brush.Mode.values()).withInitialValue(brushMode).displayOnlyValue()
                .create(toolsX + 2 * (third + 2), y, third, buttonHeight, Component.literal("Mode"),
                        (button, mode) -> brushMode = mode));
        y += row;
        addRenderableWidget(Button.builder(Component.literal("Undo"), pressed -> undo())
                .bounds(toolsX, y, third, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.literal("Redo"), pressed -> redo())
                .bounds(toolsX + third + 2, y, third, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.literal("Clear all"), pressed -> clear())
                .bounds(toolsX + 2 * (third + 2), y, third, buttonHeight).build());
        y += row;
        addRenderableWidget(Button.builder(Component.literal("Fill sel."), pressed -> fillSelection())
                .bounds(toolsX, y, third, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.literal("Erase sel."), pressed -> eraseSelection())
                .bounds(toolsX + third + 2, y, third, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.literal("Deselect"), pressed -> canvas.deselect())
                .bounds(toolsX + 2 * (third + 2), y, third, buttonHeight).build());
        y += row;
        addRenderableWidget(Button.builder(Component.literal("Refit chest"), pressed -> refitChest())
                .bounds(toolsX, y, kept == null ? toolsWidth : half, buttonHeight).build());
        if (kept != null) {
            addRenderableWidget(CycleButton.booleanBuilder(Component.literal("Anywhere"), Component.literal("In its area"))
                    .withInitialValue(anywhere).displayOnlyValue()
                    .create(toolsX + half + 2, y, toolsWidth - half - 2, buttonHeight, Component.literal("Area"),
                            (button, on) -> {
                                anywhere = on;
                                applyArea();
                            }))
                    .setTooltip(Tooltip.create(Component.literal("In its area: paint stays where this kind of item "
                            + "goes, so it fits with the rest. Anywhere: for the rare one that needs more, a long coat.")));
        }
        y += row + 4;

        // The colours: the picker with the palette (4 by 4) beside it, then the hex box, then the
        // colours last used. The picker takes whatever height is left.
        colourX = toolsX;
        swatch = height >= 260 ? 12 : 10;
        int paletteWidth = 4 * (swatch + 2);
        int underPicker = 4 + 22 + (swatch + 2) + 4;
        int square = Math.clamp(height - 14 - y - 11 - underPicker, 30,
                Math.min(toolsWidth - 11 - 4 - paletteWidth, 128));
        picker.place(colourX, y, square);
        paletteX = colourX + square + 11 + 4;
        paletteY = y;
        y += Math.max(square + 11, 4 * (swatch + 2)) + 4;
        int hexY = y;
        hexBox = addRenderableWidget(new EditBox(font, colourX + 22, hexY, Math.min(80, toolsWidth - 22), 18,
                Component.literal("Colour")));
        hexBox.setMaxLength(9);
        writeHex();
        hexBox.setResponder(text -> {
            Integer parsed = HexColour.parse(text);
            if (!writingHex && parsed != null) {
                colour = parsed;
                picker.set(parsed);
            }
        });
        y += 22;
        recentY = y;

        // The NPC's column: the NPC as tall as it fits, then the name and Save/Cancel under it.
        int saveY = height - 14 - row;
        int nameY = saveY - row;
        int turnY = nameY - row;
        int faceY = turnY - row;
        previewBottom = faceY - 4;
        addRenderableWidget(CycleButton.<NpcExpression>builder(face -> Component.literal("Face: " + pretty(face.name())))
                .withValues(NpcExpression.values()).withInitialValue(previewFace).displayOnlyValue()
                .create(previewX, faceY, previewWidth, buttonHeight, Component.literal("Face"), (button, face) -> {
                    previewFace = face;
                    texturesStale = true;
                }));
        preview.addSliders(this::addRenderableWidget, previewX, turnY, previewWidth, buttonHeight);
        // A resize builds the screen again: what was typed stays.
        String typed = nameBox != null ? nameBox.getValue() : startName;
        nameBox = addRenderableWidget(new EditBox(font, previewX, nameY, previewWidth, buttonHeight,
                Component.literal("Name")));
        nameBox.setMaxLength(LocalParts.MAX_NAME);
        nameBox.setHint(Component.literal("Name this part").withStyle(style -> style.withColor(0x808080)));
        if (typed != null) {
            nameBox.setValue(typed);
        }
        // Under a new name, one of the player's own parts is renamed by Save, or copied by Save copy.
        int saveWidth = (previewWidth - 4) / 3;
        Button saveButton = addRenderableWidget(Button.builder(saveLabel(nameBox.getValue()), pressed -> save(true))
                .bounds(previewX, saveY, saveWidth, buttonHeight).build());
        Button copyButton = addRenderableWidget(Button.builder(Component.literal("Save copy"), pressed -> save(false))
                .bounds(previewX + saveWidth + 2, saveY, saveWidth, buttonHeight).build());
        copyButton.active = renames(nameBox.getValue());
        nameBox.setResponder(typedName -> {
            saveButton.setMessage(saveLabel(typedName));
            copyButton.active = renames(typedName);
        });
        addRenderableWidget(Button.builder(Component.literal("Cancel"), pressed -> onClose())
                .bounds(previewX + 2 * (saveWidth + 2), saveY, previewWidth - 2 * (saveWidth + 2), buttonHeight).build());

        if (canvasImage == null) {
            canvasImage = new DynamicTexture(new NativeImage(64, 64, true));
            onionImage = new DynamicTexture(new NativeImage(64, 64, true));
            previewImage = new DynamicTexture(new NativeImage(64, 64, true));
            var textures = minecraft.getTextureManager();
            canvasTexture = texture("canvas");
            onionTexture = texture("onion");
            previewTexture = texture("preview");
            textures.register(canvasTexture, canvasImage);
            textures.register(onionTexture, onionImage);
            textures.register(previewTexture, previewImage);
            try (NativeImage onion = NpcSkins.compose(layers(false), Map.of(), false, NpcExpression.NEUTRAL)) {
                onionImage.getPixels().copyFrom(onion);
            }
            onionImage.upload();
        }
        npc.preview(look);
        npc.previewTexture(previewTexture);
        texturesStale = true;
        if (layer.equals("skin") && !hinted) {
            hinted = true;
            status = Component.literal("Skin: clear pixels show as holes in the NPC.");
        }
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "part_editor/" + name);
    }

    private static String pretty(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    /**
     * The layers she wears for the occasion, in stacking order, with the drawing's own place taken by a
     * stand-in the canvas replaces, or left out. The stand-in goes where the layer is stacked even when
     * the look has nothing there yet.
     */
    private List<String> layers(boolean withThisOne) {
        List<String> layers = new ArrayList<>();
        for (String each : without().layers(occasion)) {
            String kind = each.substring(0, each.indexOf('/'));
            // A full outfit is worn instead of top and bottom, so drawing one shows them gone.
            boolean replaced = layer.equals("clothes") && (kind.equals("top") || kind.equals("bottom"));
            if (!replaced && !each.endsWith("/")) {
                layers.add(each);
            }
        }
        if (withThisOne) {
            int at = 0;
            while (at < layers.size() && STACK.indexOf(kindOf(layers.get(at))) < STACK.indexOf(layer)) {
                at++;
            }
            layers.add(at, layer + "/drawing");
        }
        return layers;
    }

    /** The look with nothing in the place being drawn: only that slot, so other accessories stay. */
    private NpcAppearance without() {
        if (slot == null) {
            return layer.equals("skin") ? look.withSkin("") : look.withEyes("");
        }
        Outfit outfit = look.outfits().get(occasion);
        return outfit == null ? look : look.withOutfit(occasion, outfit.with(slot, ""));
    }

    private static String kindOf(String layerPath) {
        return layerPath.substring(0, layerPath.indexOf('/'));
    }

    /** The look's other layers with this face, under the drawing and over it, stacked. */
    private byte[][] stackOthers(NpcExpression face) {
        try (NativeImage under = NpcSkins.compose(layersBeside(true), Map.of(), false, face);
             NativeImage over = NpcSkins.compose(layersBeside(false), Map.of(), false, face)) {
            return new byte[][] {PartImages.toRgba(under), PartImages.toRgba(over)};
        }
    }

    /** The look's layers under this one (true) or over it (false). */
    private List<String> layersBeside(boolean under) {
        List<String> all = layers(true);
        int at = all.indexOf(layer + "/drawing");
        return under ? all.subList(0, at) : all.subList(at + 1, all.size());
    }

    private Brush brush() {
        return new Brush(brushSize, brushShape, tool == Tool.ERASER ? Brush.Mode.NORMAL : brushMode);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (texturesStale) {
            refreshTextures();
        }
        if (texel(mouseX, mouseY) == null) {
            graphics.drawString(font, title, canvasX, 8, 0xFFFFFF);
        }
        drawCanvas(graphics, mouseX, mouseY);

        Button chosen = toolButtons.get(tool.ordinal());
        graphics.renderOutline(chosen.getX() - 1, chosen.getY() - 1, chosen.getWidth() + 2, chosen.getHeight() + 2,
                0xFFFFFF55);

        if (previewBottom - canvasY > 30) {
            preview.render(graphics, previewX, canvasY, previewX + previewWidth, previewBottom,
                    Math.max(10, (int) ((previewBottom - canvasY) * 0.9f / (1.8f * NpcAppearance.MAX_HEIGHT))),
                    0.0625f + (1.8f * look.height() - npc.getBbHeight()) / 2, npc);
        }
        picker.render(graphics);
        int hexY = hexBox.getY();
        graphics.fill(colourX, hexY, colourX + 18, hexY + 18, 0xFF000000);
        graphics.fill(colourX + 1, hexY + 1, colourX + 17, hexY + 17, colour);
        for (int i = 0; i < PALETTE.length; i++) {
            drawSwatch(graphics, paletteX + (i % 4) * (swatch + 2), paletteY + (i / 4) * (swatch + 2), PALETTE[i]);
        }
        List<Integer> used = recent.list();
        for (int i = 0; i < used.size(); i++) {
            drawSwatch(graphics, colourX + i * (swatch + 2), recentY, used.get(i));
        }
        // One line, cut to the screen: long messages must never run off the edge.
        String line = font.plainSubstrByWidth(status.getString(), width - canvasX - 4);
        graphics.drawString(font, line, canvasX, height - 11, 0xA0A0A0);
    }

    private void drawSwatch(GuiGraphics graphics, int x, int y, int argb) {
        graphics.fill(x, y, x + swatch, y + swatch, argb);
        if (argb == colour) {
            graphics.renderOutline(x - 1, y - 1, swatch + 2, swatch + 2, 0xFFFFFFFF);
        }
    }

    private void drawCanvas(GuiGraphics graphics, int mouseX, int mouseY) {
        int size = 64 * zoom;
        graphics.fill(canvasX - 1, canvasY - 1, canvasX + size + 1, canvasY + size + 1, 0xFF101010);
        // A checkerboard under the faces shows what is clear; the corners the game never reads stay
        // dark. Batched: thousands of small fills, one draw instead of one each.
        graphics.drawManaged(() -> {
            for (SkinLayout.Face face : SkinLayout.FACES) {
                for (int ty = face.y(); ty < face.y() + face.height(); ty++) {
                    for (int tx = face.x(); tx < face.x() + face.width(); tx++) {
                        int shade = ((tx >> 1) + (ty >> 1)) % 2 == 0 ? 0xFF9A9A9A : 0xFF7E7E7E;
                        fillTexel(graphics, tx, ty, shade);
                    }
                }
            }
        });
        RenderSystem.enableBlend();
        graphics.setColor(1.0f, 1.0f, 1.0f, 0.35f);
        graphics.blit(onionTexture, canvasX, canvasY, size, size, 0, 0, 64, 64, 64, 64);
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        graphics.blit(canvasTexture, canvasX, canvasY, size, size, 0, 0, 64, 64, 64, 64);
        RenderSystem.disableBlend();
        // Batched, like the checkerboard: a few hundred small draws become one.
        graphics.drawManaged(() -> {
            if (kept != null && !anywhere) {
                // Outside the item's area: shown, but not painted on.
                for (SkinLayout.Face face : SkinLayout.FACES) {
                    for (int ty = face.y(); ty < face.y() + face.height(); ty++) {
                        for (int tx = face.x(); tx < face.x() + face.width(); tx++) {
                            if (!SlotArea.allows(kept, tx, ty)) {
                                fillTexel(graphics, tx, ty, 0x90000000);
                            }
                        }
                    }
                }
            }
            if (look.slimArms()) {
                for (int ty = 16; ty < 64; ty++) {
                    for (int tx = 32; tx < 64; tx++) {
                        if (SkinLayout.unusedWhenSlim(tx, ty)) {
                            fillTexel(graphics, tx, ty, 0xA0000000);
                        }
                    }
                }
            }
            for (SkinLayout.Face face : SkinLayout.FACES) {
                graphics.renderOutline(canvasX + face.x() * zoom, canvasY + face.y() * zoom, face.width() * zoom,
                        face.height() * zoom, 0x50FFFFFF);
            }
        });
        int[] selection = canvas.selection();
        if (selection != null) {
            int x = canvasX + selection[0] * zoom;
            int y = canvasY + selection[1] * zoom;
            int w = (selection[2] - selection[0] + 1) * zoom;
            int h = (selection[3] - selection[1] + 1) * zoom;
            // Black inside white: visible on light and dark pixels alike.
            graphics.renderOutline(x - 1, y - 1, w + 2, h + 2, 0xFFFFFFFF);
            graphics.renderOutline(x, y, w, h, 0xFF000000);
        }
        int[] hovered = texel(mouseX, mouseY);
        if (hovered != null) {
            if (tool == Tool.PENCIL || tool == Tool.ERASER) {
                for (int[] point : brush().footprint(hovered[0], hovered[1])) {
                    outlineTexel(graphics, point[0], point[1]);
                    int[] other = canvas.mirror() ? SkinLayout.mirror(point[0], point[1]) : null;
                    if (other != null) {
                        outlineTexel(graphics, other[0], other[1]);
                    }
                }
            } else {
                outlineTexel(graphics, hovered[0], hovered[1]);
            }
            String where = SkinLayout.faceAt(hovered[0], hovered[1]).map(SkinLayout.Face::label).orElse("not drawn");
            if (look.slimArms() && SkinLayout.unusedWhenSlim(hovered[0], hovered[1])) {
                where += ", not shown with slim arms";
            }
            if (kept != null && !anywhere && SkinLayout.faceAt(hovered[0], hovered[1]).isPresent()
                    && !SlotArea.allows(kept, hovered[0], hovered[1])) {
                where += ", outside this item's area";
            }
            NpcExpression faceBlock = FaceArea.blockAt(hovered[0], hovered[1]);
            if (faceBlock != null && layer.equals("eyes")) {
                where += canvas.facePainted(faceBlock) ? ", drawn by hand" : ", made from the eyes";
            }
            int chestBlock = ChestArea.blockAt(hovered[0], hovered[1]);
            if (chestBlock >= 0) {
                where += canvas.chestPainted(chestBlock) ? ", drawn by hand" : ", follows the torso";
            }
            // In the title's place (hidden while hovering), cut to the canvas and tools.
            graphics.drawString(font, font.plainSubstrByWidth(where, previewX - canvasX - 8), canvasX, 8, 0xC0C0C0);
        }
    }

    private void fillTexel(GuiGraphics graphics, int tx, int ty, int argb) {
        graphics.fill(canvasX + tx * zoom, canvasY + ty * zoom, canvasX + (tx + 1) * zoom, canvasY + (ty + 1) * zoom, argb);
    }

    private void outlineTexel(GuiGraphics graphics, int tx, int ty) {
        if (tx >= 0 && ty >= 0 && tx < 64 && ty < 64) {
            graphics.renderOutline(canvasX + tx * zoom - 1, canvasY + ty * zoom - 1, zoom + 2, zoom + 2, 0xFFFFFFFF);
        }
    }

    private void refreshTextures() {
        texturesStale = false;
        byte[] rgba = canvas.toRgba();
        NativeImage canvasPixels = canvasImage.getPixels();
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                int argb = canvas.get(x, y);
                canvasPixels.setPixelRGBA(x, y, (argb & 0xFF00FF00) | (argb & 0xFF) << 16 | (argb >> 16) & 0xFF);
            }
        }
        canvasImage.upload();
        byte[][] others = beside.computeIfAbsent(previewFace, this::stackOthers);
        try (NativeImage dressed = NpcSkins.compose(List.of("below/", layer + "/drawing", "above/"),
                Map.of("below", others[0], layer, rgba, "above", others[1]), look.slimArms(), previewFace)) {
            previewImage.getPixels().copyFrom(dressed);
        }
        previewImage.upload();
    }

    @Nullable
    private int[] texel(double mouseX, double mouseY) {
        int tx = (int) Math.floor((mouseX - canvasX) / zoom);
        int ty = (int) Math.floor((mouseY - canvasY) / zoom);
        return tx >= 0 && ty >= 0 && tx < 64 && ty < 64 ? new int[] {tx, ty} : null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && picker.mouseClicked(mouseX, mouseY)) {
            setFocused(null);
            return true;
        }
        Integer swatchColour = swatchAt(mouseX, mouseY);
        if (swatchColour != null) {
            setFocused(null);
            setColour(swatchColour);
            return true;
        }
        int[] at = texel(mouseX, mouseY);
        if (at == null) {
            return false;
        }
        setFocused(null);
        if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE || (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && tool == Tool.PICKER)) {
            int picked = canvas.get(at[0], at[1]);
            if ((picked >>> 24) != 0) {
                setColour(picked);
            }
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && tool == Tool.SELECT) {
            selectFrom = at;
            selectMoved = false;
            canvas.select(at[0], at[1], at[0], at[1]);
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && tool == Tool.FILL) {
            canvas.fill(at[0], at[1], colour);
            recent.use(colour);
            edited();
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            // Side buttons do nothing on the canvas.
            return true;
        }
        stroking = true;
        strokeButton = button;
        strokeBrush = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                ? new Brush(brushSize, brushShape, Brush.Mode.NORMAL) : brush();
        lastPixel = at;
        canvas.beginStroke();
        if (strokeColour() != 0 && strokeBrush.mode() != Brush.Mode.LIGHTEN && strokeBrush.mode() != Brush.Mode.DARKEN) {
            recent.use(colour);
        }
        canvas.brush(at[0], at[1], strokeColour(), strokeBrush);
        edited();
        return true;
    }

    /** The palette or recent swatch under the mouse, if any. */
    @Nullable
    private Integer swatchAt(double mouseX, double mouseY) {
        for (int i = 0; i < PALETTE.length; i++) {
            if (within(mouseX, mouseY, paletteX + (i % 4) * (swatch + 2), paletteY + (i / 4) * (swatch + 2))) {
                return PALETTE[i];
            }
        }
        List<Integer> used = recent.list();
        for (int i = 0; i < used.size(); i++) {
            if (within(mouseX, mouseY, colourX + i * (swatch + 2), recentY)) {
                return used.get(i);
            }
        }
        return null;
    }

    private boolean within(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + swatch && mouseY >= y && mouseY < y + swatch;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (picker.mouseDragged(mouseX, mouseY)) {
            return true;
        }
        if (selectFrom != null) {
            int[] at = texelClamped(mouseX, mouseY);
            selectMoved |= at[0] != selectFrom[0] || at[1] != selectFrom[1];
            canvas.select(selectFrom[0], selectFrom[1], at[0], at[1]);
            return true;
        }
        if (!stroking) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        int[] at = texel(mouseX, mouseY);
        if (at != null) {
            // Coming back onto the canvas starts the line again where the mouse came in.
            int[] from = lastPixel != null ? lastPixel : at;
            line(from[0], from[1], at[0], at[1]);
            edited();
        }
        lastPixel = at;
        return true;
    }

    /** A selection dragged off the canvas stops at its edge. */
    private int[] texelClamped(double mouseX, double mouseY) {
        return new int[] {
                Math.clamp((int) Math.floor((mouseX - canvasX) / zoom), 0, 63),
                Math.clamp((int) Math.floor((mouseY - canvasY) / zoom), 0, 63)};
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        picker.mouseReleased();
        if (selectFrom != null && !selectMoved) {
            // A click without a drag clears the selection, as in most drawing programs.
            canvas.deselect();
        }
        selectFrom = null;
        if (button == strokeButton) {
            stroking = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** Right button erases whatever the tool; the left paints with the tool. */
    private int strokeColour() {
        return strokeButton == GLFW.GLFW_MOUSE_BUTTON_RIGHT || tool == Tool.ERASER ? 0 : colour;
    }

    /** A dragged stroke joined up, so a quick mouse leaves no gaps (Bresenham). */
    private void line(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int error = dx + dy;
        while (true) {
            canvas.brush(x0, y0, strokeColour(), strokeBrush);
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
        boolean typing = getFocused() instanceof EditBox;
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
        if (hasControlDown() && keyCode == GLFW.GLFW_KEY_D) {
            canvas.deselect();
            return true;
        }
        if (!typing) {
            for (Tool each : Tool.values()) {
                if (keyCode == each.key) {
                    chooseTool(each);
                    return true;
                }
            }
            if (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                eraseSelection();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_LEFT_BRACKET || keyCode == GLFW.GLFW_KEY_RIGHT_BRACKET) {
                brushSize = Math.clamp(brushSize + (keyCode == GLFW.GLFW_KEY_RIGHT_BRACKET ? 1 : -1), 1, Brush.MAX_SIZE);
                rebuildWidgets();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void chooseTool(Tool chosen) {
        tool = chosen;
        status = Component.literal(switch (chosen) {
            case PENCIL -> "Pencil (B): right-click erases; [ and ] set the size.";
            case ERASER -> "Eraser (E): uses the brush's size and shape.";
            case FILL -> "Fill (G): one colour, inside the face and selection.";
            case PICKER -> "Pick (I): or middle-click with any tool.";
            case SELECT -> "Select (M): drag. Delete erases, Ctrl+D deselects.";
        });
    }

    private void refitChest() {
        canvas.refitChest();
        status = Component.literal("Chest redrawn from the torso, at double size.");
        edited();
    }

    private void fillSelection() {
        if (canvas.selection() == null) {
            status = Component.literal("Select an area first (M, then drag).");
            return;
        }
        canvas.fillSelection(colour);
        recent.use(colour);
        edited();
    }

    private void eraseSelection() {
        if (canvas.selection() == null) {
            status = Component.literal("Select an area first (M, then drag).");
            return;
        }
        canvas.eraseSelection();
        edited();
    }

    private void undo() {
        // Undoing mid-stroke ends the stroke: its remaining dabs would have no undo step of their own.
        stroking = false;
        if (canvas.undo()) {
            edited();
        }
    }

    private void redo() {
        stroking = false;
        if (canvas.redo()) {
            edited();
        }
    }

    /** Clears the whole drawing, whatever is selected; one undo step. */
    private void clear() {
        int[] selection = canvas.selection();
        canvas.select(0, 0, 63, 63);
        canvas.eraseSelection();
        if (selection != null) {
            canvas.select(selection[0], selection[1], selection[2], selection[3]);
        } else {
            canvas.deselect();
        }
        edited();
    }

    private void edited() {
        changed = true;
        confirmDiscard = false;
        texturesStale = true;
    }

    /** A colour chosen in the square or on the bars: the picker already shows it. */
    private void pickedColour(int argb) {
        colour = argb;
        writeHex();
    }

    /** A colour chosen anywhere else: the picker moves to it. */
    private void setColour(int argb) {
        colour = argb;
        picker.set(argb);
        writeHex();
    }

    private void writeHex() {
        writingHex = true;
        hexBox.setValue(HexColour.format(colour));
        writingHex = false;
    }

    /**
     * Whether the typed name is a new name for one of the player's own parts, which Save renames. Only
     * a file named as the editor names them can be renamed: a hand-dropped "hat (1).png" is copied.
     */
    private boolean renames(String typedName) {
        return startName != null && LocalParts.savedName(startName) && LocalParts.validName(typedName)
                && !typedName.strip().equalsIgnoreCase(startName);
    }

    private Component saveLabel(String typedName) {
        return Component.literal(renames(typedName) ? "Rename" : "Save");
    }

    /** @param rename whether a new name replaces the old file, rather than adding a copy beside it */
    private void save(boolean rename) {
        String name = nameBox.getValue().strip();
        if (!LocalParts.validName(name)) {
            status = Component.literal("Name it first: letters, digits, spaces, - or _.");
            return;
        }
        boolean exists = Files.exists(LocalParts.folder(layer).resolve(name + ".png"));
        if (exists && !name.equalsIgnoreCase(startName == null ? "" : startName)
                && !name.equalsIgnoreCase(confirmReplace)) {
            confirmReplace = name;
            status = Component.literal("\"" + name + "\" exists. Save again to replace it.");
            return;
        }
        try {
            String id = LocalParts.save(layer, name, canvas.toRgba());
            // Under another name without renaming ("Save copy", or a file that cannot be renamed): a new item.
            boolean copy = startName != null && !name.equalsIgnoreCase(startName) && !(rename && renames(name));
            if (rename && renames(name)) {
                // The same wardrobe item under its new name, before the old file goes.
                ItemKind.byFolder(layer).ifPresent(kind -> ClientWardrobe.get().renamed(kind, startName, name));
                removeOld();
            }
            changed = false;
            onSaved.saved(id, name, copy);
            minecraft.setScreen(parent);
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not save: " + failure.getMessage());
        }
    }

    /** The drawing is saved under its new name by now: failing to remove the old file loses nothing. */
    private void removeOld() {
        try {
            LocalParts.delete(layer, startName);
        } catch (IOException | IllegalArgumentException failure) {
            LOGGER.warn("Plastic Memories: renamed a part, but could not remove the old file: {}", failure.getMessage());
        }
    }

    @Override
    public void onClose() {
        if (changed && !confirmDiscard) {
            confirmDiscard = true;
            status = Component.literal("Not saved. Cancel again to throw it away.");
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
        var textures = minecraft.getTextureManager();
        if (canvasTexture != null) {
            textures.release(canvasTexture);
            textures.release(onionTexture);
            textures.release(previewTexture);
        }
        super.removed();
    }
}
