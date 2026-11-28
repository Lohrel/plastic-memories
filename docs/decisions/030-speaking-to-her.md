# ADR 030: The player can speak to her

- Status: Accepted (2026-11-28): the owner's design ("install only the speech to text; on the mod settings
  the player can select audio detection or press to speech"; "the model only loads once you turn the speech
  to text on"), English only; the separate process is the agent's choice, explained below
- Date: 2026-11-28
- Builds on: [ADR 004](004-client-chat-command.md), [ADR 010](010-decision-engine.md)

## Context

- Typing breaks the moment; talking to her is the point of the mod.
- Measured on the owner's PC (Ryzen 7 5700X, Minecraft running, English clips): Moonshine tiny (MIT, 43 MB)
  turned 1-6 s of speech into text 20-190 ms after the speech ended, using 0.06-0.4 s of CPU per line and
  ~105 MB of memory, and got every clear line word for word. Whisper tiny/base were 3-6x slower and less
  exact; Parakeet was as exact at ten times the memory. Silero voice detection costs 0.3% of one core while
  it listens and 31 MB.
- Both run through sherpa-onnx, whose Java build ships its own ONNX Runtime (1.28) under the same file name
  as the one the decision model loads (1.22). Two versions of one library in one process: on Windows the
  second load is handed the first, already-loaded DLL; on Linux the dynamic loader matches by name too.

## Decision

1. **Settings:** speech to text is Off (default), Push to talk or Voice detection, chosen on the Voice
   settings screen (the Mods list's Config button, or `/plasticmemories voice`), kept in
   `config/plastic_memories/voice.json`.
2. **Nothing loads until it is on.** Turning it on starts the speech program; turning it off stops it and
   frees its memory. Left on, it starts when the player joins a world.
3. **Its own process.** The speech program is a small jar inside the mod, unpacked into
   `config/plastic_memories/voice/` and run with the game's own Java. Its ONNX Runtime never meets the
   game's; a crash in it cannot take the game down. The mod and the program talk in short text lines over
   the program's standard input and output; the program exits when the game closes its input.
4. **Files:** `voice/native/` (sherpa-onnx's library and its ONNX Runtime for this platform),
   `voice/speech-to-text/` (Moonshine tiny: `encoder_model.ort`, `decoder_model_merged.ort`, `tokens.txt`),
   `voice/silero_vad.onnx`. Installed by hand for the first test; bundling comes later.
5. **Only into a private conversation.** What she hears is sent exactly as if the player had typed it to
   her, and only while a private conversation is open. Voice detection listens only then. Push to talk
   outside a conversation says so and records nothing. When the conversation ends or changes to another
   NPC, the program is told to drop whatever it is still recording or transcribing (FLUSH), and the game
   drops any text that arrives before the program confirms (FLUSHED), so nothing said to one NPC reaches
   another. Nothing heard goes to server chat, a packet, or
   the program's log file. Like typed private lines, it is shown in the chat window, and vanilla
   Minecraft copies every chat-window line into `logs/latest.log`; that is older than this decision and
   is to be fixed for all private lines at once.
6. **Push to talk:** hold a key (default B, rebindable under Controls > Plastic Memories); up to 30 s.
   **Voice detection:** each phrase, ended by half a second of quiet, is sent on its own; phrases heard
   while she is still answering wait and go together when she is done (one chat line at most; the player
   is told when some was cut).
7. **Failing quietly is not allowed, and neither is failing loudly forever:** missing files are named;
   a microphone that will not open is told once (voice detection tries again in the next conversation);
   a program that is not ready in 30 s is stopped; choosing a mode again retries.
8. **English only**, the owner's scope from 2026-11-28.

## Consequences

- A second Java process (~40 MB) plus the model (~105 MB) while it is on; nothing while it is off.
- The microphone opens only while push to talk is held or voice detection is listening.
- With speakers instead of headphones, voice detection can hear the game; text-to-speech will need the
  microphone muted while she talks.
- The program is unpacked as `voice-helper-<hash>.jar`, one file per version, so a copy another game is
  running is never overwritten (Windows locks it).
- Not yet: a bundled jar with the voice files, text-to-speech, a wake word; push to talk past 30 s keeps
  recording nothing without saying so.
