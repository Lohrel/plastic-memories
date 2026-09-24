package dev.lohrel.plasticmemories.client;

import dev.lohrel.plasticmemories.appearance.ColourMath;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The part editor's colour picker (ADR 018): a square of saturation (across) and brightness (down)
 * for the chosen hue, a hue bar beside it, and an opacity bar below. Holds the colour as hue,
 * saturation, value and alpha, so dragging to grey and back keeps the hue.
 */
final class ColourPicker {
    private static final int BAR = 8;
    private static final int GAP = 3;
    private static final int[] HUE_STOPS = {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF,
            0xFFFF0000};

    private enum Part { NONE, SQUARE, HUE, ALPHA }

    private final IntConsumer onChange;
    private int x;
    private int y;
    private int size;
    private float hue;
    private float saturation;
    private float value;
    private float alpha = 1;
    private Part dragging = Part.NONE;

    ColourPicker(IntConsumer onChange) {
        this.onChange = onChange;
    }

    /** Places the picker: a square {@code size} across, the hue bar right of it, the opacity bar below. */
    void place(int left, int top, int squareSize) {
        x = left;
        y = top;
        size = squareSize;
    }

    int width() {
        return size + GAP + BAR;
    }

    int height() {
        return size + GAP + BAR;
    }

    int colour() {
        return ColourMath.fromHsv(hue, saturation, value, alpha);
    }

    /** From outside (palette, hex, colour picker tool): keeps the hue when the new colour has none. */
    void set(int argb) {
        float[] hsv = ColourMath.toHsv(argb);
        if (hsv[1] > 0 && hsv[2] > 0) {
            hue = hsv[0];
        }
        saturation = hsv[1];
        value = hsv[2];
        alpha = hsv[3];
    }

    void render(GuiGraphics graphics) {
        // The square: each column runs from the full colour at the top to black at the bottom.
        for (int column = 0; column < size; column++) {
            float s = column / (float) (size - 1);
            graphics.fillGradient(x + column, y, x + column + 1, y + size,
                    ColourMath.fromHsv(hue, s, 1, 1), 0xFF000000);
        }
        int markX = x + Math.round(saturation * (size - 1));
        int markY = y + Math.round((1 - value) * (size - 1));
        graphics.renderOutline(markX - 2, markY - 2, 5, 5, value > 0.5f ? 0xFF000000 : 0xFFFFFFFF);

        int hueX = x + size + GAP;
        for (int i = 0; i < 6; i++) {
            // Edges from the whole size, so the segments match where the marker reads the hue.
            int top = y + i * size / 6;
            int bottom = y + (i + 1) * size / 6;
            graphics.fillGradient(hueX, top, hueX + BAR, bottom, HUE_STOPS[i], HUE_STOPS[i + 1]);
        }
        int hueMark = y + Math.round(hue / 360f * (size - 1));
        graphics.fill(hueX - 1, hueMark, hueX + BAR + 1, hueMark + 1, 0xFFFFFFFF);

        int alphaY = y + size + GAP;
        for (int cell = 0; cell * 4 < size; cell++) {
            for (int row = 0; row < 2; row++) {
                graphics.fill(x + cell * 4, alphaY + row * 4, Math.min(x + size, x + cell * 4 + 4), alphaY + row * 4 + 4,
                        (cell + row) % 2 == 0 ? 0xFFAAAAAA : 0xFF666666);
            }
        }
        int opaque = ColourMath.fromHsv(hue, saturation, value, 1);
        for (int column = 0; column < size; column++) {
            int a = Math.round(column / (float) (size - 1) * 255);
            graphics.fill(x + column, alphaY, x + column + 1, alphaY + BAR, a << 24 | (opaque & 0xFFFFFF));
        }
        int alphaMark = x + Math.round(alpha * (size - 1));
        graphics.fill(alphaMark, alphaY - 1, alphaMark + 1, alphaY + BAR + 1, 0xFFFFFFFF);
    }

    boolean mouseClicked(double mouseX, double mouseY) {
        dragging = partAt(mouseX, mouseY);
        if (dragging == Part.NONE) {
            return false;
        }
        drag(mouseX, mouseY);
        return true;
    }

    boolean mouseDragged(double mouseX, double mouseY) {
        if (dragging == Part.NONE) {
            return false;
        }
        drag(mouseX, mouseY);
        return true;
    }

    void mouseReleased() {
        dragging = Part.NONE;
    }

    private Part partAt(double mouseX, double mouseY) {
        if (mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size) {
            return Part.SQUARE;
        }
        int hueX = x + size + GAP;
        if (mouseX >= hueX && mouseX < hueX + BAR && mouseY >= y && mouseY < y + size) {
            return Part.HUE;
        }
        int alphaY = y + size + GAP;
        if (mouseX >= x && mouseX < x + size && mouseY >= alphaY && mouseY < alphaY + BAR) {
            return Part.ALPHA;
        }
        return Part.NONE;
    }

    private void drag(double mouseX, double mouseY) {
        float across = (float) Math.clamp((mouseX - x) / (size - 1), 0.0, 1.0);
        float down = (float) Math.clamp((mouseY - y) / (size - 1), 0.0, 1.0);
        switch (dragging) {
            case SQUARE -> {
                saturation = across;
                value = 1 - down;
            }
            case HUE -> hue = down * 359.9f;
            case ALPHA -> alpha = across;
            default -> {
                return;
            }
        }
        onChange.accept(colour());
    }
}
