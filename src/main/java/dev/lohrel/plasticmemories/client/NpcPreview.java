package dev.lohrel.plasticmemories.client;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The NPC shown in the appearance screens, turned by two bars under it rather than following the
 * mouse: one turns it around, the other tilts the view up or down. One preview is shared by the
 * appearance screen and the part editor it opens, so the angles carry over between them.
 */
final class NpcPreview {
    private static final float MAX_TILT = 60;

    /** Degrees: 0 faces the viewer, positive turns the face toward the viewer's right. */
    private float turn = -20;
    /** Degrees: positive looks down on the NPC from above. */
    private float tilt = 5;

    /** Adds the two bars, side by side, in the given width. */
    void addSliders(Consumer<AbstractWidget> add, int x, int y, int width, int height) {
        int half = (width - 2) / 2;
        // Arrows rather than words, so the labels fit narrow bars.
        add.accept(new AngleSlider(x, y, half, height, "↔", turn, -180, 180, value -> turn = value));
        add.accept(new AngleSlider(x + half + 2, y, width - half - 2, height, "↕", tilt, -MAX_TILT, MAX_TILT,
                value -> tilt = value));
    }

    /**
     * Draws the NPC centred in the box, at the given scale (pixels per block), with its middle raised by
     * {@code yOffset} blocks; head and body face the same way, so it looks straight ahead.
     */
    void render(GuiGraphics graphics, int x1, int y1, int x2, int y2, int scale, float yOffset, LivingEntity npc) {
        graphics.enableScissor(x1, y1, x2, y2);
        // Negative: in the GUI's flipped depth, a positive turn about x would show the NPC from below.
        Quaternionf view = new Quaternionf().rotateX((float) Math.toRadians(-tilt));
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(view);
        float body = npc.yBodyRot;
        float bodyBefore = npc.yBodyRotO;
        float yaw = npc.getYRot();
        float pitch = npc.getXRot();
        float head = npc.yHeadRot;
        float headBefore = npc.yHeadRotO;
        float facing = 180 - turn;
        npc.yBodyRot = facing;
        npc.yBodyRotO = facing;
        npc.setYRot(facing);
        npc.setXRot(0);
        npc.yHeadRot = facing;
        npc.yHeadRotO = facing;
        Vector3f middle = new Vector3f(0, npc.getBbHeight() / 2 + yOffset * npc.getScale(), 0);
        InventoryScreen.renderEntityInInventory(graphics, (x1 + x2) / 2f, (y1 + y2) / 2f, scale / npc.getScale(),
                middle, pose, view, npc);
        npc.yBodyRot = body;
        npc.yBodyRotO = bodyBefore;
        npc.setYRot(yaw);
        npc.setXRot(pitch);
        npc.yHeadRot = head;
        npc.yHeadRotO = headBefore;
        graphics.disableScissor();
    }

    /** A labelled bar over a range of degrees. */
    private static final class AngleSlider extends AbstractSliderButton {
        private final String label;
        private final float min;
        private final float max;
        private final Consumer<Float> onChange;

        AngleSlider(int x, int y, int width, int height, String label, float current, float min, float max,
                    Consumer<Float> onChange) {
            super(x, y, width, height, Component.empty(), (current - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.onChange = onChange;
            updateMessage();
        }

        private float degrees() {
            return Math.round(min + (max - min) * (float) value);
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + " " + (int) degrees() + "°"));
        }

        @Override
        protected void applyValue() {
            onChange.accept(degrees());
        }
    }
}
