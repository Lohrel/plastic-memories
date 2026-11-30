# ADR 036: She eats like a person, and speaks up

- Status: Proposed (2026-11-30). The owner's answers are in §1 and §2; points marked *(proposed)* are
  details the owner has not chosen yet.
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
   and does not eat *(proposed)*. At food 0 she eats it raw.
4. **Food held out to her** that is raw: **she refuses unless starving** (food 0), and her reply says why
   (it is the player's turn, so it is an ordinary reply).
5. **Eating together**: her own portion is ready food, like yours (ADR 033 §2.5) *(proposed)*.
6. **Eating raw food, she speaks up** about it (§2), with no line from the player.

### 2. She speaks up

A general way for her to say something because of a moment, not a player's line. The first moment is
eating raw food (§1.6); others are added only when the owner asks.

1. **A moment** happens on the server (`she ate raw beef, starving`). The server tells every player
   **within earshot (32 blocks)**.
2. **Each of those players' game** asks the reply model for one short line from her, with the moment as
   the fact and no player line (ADR 031: she says it in her own words). It is shown like a reply, kept in
   that player's conversation with her and in the logs. Conversations are private to each player, so
   each one hears it in their own.
3. **At most once a minute** per NPC, in real time. A moment in that minute, or with a reply still
   pending, or with nobody in earshot, is **told next time** that player talks to her instead, if within
   10 minutes *(10 minutes proposed)*.
4. No provider set up: nothing is said, as for replies.
5. **Voice**: the same as replies. The mod has no text to speech today; when it has, these lines are
   spoken like any reply.

## Order

1. §1.1 to §1.2: what she eats on her own. Game tests: raw beef only, food 5: she does not eat; food 0:
   she eats it; bread and beef: bread.
2. §2 with the raw-food moment (§1.6): the server's moment, the client's line, the cooldown, told next
   time. Game test for the server side (who in earshot is told); unit tests for the cooldown and the
   "told next time" queue.
3. §1.3 to §1.5: asked to eat (cooks for herself), food held out, eating together.

Each step is its own branch off main, installed for the owner to play before the next.

## Open questions

- The *(proposed)* points: not eating when she cannot cook (§1.3), her portion when eating together
  (§1.5), the 10 minutes a missed moment is kept (§2.3).
- Where this goes among ADR 033 step 3 (meal times) and ADRs 034 and 035.

## Consequences

- She no longer eats raw meat for no reason, and says so when hunger makes her.
- A reply model call can now happen without the player typing: one per moment and player in earshot, at
  most one a minute per NPC.
- The mechanism is there for later moments; each one is the owner's call.
