# ADR 026: Which item she brings is read without training: its names, the game's tags, an embedding model

- Status: Proposed (2026-10-09); revised 2026-11-27 with what play showed (see "Revision"), awaiting acceptance
- Date: 2026-10-09
- Builds on: [ADR 002](002-client-private-chat.md), [ADR 014](014-outcome-first-cascade.md),
  [ADR 024](024-gestures-from-her-reply.md), [ADR 025](025-she-knows-her-home.md)
- Supersedes: ADR 025 §3 (a trained "which item?" question in the skills model)

## Context

- **The item is read by the words of its name, and nothing else.** Since ADR 025 step 2 the client
  chooses among what she knows is there by the item's name in the game's language and its id's English
  words (`ItemAsked`); the count is read by rule (`AmountAsked`). "Some meat" and "a fish" name no item,
  and "traz as maçãs" with the game in English matches neither "Apple" nor "apple". Then GIVE_FOOD
  brings any food and FETCH_ITEM says there is none. "A golden apple" brings an apple when only apples
  are there.
- **Any food is the first food in the chest.** With no food named she takes the first stack that is
  food: rotten flesh, a spider eye or a pufferfish as readily as bread.
- **She is told only the 15 most plentiful kinds per area**, and her prompt says her home holds "only
  what is listed". In a storage room of 40 kinds a lone diamond is denied, to a question and to a fetch.
- **A trained item question costs what v15 is trying to save.** ADR 025 §3 put "which item?" to the
  skills model: more lines to write and review, one more question that may cost the requests accuracy
  (ADR 024 §2), and a model that cannot be trained on every modpack's items.
- **The game already groups its items.** Item tags: NeoForge 21.1 ships `c:foods/cooked_meat`,
  `c:foods/raw_meat`, `c:foods/raw_fish`, `c:foods/cooked_fish`, `c:foods/fruit`, `c:foods/vegetable`,
  `c:foods/candy`, `c:foods/food_poisoning`, `c:ingots`, `c:ores`, `c:gems`, `c:tools/melee_weapon`,
  `c:armors`, `c:seeds` and more; vanilla has `minecraft:logs`, `planks`, `wool`, `flowers`, `swords`.
  Mods that follow the convention put their items in them. Vanilla's `minecraft:meat` includes rotten
  flesh.
- **The game knows its items' names in every language it ships.** The client can load other
  languages' translations beside the one it plays in (`ClientLanguage.loadFrom`), vanilla's and the
  mods'.
- **Embedding models match meaning without training.** EmbeddingGemma 2 (Google, 2026-10-06): its
  text part has 270M parameters and needs about 191 MB of memory quantized, by Google's figure; Apache
  2.0; ONNX Runtime, which the mod runs, is not among the runtimes Google lists. Smaller multilingual
  models with ONNX exports exist (multilingual-e5-small, about 120M parameters). An embedding carries
  meaning, not quantities: "12 apples" and "3 apples" come out nearly the same.

## Decision

### 1. No trained model chooses the item

The client reads it, and the player's words never leave it (ADR 002): the server gets only the item
id and the count, as now, and checks her pack and chests (ADR 025 §5). Three steps, in order; a step
that is not sure does not answer, and when none answers she has none of it to bring. A wrong item is
worse than none.

1. **Its name**, in any of the eight languages `AmountAsked` reads (the game's own translations,
   vanilla and mods) or its id's words. A name said in full beats part of one: "a golden apple" is not
   an apple. Among what she knows is there first; then among every item in the game, so the server can
   find what she was not told of, or she can say exactly what is not there ("no Golden Apple in the
   kitchen"). Words that say where rather than what ("the chest", "o baú") name no item.
2. **Its group**, from sections kept like a lorebook: each is a group's words in the eight languages
   ("meat, carne, viande, Fleisch, мясо, 肉") and the tags it stands for, in order
   (`c:foods/cooked_meat`, then `c:foods/raw_meat`). Among what is there: nothing from
   `c:foods/food_poisoning` unless it is named, the first tag before the next, then the most plentiful.
   The sections ship with the mod and are reviewed by the owner like training labels.
3. **An embedding model**, for what names and sections miss (descriptions, typos, words no section
   has): the player's words against the names of what is there, chosen only above a similarity floor
   and clearly ahead of the runner-up, both set on the test set (§5). Tried with EmbeddingGemma 2's text
   part, a smaller multilingual model with ONNX exports, and our own encoder. It ships only if it adds
   right items on the test set without adding wrong ones; how it ships (in the jar, or as a download the
   player chooses) is decided with its numbers.

### 2. The count stays a rule

`AmountAsked`, unchanged. One kind per request: "12 meat" with 5 steak and 10 cooked porkchop brings
the 10 porkchop. Mixing kinds, and several items in one request ("bread and 3 apples"), come later.

### 3. Any food is safe food

With no food named she brings nothing from `c:foods/food_poisoning`, and plain meals before other food.
Checked on the server, whatever the client asked.

### 4. She knows more than she names

The server sends up to 64 kinds per area, for reading the item; her prompt names the 15 most plentiful
and, when there are more, says so ("and 12 other kinds") instead of "only what is listed".

### 5. Measured on an item test set

About 150 requests in the owner's style, in English and Portuguese and a few in other languages, each
with what her home holds and the expected item (or none) and count; reviewed by the owner, and never
trained on. Each step is measured alone and together: the right item, a wrong item (the worst), none
when it was there, the right count; for the embedding candidates also memory and time per message. The
order in §1 is where we start: if the embedding model does better earlier, or alone, the order follows
the numbers.

## Revision (2026-11-27)

What play showed since October, and the owner's direction:

- **"Bar" is the owner's word for an ingot**, as *barra* is in Portuguese. "There is a iron bar on the
  chest, can you fetch it?" brought nothing: "iron bar" matched every word of the Iron Bars block, which
  beat the Iron Ingot she knew was there (a name said in full beats part of one), and there were no Iron
  Bars. "8 copper bars" named nothing at all, so she asked which. Two sessions, the same word.
- **The owner chose the lorebook as the way** ("quick recall of the lorebook is inexpensive and fixes not
  only this problem but many more as we keep adding capabilities"): §1.2's sections become the mod's
  general vocabulary, kept like a lorebook and reviewed like labels; items first, later whatever else she
  must recognise by its everyday words (places, animals, mobs), each its own section type.

Changed by this revision:

- **§1, the order:** a section's words, when what the section stands for is there, beat a name said in
  full that is not there. Section words are group words (bar, ingot, *barra*, *lingote*; meat, *carne*),
  never an item's own name, so "a golden apple" still beats her apples: no section lists "golden apple".
  She says what she brings when it is not the name said ("No iron bars; here are the iron ingots").
- **§1.2, a first section:** ingots: "ingot, ingots, bar, bars, barra, barras, lingote, lingotes, lingot,
  Barren, слиток" → `c:ingots`. With meat, fish, fruit, vegetables, wood (logs, planks), stone and ore
  as the first set, for the owner's review.
- **Steps:** the sections (step 4) come before the embedding candidates and may follow step 1 directly,
  with the test set (step 2) built alongside: the evidence for them is in hand.

## Consequences

- v15 has no item question: the skills model answers requests and gestures (ADR 024). Fewer lines to
  write, and one question fewer that could cost the requests accuracy.
- Items from mods are understood through their tags and translations, with no training.
- The client loads seven more languages' item names: a few MB of text, once per resource reload.
- An embedding model, if one ships, runs on the client off the game's thread like the decision models,
  with the vectors of item names kept once computed. EmbeddingGemma 2's text part alone needs more memory
  than all of v15's decision models (about 103 MB, ADR 024).
- The longer lists (§4) change the NPC state packet: a protocol bump.
- If an embedding model ships for items, the same model can be measured as a search that narrows the
  skills before the skills model chooses, under the rule every change follows: it must cost the play
  set nothing.

## Steps

1. Safe food (§3) and the longer lists (§4).
2. The item test set, reviewed by the owner; today's reading measured on it.
3. Names in every language, and every item in the game (§1.1); measured.
4. The sections (§1.2), their word lists reviewed by the owner; measured.
5. The embedding candidates (§1.3), measured; the owner decides whether and how one ships.
6. ADR 025 §3 marked superseded; the v15 recipe without the item question.
