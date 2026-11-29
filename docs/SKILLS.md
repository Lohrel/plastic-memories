# Skill catalogue

Every skill an NPC can be asked for. This list is used four ways, so it is written once here:

1. the **decision engine** shows the criteria text as its options (ADR 010);
2. the **built-in rules engine** matches the trigger words;
3. the **server** implements each one as a task with its own validation;
4. it doubles as the implementation to-do list.

## Rules that apply to every skill

- **Only explicit requests count.** "I'm starving" is a hint, not an order, and triggers nothing. The NPC may talk about it, and the player can then ask. This is deliberate: an NPC who acts on every hint feels like a servant, not a person.
- **The NPC says no only for a reason.** Whether she agrees follows from her state (`Willingness`, ADR 022): the relationship does not allow the skill, she dislikes the player, or the work is heavy and she is worn out or in a foul mood. She ignores a player she hates. No dice, and no "later".
- **The server decides what is possible.** The decision engine only proposes. The server re-checks the sender, the NPC's identity, distance, permissions, cooldown and inventory, whatever the client claims.
- **Effort** of 0.5 or more marks heavy work, which a worn-out or foul-tempered NPC turns down.
- **Adding a skill** means: a row here, a task class, its server validation, and a line in `SkillId`. No prompt changes and no model retraining, because the options are text the model reads at runtime.

## Work

These are multi-stage tasks: walk somewhere, do something for a while, come back. They need pathing, tools and inventory, and they can fail (blocked, no target, interrupted).

| Skill | Criteria text (what the decision engine sees) | Trigger words | Effort | Needs | Status |
| --- | --- | --- | --- | --- | --- |
| `COOK` | cook raw food at a furnace and bring the cooked meal to the player | cook, roast, grill, prepare a meal | 0.7 | raw food, fuel and a furnace in reach | **implemented** |
| `GIVE_FOOD` | give the player food, fetching it from a nearby chest if they carry none | bring food, something to eat, hand me food | 0.4 | food she carries, else her home's kitchen; the food named and the count said, among what is there (ADR 025), else any food, four | **implemented** |
| `CHOP` | cut down trees, gather wood or logs | wood, log, timber, chop, axe, firewood | 0.6 | a tree within 128 blocks of her whose logs the player could break: the one the player looks at (trunk or crown) first, else the nearest she can walk to (block by block within 16 blocks, beyond that trees standing in the open, at most 32 blocks up or down); cuts it log by log as a player does, with her own axe (or the whole tree where FallingTree does that for players), picks up what falls and brings it back; only a tree she can finish from the ground; with no axe she says so (ADR 027) | **implemented** |
| `HARVEST` | farm: harvest crops, wheat, or replant a field | harvest, crop, wheat, farm, field | 0.6 | a hoe, a farm nearby | planned |
| `FISH` | catch fish at a river or lake | fish, fishing, river, lake, rod | 0.5 | open water nearby, and her own rod: she casts the game's own hook, reels in when the bobber dips, and brings what bit; the catch, Lure, Luck of the Sea and wear are the game's; with no rod she says so (ADR 027) | **implemented** |
| `HUNT` | hunt animals for meat | hunt, meat, boar, deer, game | 0.8 | a weapon | planned |
| `PROSPECT` | mine for ore, stone or coal | mine, ore, iron, coal, dig | 0.9 | a pickaxe, a cave or mine | planned |

## Presence

Cheap, immediate, and the ones players use most. No pathing beyond following, no tools.

| Skill | Criteria text | Trigger words | Effort | Needs | Status |
| --- | --- | --- | --- | --- | --- |
| `FOLLOW` | come along with the player, follow them | follow, come, with me, lead | 0.2 | nothing; can be asked from up to 64 blocks away; keeps the player's pace (sneak, walk, sprint) and runs past six blocks behind; lost past 80 blocks; ends when the player asks for anything else | **implemented** |
| `WAIT` | go and wait in a spot, here or over there, and stay until told otherwise | wait, stay, here | 0.1 | nothing; goes to the block the player is looking at (or stays put when the player looks at the NPC or the sky) and waits there, watching the player, until asked for anything else or 20 minutes pass; can be asked from up to 64 blocks away | **implemented** |
| `STOP` | stop whatever you are doing right now | stop it, stop following, never mind | 0.0 | nothing; ends this player's task where the NPC stands; can be asked from up to 64 blocks away | **implemented** |
| `FACE_PLAYER` | turn to face the player, pay attention | look, face, listen, attention | 0.0 | nothing; an idle NPC comes to a block away and watches the player for 10 s, a busy one only turns | **implemented** |
| `BATH` | take a bath in nearby water, bathe, wash | bath, bathe, wash | 0.3 | shallow water (one block deep, floor below, air above) within 16 blocks; sits in it for 60 s, in her bath wear (the towel unless another was chosen) | **implemented** |
| `LOOK_THERE` | look at what the player is pointing at | look at that, look over there, check that out | 0.0 | nothing; an idle NPC stops and looks for 6 s, a busy one only turns its head; the dialogue is told what is under the crosshair | **implemented** |
| `SHOW_ME` | show the player the way somewhere, lead them to a place | show me where, take me to, lead the way | 0.3 | a job block, the bell, or the NPC's own bed within 64 blocks; walks ahead and waits when the player falls behind; the place is read from the message by `Place` (English and Portuguese) and is the skill's only argument | **implemented** |
| `WATCH_SKY` | sit with the player and watch the sky, the sunset or the stars | watch the sunset, look at the stars | 0.1 | relationship 0 or more; sits beside the player for 60 s looking at the sun or moon; the dialogue is told the time and weather | **implemented** |
| `GUARD` | stand watch, defend the village, keep lookout | guard, watch, defend, protect | 0.7 | a weapon helps | planned |
| `GO_HOME` | go back home, go to bed, rest | home, bed, sleep, rest | 0.2 | a home | planned |

## Social

Small interactions that make an NPC feel present. Most are an animation, a sound and a line of dialogue, so they are cheap to add once the framework exists.

Two extra gates apply here:

- **Relationship gates.** Affection needs affection: `KISS` requires a high relationship (and, with MCA, marriage), `HUG` a positive one. The compliance decision handles the "not from you" case naturally, but the server enforces the floor as well.
- **A server switch.** Server owners can turn the social group off entirely, the same way some servers disable PvP.

| Skill | Criteria text | Trigger words | Effort | Gate | Status |
| --- | --- | --- | --- | --- | --- |
| `WAVE` | wave or greet the player | wave, hello, hi, greet | 0.0 | none | **implemented** |
| `HUG` | hug the player | hug, embrace, hold me | 0.1 | relationship above neutral; steps right up to the player and holds for 5 s | **implemented** |
| `KISS` | kiss the player | kiss | 0.2 | high relationship, or married; steps right up to the player and holds for 5 s | **implemented** |
| `DANCE` | dance, celebrate | dance, celebrate, party | 0.2 | none | **implemented** |
| `PUNCH_PLAYER` | hit or punch the player who asked | punch, hit me, fight me, spar | 0.3 | only the requesting player; a playful shove, knockback only, no real damage; off when the server disables it | **implemented** |
| `SIT` | sit down, take a seat | sit, seat, rest here | 0.1 | none | **implemented** |
| `SHOW_MOOD` | say plainly how they feel right now | how are you, mood, feeling | 0.0 | none | **implemented** |
| `PET_ANIMAL` | pet or stroke an animal, a dog, a cat | pet the, pet my, stroke the | 0.1 | an animal within 16 blocks: the one the player looks at, else their own pet, else the nearest; 6 s, hearts, the animal holds still | **implemented** |
| `SHARE_MEAL` | sit down and eat a meal together with the player | eat together, eat with me, share a meal | 0.2 | plain food (no effects) carried or in a nearby container the player may open; sits by the player and eats one item over 8 s; the item is only used up if the meal is finished | **implemented** |
| `EAT` | eat something herself | (model only) | 0.1 | plain food held out in the player's main hand (walks over to take it), else her own; eats one over 4 s, only used up if the meal is finished (and not at all from a creative player's hand); never searches containers | **implemented** |

`PUNCH_PLAYER` is the one with teeth, so it is deliberately narrow: it can only ever target the player who asked for it, it applies knockback rather than damage, and it obeys the server's own combat rules. It cannot be pointed at anyone else.

## Items

| Skill | Criteria text | Trigger words | Effort | Needs | Status |
| --- | --- | --- | --- | --- | --- |
| `FETCH_ITEM` | bring the player a particular item from a chest or storage | (model only) | 0.3 | the item named, among what she carries and what her home holds where its kind is kept (food: kitchen; armour: bedroom; the rest: storage); the count said, else one tool, weapon or piece of armour and four of anything else; brings what there is and she can carry (ADR 025) | **implemented** |
| `GIVE_ITEM` | give the player something they are carrying | give, hand me, pass, share | 0.3 | the item, and space in the player's inventory | planned |
| `TRADE` | buy or sell goods, barter, do business | trade, buy, sell, barter, deal | 0.3 | a profession that trades | planned |

## Reach

A skill is asked of an NPC from within 32 blocks, the distance she hears a private line from (beyond
it the line is held back: "You're too far from <name> to hear you"). The server lets `FOLLOW`, `STOP` and
`WAIT` reach 64, which now only typed commands (`/plasticmemories stop`, `do follow`) use (`SkillReach`). How far a task then takes her is the task's own: `CHOP` goes up to 128 blocks for a
tree, planning its paths that far only while it runs (`FarWalking`).

## Not skills

Deliberately absent, because the model must never produce them:

- anything with coordinates, commands, item ids or quantities;
- attacking another player or an NPC;
- breaking or placing blocks outside a skill's own task;
- anything that changes the shared world without a task the server wrote.

## Order of work

`CHOP` and `HARVEST` first: they exercise the same shape as `COOK` (go somewhere, work, come back) and give the decision engine real requests to classify. `FOLLOW` and `WAIT` next, as they are cheap and used constantly. The social group after that, as one batch, since they share an implementation.

`STOP`, `BATH`, `LOOK_THERE`, `SHOW_ME`, `WATCH_SKY`, `PET_ANIMAL`, `SHARE_MEAL` and `EAT` have seed phrasings from v9 of the skill model on, but no real play lines yet, so expect them to be recognised less reliably than the older skills until playtests add some. `/plasticmemories do <skill>` runs any skill directly for testing.
