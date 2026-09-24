package dev.lohrel.plasticmemories.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.appearance.HexColour;
import dev.lohrel.plasticmemories.appearance.PixelCanvas;
import dev.lohrel.plasticmemories.client.entity.NpcSkins;
import dev.lohrel.plasticmemories.client.parts.LocalParts;
import dev.lohrel.plasticmemories.client.parts.PartImages;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.SkinLayout;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

/**
 * Draws one layer of an NPC's look (ADR 018) on the unfolded 64x64 skin layout, with the NPC beside it
 * wearing the drawing as it is made. The other layers show faded under the canvas. The drawing is saved
 * as a PNG in the player's own folder; nothing reaches the NPC until the appearance editor's Save.
 */
public final class NpcPartEditorScreen extends Screen {
    private static final int[] PALETTE = {
            0xFF000000, 0xFF7F7F7F, 0xFFC0C0C0, 0xFFFFFFFF, 0xFFECC8AA, 0xFFCDA078, 0xFFA06E4B, 0xFF64412D,
            0xFF5F3C23, 0xFFE1BE6E, 0xFF96371E, 0xFFB4465A, 0xFF466E96, 0xFF3C8C46, 0xFF6E508C, 0xFFE6C832};
    private static final int SWATCH = 12;
    private static final List<String> ORDER = List.of("skin", "eyes", "hair", "clothes");

    private enum Tool { PENCIL, ERASER, FILL, PICKER }

    private final Screen parent;
    private final PlasticNpc npc;
    private final NpcAppearance look;
    private final String layer;
    @Nullable
    private final String startName;
    private final Consumer<String> onSaved;
    private final PixelCanvas canvas;

    private Tool tool = Tool.PENCIL;
    private int colour = 0xFF64412D;
    private boolean changed;
    private boolean texturesStale = true;
    private boolean stroking;
    private int strokeButton;
    private int[] lastPixel;
    private String confirmReplace = "";
    private boolean confirmDiscard;
    private Component status = Component.empty();

    private int zoom;
    private int canvasX;
    private int canvasY;
    private EditBox hexBox;
    private EditBox nameBox;
    private final List<Button> toolButtons = new ArrayList<>();
    private int paletteX;
    private int paletteY;

    private ResourceLocation canvasTexture;
    private ResourceLocation onionTexture;
    private ResourceLocation previewTexture;
    private DynamicTexture canvasImage;
    private DynamicTexture onionImage;
    private DynamicTexture previewImage;
    /** The look's other layers, stacked once: those under the drawing and those over it. */
    private byte[] below;
    private byte[] above;

    /**
     * @param start the pixels to begin from, or null for a blank canvas
     * @param startName the player's own part this drawing began as, if any: saving under it needs no confirmation
     * @param onSaved told the saved part's name in a look
     */
    public NpcPartEditorScreen(Screen parent, PlasticNpc npc, NpcAppearance look, String layer,
                               @Nullable byte[] start, @Nullable String startName, Consumer<String> onSaved) {
        super(Component.literal("Draw " + layer + ": " + npc.getName().getString()));
        this.parent = parent;
        this.npc = npc;
        this.look = look;
        this.layer = layer;
        this.startName = startName;
        this.onSaved = onSaved;
        this.canvas = start == null ? PixelCanvas.blank() : PixelCanvas.fromRgba(start);
    }

    @Override
    protected void init() {
        zoom = Math.max(2, Math.min((height - 48) / 64, (width - 240) / 64));
        canvasX = 10;
        canvasY = 26;
        int panelX = canvasX + 64 * zoom + 12;
        int panelWidth = Math.max(150, Math.min(220, width - panelX - 10));
        int previewHeight = Math.max(50, height - 26 - 176);
        int y = canvasY + previewHeight + 4;

        toolButtons.clear();
        int toolWidth = (panelWidth - 6) / 4;
        String[] toolNames = {"Pencil", "Eraser", "Fill", "Pick"};
        for (Tool each : Tool.values()) {
            Button button = Button.builder(Component.literal(toolNames[each.ordinal()]), pressed -> tool = each)
                    .bounds(panelX + each.ordinal() * (toolWidth + 2), y, toolWidth, 20).build();
            toolButtons.add(addRenderableWidget(button));
        }
        y += 22;
        addRenderableWidget(CycleButton.onOffBuilder(canvas.mirror())
                .create(panelX, y, toolWidth * 2 + 2, 20, Component.literal("Mirror"),
                        (button, on) -> canvas.setMirror(on)));
        addRenderableWidget(Button.builder(Component.literal("Undo"), pressed -> undo())
                .bounds(panelX + 2 * (toolWidth + 2), y, toolWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Redo"), pressed -> redo())
                .bounds(panelX + 3 * (toolWidth + 2), y, toolWidth, 20).build());
        y += 24;
        paletteX = panelX;
        paletteY = y;
        y += 2 * SWATCH + 6;
        hexBox = addRenderableWidget(new EditBox(font, panelX + 24, y, 80, 18, Component.literal("Colour")));
        hexBox.setMaxLength(9);
        hexBox.setValue(HexColour.format(colour));
        hexBox.setResponder(text -> {
            Integer parsed = HexColour.parse(text);
            if (parsed != null) {
                colour = parsed;
            }
        });
        addRenderableWidget(Button.builder(Component.literal("Clear"), pressed -> clear())
                .bounds(panelX + 110, y - 1, panelWidth - 110, 20).build());
        y += 24;
        // A resize builds the screen again: what was typed stays.
        String typed = nameBox != null ? nameBox.getValue() : startName;
        nameBox = addRenderableWidget(new EditBox(font, panelX, y, panelWidth, 18, Component.literal("Name")));
        nameBox.setMaxLength(LocalParts.MAX_NAME);
        nameBox.setHint(Component.literal("Name this part").withStyle(style -> style.withColor(0x808080)));
        if (typed != null) {
            nameBox.setValue(typed);
        }
        y += 22;
        addRenderableWidget(Button.builder(Component.literal("Save"), pressed -> save())
                .bounds(panelX, y, panelWidth / 2 - 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), pressed -> onClose())
                .bounds(panelX + panelWidth / 2 + 2, y, panelWidth / 2 - 2, 20).build());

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
            try (NativeImage onion = NpcSkins.compose(layers(false), Map.of(), false);
                 NativeImage under = NpcSkins.compose(layersBeside(true), Map.of(), false);
                 NativeImage over = NpcSkins.compose(layersBeside(false), Map.of(), false)) {
                onionImage.getPixels().copyFrom(onion);
                below = PartImages.toRgba(under);
                above = PartImages.toRgba(over);
            }
            onionImage.upload();
        }
        npc.preview(look);
        npc.previewTexture(previewTexture);
        texturesStale = true;
        if (layer.equals("skin")) {
            status = Component.literal("The skin covers every face: pixels left clear show as holes.");
        }
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "part_editor/" + name);
    }

    /** The look's layers in stacking order, this one included (as a stand-in the canvas replaces) or not. */
    private List<String> layers(boolean withThisOne) {
        List<String> layers = new ArrayList<>();
        for (String each : ORDER) {
            if (each.equals(layer)) {
                if (withThisOne) {
                    layers.add(each + "/drawing");
                }
                continue;
            }
            String part = switch (each) {
                case "skin" -> look.skin();
                case "eyes" -> look.eyes();
                case "hair" -> look.hair();
                default -> look.clothes();
            };
            if (!part.isEmpty()) {
                layers.add(each + "/" + part);
            }
        }
        return layers;
    }

    /** The look's layers under this one (true) or over it (false). */
    private List<String> layersBeside(boolean under) {
        List<String> all = layers(true);
        int at = all.indexOf(layer + "/drawing");
        return under ? all.subList(0, at) : all.subList(at + 1, all.size());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (texturesStale) {
            refreshTextures();
        }
        graphics.drawString(font, title, canvasX, 10, 0xFFFFFF);
        drawCanvas(graphics, mouseX, mouseY);

        int panelX = canvasX + 64 * zoom + 12;
        int previewBottom = toolButtons.get(0).getY() - 4;
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, panelX, canvasY, width - 10, previewBottom,
                Math.max(12, (int) ((previewBottom - canvasY) * 0.9f / (1.8f * NpcAppearance.MAX_HEIGHT))),
                0.0625f + (1.8f * look.height() - npc.getBbHeight()) / 2, mouseX, mouseY, npc);

        for (Button button : toolButtons) {
            if (toolButtons.indexOf(button) == tool.ordinal()) {
                graphics.renderOutline(button.getX() - 1, button.getY() - 1, button.getWidth() + 2,
                        button.getHeight() + 2, 0xFFFFFF55);
            }
        }
        for (int i = 0; i < PALETTE.length; i++) {
            int x = paletteX + (i % 8) * (SWATCH + 2);
            int y = paletteY + (i / 8) * (SWATCH + 2);
            graphics.fill(x, y, x + SWATCH, y + SWATCH, PALETTE[i]);
            if (PALETTE[i] == colour) {
                graphics.renderOutline(x - 1, y - 1, SWATCH + 2, SWATCH + 2, 0xFFFFFFFF);
            }
        }
        int swatchY = hexBox.getY();
        graphics.fill(paletteX, swatchY, paletteX + 18, swatchY + 18, 0xFF000000);
        graphics.fill(paletteX + 1, swatchY + 1, paletteX + 17, swatchY + 17, colour);
        graphics.drawString(font, status, canvasX, height - 12, 0xA0A0A0);
    }

    private void drawCanvas(GuiGraphics graphics, int mouseX, int mouseY) {
        int size = 64 * zoom;
        graphics.fill(canvasX - 1, canvasY - 1, canvasX + size + 1, canvasY + size + 1, 0xFF101010);
        // A checkerboard under the faces shows what is clear; the corners the game never reads stay dark.
        for (SkinLayout.Face face : SkinLayout.FACES) {
            for (int ty = face.y(); ty < face.y() + face.height(); ty++) {
                for (int tx = face.x(); tx < face.x() + face.width(); tx++) {
                    int shade = ((tx >> 1) + (ty >> 1)) % 2 == 0 ? 0xFF9A9A9A : 0xFF7E7E7E;
                    graphics.fill(canvasX + tx * zoom, canvasY + ty * zoom, canvasX + (tx + 1) * zoom,
                            canvasY + (ty + 1) * zoom, shade);
                }
            }
        }
        RenderSystem.enableBlend();
        graphics.setColor(1.0f, 1.0f, 1.0f, 0.35f);
        graphics.blit(onionTexture, canvasX, canvasY, size, size, 0, 0, 64, 64, 64, 64);
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        graphics.blit(canvasTexture, canvasX, canvasY, size, size, 0, 0, 64, 64, 64, 64);
        RenderSystem.disableBlend();
        if (look.slimArms()) {
            for (int ty = 16; ty < 64; ty++) {
                for (int tx = 32; tx < 64; tx++) {
                    if (SkinLayout.unusedWhenSlim(tx, ty)) {
                        graphics.fill(canvasX + tx * zoom, canvasY + ty * zoom, canvasX + (tx + 1) * zoom,
                                canvasY + (ty + 1) * zoom, 0xA0000000);
                    }
                }
            }
        }
        for (SkinLayout.Face face : SkinLayout.FACES) {
            graphics.renderOutline(canvasX + face.x() * zoom, canvasY + face.y() * zoom, face.width() * zoom,
                    face.height() * zoom, 0x50FFFFFF);
        }
        int[] hovered = texel(mouseX, mouseY);
        if (hovered != null) {
            outlineTexel(graphics, hovered[0], hovered[1]);
            if (canvas.mirror()) {
                int[] other = SkinLayout.mirror(hovered[0], hovered[1]);
                if (other != null) {
                    outlineTexel(graphics, other[0], other[1]);
                }
            }
            String where = SkinLayout.faceAt(hovered[0], hovered[1]).map(SkinLayout.Face::label).orElse("not drawn");
            if (look.slimArms() && SkinLayout.unusedWhenSlim(hovered[0], hovered[1])) {
                where += ", not shown with slim arms";
            }
            graphics.drawString(font, where, canvasX + 90, 10, 0xC0C0C0);
        }
    }

    private void outlineTexel(GuiGraphics graphics, int tx, int ty) {
        graphics.renderOutline(canvasX + tx * zoom - 1, canvasY + ty * zoom - 1, zoom + 2, zoom + 2, 0xFFFFFFFF);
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
        try (NativeImage dressed = NpcSkins.compose(List.of("below/", "drawing/", "above/"),
                Map.of("below", below, "drawing", rgba, "above", above), look.slimArms())) {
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
        for (int i = 0; i < PALETTE.length; i++) {
            int x = paletteX + (i % 8) * (SWATCH + 2);
            int y = paletteY + (i / 8) * (SWATCH + 2);
            if (mouseX >= x && mouseX < x + SWATCH && mouseY >= y && mouseY < y + SWATCH) {
                setColour(PALETTE[i]);
                return true;
            }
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
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && tool == Tool.FILL) {
            canvas.fill(at[0], at[1], colour);
            edited();
            return true;
        }
        stroking = true;
        strokeButton = button;
        lastPixel = at;
        canvas.beginStroke();
        canvas.paint(at[0], at[1], strokeColour());
        edited();
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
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

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        stroking = false;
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
            canvas.paint(x0, y0, strokeColour());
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
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void undo() {
        if (canvas.undo()) {
            edited();
        }
    }

    private void redo() {
        if (canvas.redo()) {
            edited();
        }
    }

    private void clear() {
        canvas.beginStroke();
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                canvas.paint(x, y, 0);
            }
        }
        edited();
    }

    private void edited() {
        changed = true;
        confirmDiscard = false;
        texturesStale = true;
    }

    private void setColour(int argb) {
        colour = argb;
        hexBox.setValue(HexColour.format(argb));
    }

    private void save() {
        String name = nameBox.getValue().strip();
        if (!LocalParts.validName(name)) {
            status = Component.literal("Name it first: letters, digits, spaces, - or _ (up to "
                    + LocalParts.MAX_NAME + ").");
            return;
        }
        boolean exists = Files.exists(LocalParts.folder(layer).resolve(name + ".png"));
        if (exists && !name.equalsIgnoreCase(startName == null ? "" : startName)
                && !name.equalsIgnoreCase(confirmReplace)) {
            confirmReplace = name;
            status = Component.literal("You already have a " + layer + " part called \"" + name
                    + "\". Save again to replace it.");
            return;
        }
        try {
            String id = LocalParts.save(layer, name, canvas.toRgba());
            changed = false;
            onSaved.accept(id);
            minecraft.setScreen(parent);
        } catch (IOException | IllegalArgumentException failure) {
            status = Component.literal("Could not save: " + failure.getMessage());
        }
    }

    @Override
    public void onClose() {
        if (changed && !confirmDiscard) {
            confirmDiscard = true;
            status = Component.literal("The drawing is not saved. Cancel again to throw it away.");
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
