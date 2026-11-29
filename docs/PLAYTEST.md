# Playing with friends

Everyone who joins needs the same mods as the host, plus an AI provider of their own.
Conversations, memories and API keys stay on each player's computer, apart from what their own AI
provider receives to write the replies. The host's world only ever sees which skill was asked for.

## Every player

1. **Minecraft 1.21.1 with NeoForge 21.1**, and these mods, identical versions for everyone:
   - `plastic_memories-b<N>.jar`, the same build for everyone (protocol 24: an older copy cannot join);
     remove any older `plastic_memories-*.jar` first, since two copies of the mod will not load
   - `mca-neoforge-7.7.36-beta.3+1.21.1.jar`
   - Essential, if that is how the world is shared
2. **Nothing else to install for the decision model**: the bundled jar carries it, for Windows and
   Linux, and unpacks it into `config/plastic_memories/decision-model/` the first time you join a
   world. Check it with `/plasticmemories decision`: it should say the model is loaded. On macOS the
   model does not run yet, and NPCs fall back to a short list of English phrases.
3. **An AI provider**: `/plasticmemories provider`, and your own API key (any OpenAI-compatible
   service). Each player pays for their own conversations.

## Talking to an NPC

- `/plasticmemories "Name"` starts a private conversation with a nearby villager; ordinary chat then
  goes to them. `/plasticmemories leave` returns to server chat.
- Ask for things the way you would in a story. What the NPC decides to do starts straight away,
  before the reply arrives.
- `/plasticmemories do <skill>` makes the NPC do a skill without asking, for trying things out.
- `/plasticmemories debug` shows in chat which skill started and how it ended. Off by default.

## Things to know on a shared world

- An NPC does one thing at a time. If a friend has her cooking, your request is refused; "stop" only
  stops what *you* asked for. In conversation she does not say so yet; a command such as
  `/plasticmemories do hug` always tells you how it went.
- Each player's conversation with an NPC is their own: she will not remember what she told
  someone else.
- The real lines people type are what the next version of the model is trained on, and they are in
  your `logs/` folder. **Those logs hold your whole private conversation**, the NPC's replies
  included, because Minecraft writes every chat line there. Share them only if you are happy for
  them to be read, and only with the person training the model.
