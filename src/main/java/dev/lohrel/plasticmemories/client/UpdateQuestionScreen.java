package dev.lohrel.plasticmemories.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Asked after a redrawn item is saved (ADR 032 §6): other NPCs nearby wear its old picture; update them
 * too (the default), only her, or not now (she keeps the old one as well).
 */
final class UpdateQuestionScreen extends Screen {
    enum Answer { ALL, ONLY_HER, NOT_NOW }

    private final Screen parent;
    private final Component question;
    private final java.util.function.Consumer<Answer> answered;

    UpdateQuestionScreen(Screen parent, Component question, java.util.function.Consumer<Answer> answered) {
        super(Component.literal("Update"));
        this.parent = parent;
        this.question = question;
        this.answered = answered;
    }

    @Override
    protected void init() {
        int w = Math.min(300, width - 32);
        int x = (width - w) / 2;
        int y = height / 2;
        Button all = addRenderableWidget(Button.builder(Component.literal("Update them too"), pressed -> answer(Answer.ALL))
                .bounds(x, y, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Only her"), pressed -> answer(Answer.ONLY_HER))
                .bounds(x, y + 24, w / 2 - 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Not now"), pressed -> answer(Answer.NOT_NOW))
                .bounds(x + w / 2 + 2, y + 24, w - w / 2 - 2, 20).build());
        setInitialFocus(all);
    }

    private void answer(Answer answer) {
        minecraft.setScreen(parent);
        answered.accept(answer);
    }

    /** Escape is the gentlest answer: nothing else changes, and she keeps the new picture. */
    @Override
    public void onClose() {
        answer(Answer.ONLY_HER);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawWordWrap(font, question, (width - Math.min(300, width - 32)) / 2, height / 2 - 40,
                Math.min(300, width - 32), 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
