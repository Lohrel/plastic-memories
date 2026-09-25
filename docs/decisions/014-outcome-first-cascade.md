# ADR 014: The world answers before the NPC speaks, and decisions narrow in stages

- Status: Accepted (sections 1 and 2, both built); Proposed (sections 3 and 4). Order revised by ADR 015.
- Date: 2026-09-23
- Builds on: [ADR 010](010-decision-engine.md) (the decision engine), [ADR 011](011-conversation-pipeline.md) (events and dialogue), [ADR 003](003-server-authoritative-skills.md) (server-authoritative skills)

## Context

The first multiplayer playtest (two players, one on Windows, 27 lines with developer messages on)
sorted the NPC's failures by cause. Misreadings by the model were the smallest group:

| Cause | Lines | Example |
| --- | --- | --- |
| The world said no after the NPC had agreed | 5 | "now I need some wood" → "Alright, I'm headin' out" → no tree in range |
| The rules engine said "not now" while the reading was right | 4 | "follow me" read as FOLLOW, refused by chance, yet the reply said "I'm comin'" |
| The model misread | 3 | "kill him" read as CHOP: he refused to kill anyone, then walked off to cut wood |
| The line only means something after the previous turn | 3 | "but im hungry now", "here I found a tree" |
| Asked for something no skill covers | 3 | "grab the gear in this chest", "go after him" |

Two structural causes are behind most of these:

1. **The words are written before the world has answered.** The client decides, the language model
   writes "I'm on my way", and only then does the server look for a tree. Only food is checked in
   advance, because the client happens to know what is in the NPC's reach.
2. **Every request is pushed onto the nearest skill.** The skill model always picks one of the
   options in front of it, so a request that nothing covers lands on whichever skill looks closest.
   Every new skill adds another place for such a request to land, which is the "hallucination" that
   worsens as the list grows.

Choosing among many options at once is its own problem. Adding a first stage that picks a category
took real-line accuracy from 0.85 to 0.93, mostly by never offering the skill that steals the answer.
Twenty-one skills today, and more planned, will outgrow four categories.

## Decision

### 1. The server answers first; the language model is told the outcome

For a request the NPC agrees to, the order becomes:

1. The client decides: category, skill, and whether she agrees.
2. The client sends the skill request and **waits for the server's first answer**, with a timeout of
   about one second. The answer is `STARTED`, an immediate success, or the reason the skill cannot
   start (`NO_TARGET`, `OUT_OF_RANGE`, `RELATIONSHIP_TOO_LOW`, `NPC_BUSY`, and the rest of
   `SkillResultCode`).
3. The direction states that answer as fact, and the language model writes the reply from it:
   - `STARTED`: "You have set off to cut wood."
   - a failure: "You went to cut wood, but there is no tree near enough. Say so."
   - an immediate success: "You have handed over the cake."
   - no answer in time: "You are about to …", which promises nothing.

The round trip costs a few ticks against a reply that takes seconds, and it removes the largest
failure group entirely. It is the `SkillStarted` event of ADR 011, now placed before the reply rather
than after it.

To make the first answer as complete as possible, **cheap checks move into each task's start**: is
there anything raw, any fuel, a furnace; is there open water; is there a tree. Today some of these run
seconds into the task (`NOTHING_TO_COOK` arrived seven seconds after COOK started in the playtest).

Failures that can only happen later, such as a path blocked halfway, are written into the NPC's
memory for the next turn ("you could not reach the furnace"). A short spoken reaction to them, rate
limited like the danger reaction, is optional and follows ADR 011's chatter setting.

**As built (2026-09-24).** The reply waits up to two seconds for the server's first answer, matched
by NPC and request id (`PendingNpcRequests.SKILL_RESULTS`), and the direction is written from it:
started, done, failed with a reason in her voice (`SkillOutcomes`), or no answer, which claims
nothing. Pure conversation does not wait. COOK now checks for raw food and fuel before it starts. A
later result for a task asked for in conversation (done, or failed halfway) is kept per NPC
(`SkillAftermath`) and opens the next turn's direction ("Since you last spoke, ..."), told once; the
spoken reaction at the moment it happens is not built.

### 2. Decisions narrow in three stages

Each stage chooses among at most six options, including "none of these":

| Stage 1 | Stage 2 | Stage 3 |
| --- | --- | --- |
| Work | Food | `COOK`, `GIVE_FOOD`, `SHARE_MEAL` |
| | Gathering | `CHOP`, `FISH`; later `HARVEST`, `HUNT`, `PROSPECT` |
| | Items | later `GIVE_ITEM`, `TRADE` |
| Company | Going places | `FOLLOW`, `WAIT`, `STOP`, `SHOW_ME`; later `GO_HOME` |
| | Attention | `FACE_PLAYER`, `LOOK_THERE` |
| | Resting | `SIT`, `WATCH_SKY`, `BATH` |
| Affection | Touch | `HUG`, `KISS`, `PET_ANIMAL` |
| | Play | `DANCE`, `WAVE`, `PUNCH_PLAYER` |
| | Feelings | `SHOW_MOOD` |
| Talking | | nothing is asked for |
| **Beyond her** | | a request, but for something no skill covers |

- **"Beyond her" is the way out.** A request for something the NPC cannot do (attack someone, build,
  craft, carry an item somewhere) stops at stage 1 instead of sliding down to the nearest skill. It
  is trained on our own examples, including the playtest's. An earlier attempt borrowed MASSIVE's
  commands for this and taught the model that anything about food was somebody else's errand, which
  is why it is our own data this time.
- **Uncertainty widens rather than guesses.** When stage 2 is not sure between two groups, stage 3
  is offered both groups' skills instead of betting on one.
- **Cost.** Stage 2 is one more six-layer model, about 44 MB and about 20 ms, beside the existing
  category model. The tokenizer is shared. Total decision time goes from about 45 ms to about 65 ms.
- **Acceptance.** Errors multiply across stages: three stages at 0.95 make 0.86. The cascade ships
  only if it beats the two-stage pipeline (0.910 on the play set as of v9 + category v4), measured on
  the play set with the second player's lines added as their own column.

**As shipped (2026-09-24, v12 models).** Measured on the play set (146 lines, both players), the
straight three-stage cascade read 0.925 and a router straight to the group 0.918; each was best at a
different step. The mod runs the two combined: the category model decides whether anything is asked
for (talk, beyond her, or a category), then the router, which chooses among all twelve groups plus
talk and beyond her, picks the group; if the router too reads talk or beyond her, nothing is done.
The skill model then chooses among that group's skills (two groups' when the router is below 0.6).
Python measured 0.938; the mod itself, with its rule that an unsure skill reading means nothing,
reads 0.952 (talk 0.962, requests 0.938). The groups now hold all 47 catalogued skills, built or
not (see taxonomy.py in the training project; CatalogueContractTest keeps the wording in step). Cost:
three models of about 45 MB each and one shared tokenizer.

**Updated (2026-09-25).** Retrained on 20 or more lines per skill written in the player's own style
(the training project's RESULTS.md has every measurement). Shipped: gate v7 (unchanged), router v4,
skills v14. On the play set, now 179 lines, Python reads 0.944 against 0.899 before, and the mod
0.950 against 0.911. ADR 023 then rewords the options to say who acts, retires SHOW_MOOD and folds
SHARE_MEAL into EAT.

### 3. Skills take bounded arguments (proposed)

"Pick 32 blocks of wood into the chest back home" is one skill with three arguments:
`CHOP(amount: 32, kind: wood, deliver to: chest at home)`.

- **Each skill declares its arguments, and every argument is bounded:** amounts from 1 to 64 or "as
  much as you can carry"; everything else from a fixed list (for delivery: *to me*, *chest at home*,
  *nearest chest*, *keep it*). Never free text, never coordinates: the rule `SHOW_ME`'s place already
  follows.
- **The decision model fills them in** with more typed questions after the skill is chosen, one
  pass each (about 20 ms), only for skills that have arguments. Numbers written as digits are parsed
  by code, which works in every language; words ("a stack", "a few", "trinta e dois") are a choice
  among a few amounts.
- **The server makes them real and says what it will actually do**, through the first answer of
  section 1: an amount capped to what is sensible ("I'll make trips"), a delivery target resolved
  with the requesting player's own permission to open it, or the reason it cannot be ("there is no
  chest at my house").
- **Long tasks report progress into memory**, so "how is the wood going?" gets a true answer.

### 4. Chains of steps (proposed)

"Chop wood, cook the meat, then put everything in the chest" is a list of the steps above, run by the
server one after another. Each step is validated as if it had just been asked for, and a step that
cannot happen stops the chain and says why. Chains come after arguments and depend on them.

## Order of work

Reordered the same day (see [ADR 015](015-own-npc-entity.md)): the decision model has to work with a
large catalogue before more skills are built on a new entity, so the cascade comes first.

1. The skill catalogue: every skill the NPC should one day understand, grouped for the cascade,
   implemented or not. A recognised request for a skill that does not exist yet is answered in
   character as beyond her for now, which the direction already supports.
2. The three-stage cascade with "beyond her", trained on that catalogue and measured against the play
   set.
3. Arguments for the skills that need them: which item, which food, which animal, where.
4. The server answers first (section 1). Independent of the model, and still the fix for the
   largest failure group.
5. Chains.

## Open questions

- **Agreement.** The rules engine draws compliance at random from weights, so the same request can
  be accepted or refused, and the language model sometimes writes "I'm coming" over a refusal.
  Making it follow from the NPC's state in a way a player can learn, and wording refusals so they
  cannot be read as agreement, is likely but not yet decided.
- **"Not now."** ADR 011's queued `DELAY` is not built. Until it is, a delay must be worded as "not
  now", never as a promise the NPC will not keep.
- **Conversation context** (decided 2026-09-24). The first stage, which decides whether anything is
  asked at all, will read the NPC's last reply (its end, where offers usually are) beside the
  player's line: "yes please" after "want me to make tea?" is a request, "no thanks" is not. Trained
  on pairs from real logs as the ruler, plus written offer/acceptance/refusal pairs and unrelated
  pairs so it never just copies her offer. Done after the 30%-more-data retrain, so each change is
  measured on its own. The later stages keep reading the current line only.
- **MCA's own behaviour.** MCA's follow command and canned lines run beside ours on the same
  villager. Whether to suppress them while a private conversation is active depends on how much of
  MCA the mod keeps (ADR 001).

## Consequences

- What an NPC says can no longer contradict what the world allowed at the start of a task.
- The server's first answer becomes part of the conversation, so result codes need wording for the
  direction as well as for the chat, kept in one place.
- A reply now waits for one extra round trip; in exchange the server answers within the tick it
  receives the request, and slow checks belong in the task, not in its start.
- New skills are added to a group of at most five, and the model never has to choose among all of
  them at once. A request nothing covers has somewhere to go.
- Each stage and each argument is another trained question, measured against real lines before it
  ships. The play set, now two players, is what decides.
