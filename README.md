# Plastic Memories

**Minecraft villagers you can actually talk to, who remember you, and who do what they agree to.**

Plastic Memories brings SillyTavern-style roleplay to Minecraft NPCs. Talk to a villager in your own
words and they answer in character through the AI provider you choose. When you ask for something,
they don't just say yes: they cook a real meal at a real furnace, walk you to the blacksmith, sit
with you to watch the sunset, or turn you down if they don't know you well enough.

Built for NeoForge 1.21.1, on top of MCA Reborn's villagers.

## What NPCs can do

| | |
| --- | --- |
| **Work** | cook raw food at a furnace, bring you food or any item from her home (as many as you ask), chop a tree, fish, share a meal with you |
| **Company** | follow you at your pace, wait where you point, stop, come and look at you, look at what you point at, show you the way around the village, sit down, watch the sky with you, take a bath |
| **Affection and play** | wave, hug, kiss, dance, a playful shove, pet an animal, tell you how they feel |

Everything happens in the world with real items, real paths and real permissions. A chest you
couldn't open, they can't either: the server's protection decides. A home organizes where things are
kept: mark it and its kitchen, storage, bedroom and bathroom with a **Home Deed** (paper and a wooden
door), then right-click the NPC with it. Food and cooking come from the kitchen only, armour from the
bedroom, everything else from storage; with no home she looks in the chests around her. Asked for 12
apples, she brings 12, or says there were only 8. Sneak and right-click her with an empty hand to open
her inventory, a player's: a pack, the armour she wears (it protects her) and an off hand. Whoever
placed her and her home's people may give her things or take them; at her death everything drops.
What she holds is from her pack: she chops with her own axe and fishes with her own rod, and they
wear as a player's do. What she brings she tosses at your feet, as a player hands things over. With no axe or rod, no fuel, no water nearby or nothing raw to cook, the task
simply ends: nothing is conjured up to make it work. Affection is earned: the server checks the relationship before a hug
or a kiss, whatever the client asks for.

## How it works

1. **You talk.** A private conversation (`/plasticmemories "Name"`) sends your chat to that NPC only,
   on your own computer.
2. **A small model decides.** A decision model on your machine reads what you said (about 50 ms,
   no internet needed, trained on English, Portuguese, Spanish, French, German, Russian, Chinese
   and Japanese) and picks what you are asking for, if anything: a category first, then the
   skill.
3. **The NPC acts, then speaks.** The skill starts straight away on the server, which checks
   distance, permissions and relationship before anything moves. Your AI provider writes the reply,
   told what the NPC decided, what they can see and how they feel about you, so the words match
   what they are doing.

Your conversations, memories, character cards and API keys stay on your computer, apart from what
goes to the AI provider you chose, which writes the replies. The server and other players never see
them: the server only learns which skill was asked for (and, to be shown somewhere, which kind of
place), never what was said. Minecraft itself does write every chat line to your own
`logs/latest.log`, conversations included, so read a log before you share it.

## Architecture

The design rule: **a language model writes the words, but never decides what happens in the
world.** Asking an LLM to also pick actions made NPCs slow, expensive, and unreliable in exactly
the place where they must be reliable. So the choice of action moved to a small, fast, local
classifier with a fixed menu, and the LLM is told afterwards what was decided.

```mermaid
flowchart LR
    subgraph Client["Player's computer"]
        M[Chat message] --> C["Category model<br/>work · company · affection · talking"]
        C --> S["Skill model<br/>one category's skills + 'nothing'"]
        S --> R["Rules engine<br/>agree? tone? from mood and relationship"]
        R --> D["Direction for the LLM<br/>what she decided, what she sees"]
        D --> P[Your AI provider] --> Reply[Reply in character]
    end
    R -- "skill id only" --> V
    subgraph Server["Server (authoritative)"]
        V["Validation<br/>distance · permission · relationship · cooldown"] --> T["Task<br/>pathing, containers, furnace, seat..."]
    end
```

### The decision model

- **Format from [Laya](https://github.com/NandhaKishorM/laya).** A decision is a typed question with
  described options (`COOK: cook raw food at a furnace and bring the cooked meal to the player`),
  and the model scores a marker token for each option. Because it reads the descriptions rather than
  a fixed label set, the same model answers any subset of skills the NPC can do right now.
- **Distilled small.** Laya's 307M multilingual model was the reference point (0.82 on our skills,
  ~100 ms). The shipped model is mmBERT-small fine-tuned in the same format, then cut down:
  factorised embeddings (the 256k-token vocabulary compresses almost for free), 12 of its 22 layers,
  int8 weights. **57 MB, ~20 ms on a CPU, 8 languages.**
- **Two stages.** A 6-layer category model picks *work / company / affection / talking* first, and
  the skill model only sees that category's skills. On the real chat lines collected at the time this
  took accuracy from 0.85 to 0.93, mostly by never offering the skill that steals the answer: "wait here" can no
  longer be read as "fetch food".
- **Measured on real play, not on synthetic data.** An early model scored 0.94 on generated test
  sentences and 0.64 on what players actually typed. Since then every change is scored against a
  hand-labelled set of real lines from play sessions, and the biggest gains have come from training
  data that looks like roleplay ("*We eat breakfast* alright, today we head to the mines, follow me")
  rather than from a bigger model.
- **Fails closed.** The NPC acts only on a clear reading (probability and margin thresholds chosen
  from the play set). Anything less and she just talks. If the model will not load, a rules engine
  answers instead, and the conversation never breaks.

### In the game

- **Runs inside the JVM**: ONNX Runtime and Hugging Face tokenizers through their Java bindings,
  repackaged as a nested library without their native binaries. The all-in-one jar carries the
  natives for each platform and unpacks only the right ones, each checked against a SHA-256
  manifest.
- **Off the game thread**, on its own workers, and loaded in the background when you join a world.
- **Server-authoritative skills.** Clients are treated as hostile: a packet carries an NPC, a skill
  name and at most one bounded argument. Every target (where to wait, what to look at, which animal
  to pet) is worked out on the server from the player's own position and facing. Tasks drive the
  villager's own brain rather than fighting it, and yield to danger.
- **Private by construction.** Dialogue, memories, cards and API keys live only on each client, per
  world, player and NPC. The server stores only public NPC profiles.

The model is trained in a separate project: data built from roleplay-shaped seeds, contrastive
"talk that sounds like a request" examples, Amazon's MASSIVE intent dataset for general option
matching, and machine translation of every seed into the eight supported languages.

## Install

1. Minecraft 1.21.1, NeoForge 21.1, and MCA Reborn 7.7.36.
2. `plastic_memories-b<N>.jar` in `mods/`, **and remove any older `plastic_memories-*.jar` first**: each
   build has its own file name, and two copies of the mod will not load. It carries the decision model
   for Windows and Linux and unpacks it on first use. (The small jar without the model works too, with a
   rules engine that understands a short list of English phrases.)
3. In game, `/plasticmemories provider` and an API key for any OpenAI-compatible service.
4. Stand near a villager and `/plasticmemories "Their Name"`.

Dressing an NPC: while talking to her, `/plasticmemories appearance` opens her wardrobe. The Body tab
holds her name, size, skin and eyes; Everyday, Sleep, Bath and Swim each hold an outfit (hair, hat, top,
bottom, shoes, a full outfit and three accessories), which she changes into by herself. Click a
thumbnail to put it on, Draw to make a new item, and Edit, Rename, Copy, Delete or Take for the one
clicked. Your items, saved outfits and saved looks stay on your computer; Save dresses her, for
everyone. Import turns a downloaded skin into a body and items.

Playing with friends: see [docs/PLAYTEST.md](docs/PLAYTEST.md). Every player needs the same jar and
their own provider.

## Commands

| Command | |
| --- | --- |
| `/plasticmemories "Name"` | start a private conversation with a nearby NPC (beyond 32 blocks she can't hear you; the conversation stays open) |
| `/plasticmemories leave` | go back to normal chat |
| `/plasticmemories provider` | set up your AI provider |
| `/plasticmemories voice` | speak to her: push to talk or voice detection |
| `/plasticmemories character` | the NPC's shared profile, and your own private card for them |
| `/plasticmemories persona` | who you are to the NPCs |
| `/plasticmemories lorebook` | your lorebooks and cards |
| `/plasticmemories memory status` / `clear` | what this NPC remembers of you |
| `/plasticmemories stop` | stop what the NPC is doing for you |
| `/plasticmemories do <skill>` | make the NPC do a skill directly, for trying things out |
| `/plasticmemories decision [message]` | which decision engine is live, and what it reads in a message |
| `/plasticmemories debug` | show skill results and "thinking" in chat |

## Character cards

Put character cards (PNG, JSON or `.charx`) in:

```text
config/plastic_memories/character-cards/
```

Open an NPC's profile (`/plasticmemories character`), switch to **My card**, and press **Card...** to pick one from a portrait grid. My card shows the card's fields (description, personality, scenario, first message, examples, system prompt, post-history) and lets you edit them for that NPC; **Reset to file** undoes your edits. Everything here is private: it's stored on your computer only, per world and NPC, and the card file itself is never changed. The folder is the collection, so editing or deleting a file there changes what the picker shows.

## Personas

`/plasticmemories persona` opens your saved personas: who you are to the NPCs, like SillyTavern and Marinara personas. Each has a name and a description.

- **Use** makes a persona active for every NPC. `/plasticmemories persona next` switches to the next saved persona without opening the screen.
- **Lock to NPC** makes a persona the one a specific NPC always sees, whatever is active.
- The name replaces `{{user}}` (and `<USER>`) in cards, lorebooks and profiles; `{{char}}` (and `<BOT>`) becomes the NPC's name. With no persona, your Minecraft name is used.

Personas are stored only on your computer, in `config/plastic_memories/personas.json`.

## Decision model

The bundled jar unpacks the model into `config/plastic_memories/decision-model/` the first time you
join a world, checking every file against its checksum. Whenever a jar brings a different bundle, or
a file it unpacked has gone missing, it unpacks again; an unpack that did not finish is never loaded.
A folder you filled by hand, which the jar has never unpacked into, is left alone:

```
decision-model/
├── model.onnx          which skill, among one category's
├── coarse.onnx         which category: work, company, affection, or just talking
├── tokenizer.json
└── native/             ONNX Runtime and the tokenizer for your platform
```

`/plasticmemories decision` says which engine is live and names anything missing.
`/plasticmemories decision cook me something` shows what it reads in a message. macOS is not
bundled yet; there the rules engine answers.

The models are trained in a separate project, against real lines from play: see
[docs/SKILLS.md](docs/SKILLS.md) for every skill and the words the model reads for it.

## Speaking to her

Speech to text is off until you turn it on: **Mods > Plastic Memories > Config > Voice...**, or
`/plasticmemories voice`. English only.

- **Push to talk:** hold **B** (rebind it under Controls > Plastic Memories) while you talk, up to 30 s.
- **Voice detection:** while a private conversation is open, each phrase you say is sent when you pause.

What she hears is sent to her exactly as if you had typed it, and only during a private conversation.
It runs on your computer: a small program the mod starts with the game's Java (Moonshine tiny with
Silero voice detection, through sherpa-onnx), which loads only while speech to text is on, opens the
microphone only while listening, and uses about 150 MB. Its files go in:

```
voice/
├── native/             sherpa-onnx's library and its ONNX Runtime for your platform
├── speech-to-text/     encoder_model.ort, decoder_model_merged.ort, tokens.txt
└── silero_vad.onnx
```

under `config/plastic_memories/`. They are not bundled yet; the voice screen names anything missing.
See [ADR 030](docs/decisions/030-speaking-to-her.md).

## Lorebook imports

Drop lorebook files into:

```text
config/plastic_memories/lorebook-inbox/
```

The library scans this directory when opened or refreshed. Accepted files are imported into client-local storage without a network upload and stay off until the player switches them on for all NPCs or for one NPC.

Supported source shapes include:

- SillyTavern-compatible World Info and embedded character books;
- Character Card V1/V2/V3 JSON;
- V2/V3 card metadata in PNG/APNG files;
- V3 `.charx` card packages;
- native Marinara `marinara_lorebook` and `marinara_character` envelopes.

Profile selection is automatic: native Marinara envelopes use Marinara semantics, while all other supported sources use SillyTavern semantics. Chub is not a separate runtime profile; Chub-hosted card and lorebook files are handled through the supported SillyTavern-compatible shapes. Existing local libraries using the removed profile names are migrated to SillyTavern when loaded.

Imported content remains client-only and is included in private provider prompts only after it is switched on or picked.

## Building

Java 21. The first build downloads the pinned MCA Reborn dependency into `build/dependencies/` and
checks its SHA-256.

```bash
./gradlew test
./gradlew build                                        # build/libs/plastic_memories-<version>.jar
./gradlew bundledJar -PdecisionModelBundle=<folder>    # build/libs/plastic_memories-b<N>.jar, the play jar
tools/install-test.sh "what it brings"                 # into the Prism test instance, with a backup and a log line
```

Builds are named `b<N>`, N being the number of commits that lead to them, so a later build has a bigger
number; `-dev` means uncommitted changes were built in. The name is in the jar's file name, the Mods
list's version, `/plasticmemories status` and the game log. `tools/install-test.sh` backs up the jar it
replaces as `~/Projects/plastic-memories/store/builds/<build>.jar` and adds a line to `INSTALLED.md` there.

Game-facing changes are checked by hand in a disposable Prism Launcher instance, following
[the manual test](docs/ALPHA-4-MANUAL-TEST.md). Every player in a multiplayer game must run the
exact same jar: skills and results travel by protocol version (currently 24).

## Canonical documents

- [Changelog](CHANGELOG.md)
- [Product](docs/PRODUCT.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Interoperability](docs/INTEROPERABILITY.md)
- [Privacy and security](docs/PRIVACY-AND-SECURITY.md)
- [First vertical slice](docs/MVP.md)
- [Architecture decisions](docs/decisions/)
