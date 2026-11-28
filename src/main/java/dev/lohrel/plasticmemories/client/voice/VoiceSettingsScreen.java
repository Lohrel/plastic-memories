package dev.lohrel.plasticmemories.client.voice;

import java.io.IOException;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Where the player turns speech to text on, as push to talk or voice detection (ADR 030). */
public final class VoiceSettingsScreen extends Screen {
    private final Screen parent;
    private final VoiceInput voice;
    private final VoiceSettingsStore store;
    private final VoiceFiles files;
    private final KeyMapping pushToTalk;
    private Component problem = Component.empty();
    /** Checked when the screen opens and after each choice, not every frame. */
    private List<String> missing = List.of();

    public VoiceSettingsScreen(Screen parent, VoiceInput voice, VoiceSettingsStore store, VoiceFiles files,
                               KeyMapping pushToTalk) {
        super(Component.literal("Plastic Memories Voice"));
        this.parent = parent;
        this.voice = voice;
        this.store = store;
        this.files = files;
        this.pushToTalk = pushToTalk;
    }

    @Override
    protected void init() {
        missing = files.missing();
        addRenderableWidget(CycleButton.<VoiceInputMode>builder(mode -> Component.literal(mode.label()))
                .withValues(VoiceInputMode.values())
                .withInitialValue(voice.mode())
                .create(width / 2 - 110, 60, 220, 20, Component.literal("Speech to text"),
                        (button, mode) -> choose(mode)));
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 - 50, height - 40, 100, 20)
                .build());
    }

    private void choose(VoiceInputMode mode) {
        problem = Component.empty();
        try {
            store.save(mode);
        } catch (IOException failure) {
            problem = Component.literal("Could not save the voice settings; this choice lasts until the game closes.");
        }
        voice.setMode(mode);
        missing = files.missing();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Same plain backdrop as the provider screen: the blur smeared text on some renderers.
        graphics.fill(0, 0, width, height, 0xF0181818);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 20, 0xFFFFFF);
        int y = 95;
        for (String line : List.of(
                "Push to talk: hold " + pushToTalk.getTranslatedKeyMessage().getString()
                        + " while talking to her (change it in Controls).",
                "Voice detection: she listens while a conversation is open.",
                "English only. Nothing loads until speech to text is on.")) {
            graphics.drawCenteredString(font, line, width / 2, y, 0xBBBBBB);
            y += 12;
        }
        graphics.drawCenteredString(font, "Status: " + describe(voice.status()), width / 2, y + 10, 0xFFFFFF);
        if (!voice.problem().isEmpty() && missing.isEmpty()) {
            // Opened from the Mods list there is no chat to read the reason in.
            int lineY = y + 28;
            for (var line : font.split(Component.literal(voice.problem()), Math.min(400, width - 20))) {
                graphics.drawCenteredString(font, line, width / 2, lineY, 0xFF7777);
                lineY += 10;
            }
        }
        if (!missing.isEmpty()) {
            graphics.drawCenteredString(font, "Missing in config/plastic_memories/voice/:", width / 2, y + 28, 0xFF7777);
            graphics.drawCenteredString(font, String.join(", ", missing), width / 2, y + 40, 0xFF7777);
        }
        graphics.drawCenteredString(font, problem, width / 2, height - 56, 0xFF7777);
    }

    private static String describe(VoiceInput.Status status) {
        return switch (status) {
            case OFF -> "off";
            case LOADING -> "loading the model...";
            case READY -> "ready";
            case LISTENING -> "listening";
            case HEARING -> "hearing you";
            case WORKING -> "working out what you said";
            case FAILED -> "not running";
        };
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
