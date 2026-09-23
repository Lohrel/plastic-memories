# Skill catalogue

Every skill an NPC can be asked for. This list is used four ways, so it is written once here:

1. the **decision engine** shows the criteria text as its options (ADR 010);
2. the **built-in rules engine** matches the trigger words;
3. the **server** implements each one as a task with its own validation;
4. it doubles as the implementation to-do list.

## Rules that apply to every skill

- **Only explicit requests count.** "I'm starving" is a hint, not an order, and triggers nothing. The NPC may talk about it, and the player can then ask. This is deliberate: an NPC who acts on every hint feels like a servant, not a person.
- **The NPC may say no.** Every skill goes through the compliance decision first (`OBEY`, `REFUSE`, `DELAY`, `IGNORE`), which reads relationship, mood, energy, what they are already doing, and the time.
- **The server decides what is possible.** The decision engine only proposes. The server re-checks the sender, the NPC's identity, distance, permissions, cooldown and inventory, whatever the client claims.
- **Effort** feeds the compliance weights: a bigger number makes a tired or unfriendly NPC likelier to refuse.
- **Adding a skill** means: a row here, a task class, its server validation, and a line in `SkillId`. No prompt changes and no model retraining, because the options are text the model reads at runtime.

## Work

These are multi-stage tasks: walk somewhere, do something for a while, come back. They need pathing, tools and inventory, and they can fail (blocked, no target, interrupted).

| Skill | Criteria text (what the decision engine sees) | Trigger words | Effort | Needs | Status |
| --- | --- | --- | --- | --- | --- |
| `COOK` | cook raw food at a furnace and bring the cooked meal to the player | cook, roast, grill, prepare a meal | 0.7 | raw food, fuel and a furnace in reach | **implemented** |
| `GIVE_FOOD` | give the player food, fetching it from a nearby chest if they carry none | bring food, something to eat, hand me food | 0.4 | food in reach or a nearby container | **implemented** |
| `CHOP` | cut down trees, gather wood or logs | wood, log, timber, chop, axe, firewood | 0.6 | a tree nearby whose logs the player could break | **implemented** |
| `HARVEST` | farm: harvest crops, wheat, or replant a field | harvest, crop, wheat, farm, field | 0.6 | a hoe, a farm nearby | planned |
| `FISH` | catch fish at a river or lake | fish, fishing, river, lake, rod | 0.5 | open water nearby | **implemented** |
| `HUNT` | hunt animals for meat | hunt, meat, boar, deer, game | 0.8 | a weapon | planned |
| `PROSPECT` | mine for ore, stone or coal | mine, ore, iron, coal, dig | 0.9 | a pickaxe, a cave or mine | planned |

## Presence

Cheap, immediate, and the ones players use most. No pathing beyond following, no tools.

| Skill | Criteria text | Trigger words | Effort | Needs | Status |
| --- | --- | --- | --- | --- | --- |
| `FOLLOW` | come along with the player, follow them | follow, come, with me, lead | 0.2 | nothing; ends when the player asks for anything else | **implemented** |
| `WAIT` | stay here, stop following, wait in this spot | wait, stay, stop, here | 0.1 | nothing | planned |
| `FACE_PLAYER` | turn to face the player, pay attention | look, face, listen, attention | 0.0 | nothing | planned |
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
| `HUG` | hug the player | hug, embrace, hold me | 0.1 | relationship above neutral | **implemented** |
| `KISS` | kiss the player | kiss | 0.2 | high relationship, or married | **implemented** |
| `DANCE` | dance, celebrate | dance, celebrate, party | 0.2 | none | **implemented** |
| `PUNCH_PLAYER` | hit or punch the player who asked | punch, hit me, fight me, spar | 0.3 | only the requesting player; knockback only, no real damage; off when the server disables it | **implemented** |
| `SIT` | sit down, take a seat | sit, seat, rest here | 0.1 | none | **implemented** |
| `SHOW_MOOD` | say plainly how they feel right now | how are you, mood, feeling | 0.0 | none | **implemented** |

`PUNCH_PLAYER` is the one with teeth, so it is deliberately narrow: it can only ever target the player who asked for it, it applies knockback rather than damage, and it obeys the server's own combat rules. It cannot be pointed at anyone else.

## Items

| Skill | Criteria text | Trigger words | Effort | Needs | Status |
| --- | --- | --- | --- | --- | --- |
| `GIVE_ITEM` | give the player something they are carrying | give, hand me, pass, share | 0.3 | the item, and space in the player's inventory | planned |
| `TRADE` | buy or sell goods, barter, do business | trade, buy, sell, barter, deal | 0.3 | a profession that trades | planned |

## Not skills

Deliberately absent, because the model must never produce them:

- anything with coordinates, commands, item ids or quantities;
- attacking another player or an NPC;
- breaking or placing blocks outside a skill's own task;
- anything that changes the shared world without a task the server wrote.

## Order of work

`CHOP` and `HARVEST` first: they exercise the same shape as `COOK` (go somewhere, work, come back) and give the decision engine real requests to classify. `FOLLOW` and `WAIT` next, as they are cheap and used constantly. The social group after that, as one batch, since they share an implementation.
