package dev.lohrel.plasticmemories.client;

import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The mod's settings, opened from the Mods list's Config button: the provider and the voice. */
public final class PlasticMemoriesSettingsScreen extends Screen {
    private final Screen parent;
    private final Function<Screen, Screen> provider;
    private final Function<Screen, Screen> voice;

    public PlasticMemoriesSettingsScreen(Screen parent, Function<Screen, Screen> provider,
                                         Function<Screen, Screen> voice) {
        super(Component.literal("Plastic Memories Settings"));
        this.parent = parent;
        this.provider = provider;
        this.voice = voice;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Provider..."), button -> open(provider))
                .bounds(width / 2 - 100, 60, 200, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Voice..."), button -> open(voice))
                .bounds(width / 2 - 100, 86, 200, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 - 50, height - 40, 100, 20)
                .build());
    }

    private void open(Function<Screen, Screen> screen) {
        if (minecraft != null) {
            minecraft.setScreen(screen.apply(this));
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xF0181818);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 20, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
