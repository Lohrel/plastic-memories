package dev.lohrel.plasticmemories.client;

import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Asks for a name, such as a wardrobe item's new one; the answer may be refused with a reason. */
final class NamePromptScreen extends Screen {
    private final Screen parent;
    private final String start;
    private final int maxLength;
    /** Given the name typed: empty when it was taken, or why not. */
    private final Function<String, Optional<String>> accept;
    private EditBox box;
    private String typed;
    private Component status = Component.empty();

    NamePromptScreen(Screen parent, Component title, String start, int maxLength,
                     Function<String, Optional<String>> accept) {
        super(title);
        this.parent = parent;
        this.start = start;
        this.maxLength = maxLength;
        this.accept = accept;
        this.typed = start;
    }

    @Override
    protected void init() {
        int w = Math.min(220, width - 32);
        int x = (width - w) / 2;
        int y = height / 2 - 20;
        box = addRenderableWidget(new EditBox(font, x, y, w, 20, title));
        box.setMaxLength(maxLength);
        box.setValue(typed);
        box.setResponder(text -> typed = text);
        setInitialFocus(box);
        addRenderableWidget(Button.builder(Component.literal("OK"), pressed -> done())
                .bounds(x, y + 26, w / 2 - 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), pressed -> onClose())
                .bounds(x + w / 2 + 2, y + 26, w - w / 2 - 2, 20).build());
    }

    private void done() {
        if (typed.strip().equals(start)) {
            onClose();
            return;
        }
        Optional<String> refused = accept.apply(typed.strip());
        if (refused.isPresent()) {
            status = Component.literal(refused.get());
        } else {
            onClose();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
            done();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 36, 0xFFFFFF);
        graphics.drawCenteredString(font, status, width / 2, height / 2 + 32, 0xFF8080);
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
