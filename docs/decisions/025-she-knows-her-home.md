# ADR 025: She knows what her home holds, and fetches the item and count asked for

- Status: Accepted (2026-09-25); built after ADR 021 step 4. Amended 2026-11-30 (see "Amended
  2026-11-30" below): food in the kitchen first, then the whole house; a 60-block reach from home
- Date: 2026-09-25
- Builds on: [ADR 014](014-outcome-first-cascade.md), [ADR 021](021-npc-life-rules.md) (the home and
  its areas), [ADR 024](024-gestures-from-her-reply.md) (one model, several questions)

## Context

- **Her answers about things are made up.** "Is there anything to eat?" reaches the language model
  with nothing about what is in the house, so it invents an answer. The only fact the server sends
  before a message, `FoodAvailability` (can COOK start?), is no longer read by the client.
- **FETCH_ITEM cannot be built without knowing which item and how many.** It is recognised and
  answered "beyond her for now". The decision models choose among described options; they do not
  pull an item or a number out of a sentence.
- **Where she may search is already decided** (ADR 021): chests only inside her assigned home, none
  without one; the home has areas (Kitchen, Storage, Bedroom, Bathroom) that guide her choices.

## Decision

### 1. Each item kind has one area

| kind | area |
| --- | --- |
| food | Kitchen |
| ores, metals, tools, weapons, blocks, wood, crops and seeds, mob drops, everything else | Storage |
| clothes and armour | Bedroom |
| towels, soap, bath things | Bathroom |

She searches only that area's chests. **Food is looked for in the Kitchen only**: with none there,
she says plainly that she found no food in the kitchen. Nothing falls back to another area.

### 2. What she knows is told to her as fact

With every message the server sends the client, for the NPC being spoken to, what she carries and
what the chests of her home's areas hold: item kinds and counts, per area, at most about 15 kinds per
area (the largest counts first). It replaces `FoodAvailability`. The direction states it as fact, as
ADR 014 states an outcome ("In the kitchen: 5 cooked beef, 12 carrots. You carry 2 bread."), so a
question is answered truthfully and she can offer to fetch. No model decides anything here.

Only a player who may ask this NPC for things, and is near her, is told; the rest learn nothing, as
for her other state (ADR 003). In multiplayer no one sees into chests through her that they could not
open themselves. With no home she knows only her own pack.

### 3. Which item: the model chooses among what is there

For a FETCH_ITEM or GIVE_FOOD request the skills model is asked a further question, "Which item does
the player want?", with the item kinds in the right area as options (the Kitchen's for food), named in
the player's language, and "none of these". It can only choose an item that exists; "none" means she
has none of it to bring. Food asked for is always GIVE_FOOD, wherever it is ("bring me 12 apples").

A question offers at most 15 options and "none", so it is asked in two steps when needed: first the
kind (food, crops, ores and metals, wood and blocks, tools and weapons, armour and clothes, plants and
flowers, other), then the item within it.

### 4. How many: read by rule, not by the model

A number reader takes digits ("12"), number words up to twenty in the eight languages, "a dozen",
"half a dozen", "a stack" (64) and "all of them". With no number: **one** tool, weapon or piece of
armour; **four** of anything else. She brings as many as are there, up to what she can carry, and says
so when it is fewer ("There were only 8 apples").

### 5. The server checks and does it

*Changed by ADR 027 §2 (2026-10-09): "she may open it" is now the server's protection alone, asked as
the player who asked her; there is no membership check of ours. Who is told what the home holds (§2)
is unchanged.*

The client sends the server the NPC, the item and the count; never the player's words. The server
treats it as a hostile client's request: the item is in a chest of the right area of her home, she
may open it, the count is capped, and everything is checked again just before each transfer (ADR
021). She walks there, takes the items, brings them and hands them over; the result ("brought 8 of
12", "no apples in the storage") is told in her reply, as every task's since ADR 014.

## As built

- *Step 1 (2026-09-25):* what she knows. `HomeKnowledge` (server) counts her pack and the containers
  of each marked area she may open for the player asking (members only; no claim-mod event, nothing
  moved); `HomeContents` travels in the NPC state (ids and counts, 15 kinds a list, read strictly by
  the client, which drops anything that is not an item id); `HomeFacts` words it with the client's own
  item names, in a "what you know, as fact" section of her prompt, apart from the direction (whose
  512-character budget a list must never overflow). `AmountAsked` (the count by rule, eight
  languages) and `ItemAsked` (the item among what is there, by its names in the game's language and
  English, until v15's item question) are built and tested, not wired yet: they come with FETCH_ITEM.
  From the independent review: her pack and whose home it is come first, and a list past the
  prompt's budget is cut at a sentence, not dropped; item names are one line of at most 64
  characters (a server's resource pack can rename items), read on the client's own thread; counts
  are capped, not dropped; Chinese and Japanese numerals count only before a counter (一緒に is
  "together"). Known limits of reading by rule, until the model does it: "at 5 o'clock" reads 5,
  "15 minutes" 15, "10k" 10; "cooked beef" finds raw beef where the cooked one is called Steak.
- *Step 2 (2026-10-08):* FETCH_ITEM, and GIVE_FOOD for a named food. The client reads the order on
  its own thread (`ItemOrders`, with `ClientItemCatalogue` naming items in the game's language and in
  English from the id): candidates are what she carries and, per area, only the things whose kind is
  kept there (`HomeArea.of`: food, kitchen; armour, bedroom; the rest, storage), food only from the
  kitchen. The skill detail carries `ItemOrder` ("minecraft:apple 12", or "12" for any food), up to
  128 characters; the server parses it strictly and checks the id against its own registry
  (`BringOrder`). A fetch with nothing chosen is sent with no detail, and the server answers why:
  NO_HOME, NOT_A_MEMBER or the new NO_ITEM. `GiveFoodTask` runs every fetch: the start counts what
  she carries, what the area's containers hold and what she has room for (`GiveFoodStartPlanner`),
  she goes from chest to chest until she has the amount, then hands over only what was asked for.
  The result packet carries a count: how many she sets off to bring (STARTED, so "there were only 8"
  is in the first reply) and how many she brought (SUCCESS, told on the next turn). Without a count,
  "bring me food" still brings four of any food, now from as many kitchen chests as it takes.
  From the independent review: an item she carries may be her home's (left over from a member's
  fetch cut short), so with a home only its people may ask her for one; food she carries she still
  shares. Fewer than asked is told as what she brings, not why (it may be all she can carry), and the
  player's number is quoted only if they said one. An id too long for the packet is never ordered;
  with what her home holds unknown, a fetch claims nothing. The start stops opening chests once it
  knows of enough; horse and wolf armour are kept in storage.
  Protocol 17. Known limits: a food named that is not in the kitchen is not recognised, so she
  brings other food (v15's "none of these" answers it); an item she cannot name in the game's
  language or by its id's words ("steak" for cooked beef) is not found.

## Amended 2026-11-30: the whole house, and how far she goes back

Play, 2026-11-30: "I'm hungry" at lunch got "there's nothing here to eat". The cause was the eat skill
(she eats from her own pack), not the search; but the owner chose, asked, to widen where food is looked
for and to bound how far she goes home:

1. **Food, cooking and fuel: the kitchen first, then the rest of the house.** Every chest, barrel and
   furnace inside the home's outline counts, whatever its size, looked in after the kitchen's own,
   nearest first (`HomeContainers.containersFor`, `furnaces`). Other things are still looked for only in
   the area they are kept in. What she is told the home holds (HomeKnowledge) stays by area.
2. **Within 60 blocks of the home's outline she goes home** for a task, whatever she was asked; inside
   the house she is at no distance. **Farther, she uses what is within 16 blocks of her** (as with no home
   here), and with nothing there says her home is too far (`HOME_TOO_FAR`). Her home's contents are not
   told her then: she is away.
3. "Kitchen not marked" and "no chest" are said only when the house has nothing to look in at all.

## Consequences

- Needs ADR 021 step 4 (the home and area item) first.
- The skills model gains the item question: training lines are requests for items, each shown with
  item options drawn from Minecraft's items, the right one among them or not. v15 carries requests,
  gestures (ADR 024) and items, so it is trained once.
- In the training data, "is there anything to eat around here?" is nothing asked (she answers from
  what she knows); "do you have any food?" and "get me the apples from the chest" are requests.
- STORE_ITEM and SORT_CHEST can use the same areas later: things put away where their kind belongs.
