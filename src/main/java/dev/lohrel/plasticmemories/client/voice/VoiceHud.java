package dev.lohrel.plasticmemories.client.voice;

import java.util.function.Supplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;

/** A line in the top-left corner while speech to text is listening or working, so the player knows. */
public final class VoiceHud implements LayeredDraw.Layer {
    private final Supplier<VoiceInput> voice;

    public VoiceHud(Supplier<VoiceInput> voice) {
        this.voice = voice;
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }
        VoiceInput input = voice.get();
        String text;
        int colour;
        if (input.pushing()) {
            text = "● Listening";
            colour = 0xFF5555;
        } else {
            switch (input.status()) {
                case HEARING -> {
                    text = "● Hearing you";
                    colour = 0x55FF55;
                }
                case WORKING -> {
                    text = "… Working out what you said";
                    colour = 0xFFFF55;
                }
                case LISTENING -> {
                    text = "● Voice detection";
                    colour = 0xAAAAAA;
                }
                case LOADING -> {
                    text = "Speech to text loading...";
                    colour = 0xAAAAAA;
                }
                default -> {
                    return;
                }
            }
        }
        graphics.drawString(minecraft.font, text, 6, 6, colour, true);
    }
}
