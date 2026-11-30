# ADR 036: She eats like a person, and speaks up

- Status: Accepted (2026-11-30): the owner's answers are in §1 and §2, every proposed detail agreed;
  only her owner hears her speak up for now ("later on we will get back to how the multiplayer aspect
  works"). Built after ADR 033.
- Date: 2026-11-30
- Builds on: [ADR 011](011-conversation-pipeline.md), [ADR 027](027-a-players-body.md),
  [ADR 031](031-she-speaks-the-game-shows.md), [ADR 033](033-her-pace-and-meal-times.md)
- Amends: ADR 027 §1 (what she eats on her own), ADR 011 (she may speak without a line from the player)

## Context

ADR 033 §2 stopped her *bringing* raw food. The owner, after b106: "She also should skip raw beef unless
her hunger is zero, and if she does eat it, she will comment on it."

She eats in three places today:

1. **On her own** when hungry (PlasticNpc.EatWhenHungry): the best food in her pack. Raw beef is fine
   any time; raw chicken and rotten flesh only at food 0; poison never.
2. **When asked** (EAT, EatTask): "go eat something", or food the player holds out to her.
3. **Eating together** (SHARE_MEAL): her portion, from her pack.

And she only ever speaks in answer to a player's line (ADR 011). Nothing lets her say something because
of what just happened to her.

## Decision

### 1. Raw food only when starving

1. **Raw or bad food**: anything a furnace would cook into food (raw meat, raw fish, raw potato, by the
   world's recipes, ADR 033 §2.5), and rotten flesh and raw chicken as today. She eats these **only at
   food 0**. Poison (spider eye, poisonous potato, pufferfish) never.
2. **On her own**: the rule above; otherwise she eats the best ready food, as today. With only raw food
   and some hunger left, she waits.
3. **Asked to eat** with only raw food, not starving: **she cooks it for herself**, at a furnace with fuel
   (COOK's own rules, ADR 007), and then eats it. If she cannot cook (no furnace, no fuel) she says so
   and does not eat. At food 0 she eats it raw.
4. **Food held out to her** that is raw: **she refuses unless starving** (food 0), and her reply says why
   (it is the player's turn, so it is an ordinary reply).
5. **Eating together**: her own portion is ready food, like yours (ADR 033 §2.5). At meal times eating
   together comes first (ADR 033 §2.7).
6. **Eating raw food, she speaks up** about it (§2), with no line from the player.

### 2. She speaks up

A general way for her to say something because of a moment, not a player's line. The first moment is
eating raw food (§1.6); others are added only when the owner asks.

1. **A moment** happens on the server (`she ate raw beef, starving`). The server tells **her owner**, if
   within earshot (32 blocks). Nobody else, for now: how other players hear her is left for later (the
   owner: asking every player's game for its own line "is a bit too much").
2. **The owner's game** asks the reply model for one short line from her, with the moment as the fact
   and no player line (ADR 031: she says it in her own words). It is shown like a reply, kept in the
   owner's conversation with her and in the logs.
3. **At most once a minute** per NPC, in real time. A moment in that minute, with a reply still
   pending, or with the owner out of earshot, is **told next time** the owner talks to her instead, if
   within 10 minutes.
4. No provider set up: nothing is said, as for replies.
5. **Voice**: the same as replies. The mod has no text to speech today; when it has, these lines are
   spoken like any reply.

## Order

1. §1.1 to §1.2: what she eats on her own. Game tests: raw beef only, food 5: she does not eat; food 0:
   she eats it; bread and beef: bread.
2. §2 with the raw-food moment (§1.6): the server's moment, the client's line, the cooldown, told next
   time. Game test for the server side (the owner in earshot is told, nobody else); unit tests for the
   cooldown and the "told next time" queue.
3. §1.3 to §1.5: asked to eat (cooks for herself), food held out, eating together.

Each step is its own branch off main, installed for the owner to play before the next.

## As built (step 3, 2026-11-30)

Asked to eat (EAT, outside meal times; at a meal it is the meal, ADR 033 §2.7), in this order:

1. Food the player holds out: eaten if ready, or raw and she is starving; otherwise refused
   (`RAW_REFUSED`), and her reply says she would rather it were cooked.
2. Ready food on her: eaten.
3. Nothing ready on her: ready food fetched from the house (the kitchen first, ADR 025 as amended) and
   eaten beside the player. The owner chose this earlier ("she may fetch from the kitchen if her pack is
   empty").
4. Only raw food, on her or in the house: she cooks one portion for herself and eats it at the furnace.
   She cannot cook: she says why (no furnace, no fuel), and does not eat.
5. Starving, raw food on her is eaten as it is.

Her reply is told when she cooks or fetches for herself, so she does not only say she eats.

## Open questions

- Multiplayer: who besides her owner hears her speak up, and how (§2.1).

## Consequences

- She no longer eats raw meat for no reason, and says so when hunger makes her.
- A reply model call can now happen without the player typing: one per moment, for her owner, at most
  one a minute per NPC.
- The mechanism is there for later moments; each one is the owner's call.
