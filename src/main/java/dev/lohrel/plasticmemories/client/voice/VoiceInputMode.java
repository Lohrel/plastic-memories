package dev.lohrel.plasticmemories.client.voice;

/** How the player speaks to her (ADR 030). The names are stored in voice.json; never rename them. */
public enum VoiceInputMode {
    OFF("Off"),
    PUSH_TO_TALK("Push to talk"),
    VOICE_DETECTION("Voice detection");

    private final String label;

    VoiceInputMode(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
