# ADR 024: Gestures come from her reply; two decision stages, not three

- Status: Accepted (2026-09-25); built in steps, see the end. Section 1 amended by
  [ADR 028](028-the-llm-chooses-when-the-models-disagree.md) (2026-11-26): the gate stays. Sections 2 and 5
  and step 3 amended by [ADR 031](031-she-speaks-the-game-shows.md) (2026-11-29): her gesture is a tag
- Date: 2026-09-25
- Builds on: [ADR 002](002-client-private-chat.md), [ADR 011](011-conversation-pipeline.md),
  [ADR 014](014-outcome-first-cascade.md), [ADR 022](022-refusals-from-real-reasons.md),
  [ADR 023](023-who-acts.md)
- Supersedes: WAVE and BOW as skills (ADR 014's three stages were to go too; ADR 028 keeps them)

## Context

- **Body language is not asked for.** Nobody says "wave at me"; she waves because she is saying hello.
  Today a gesture plays only when a player's line is read as a request for it, so she greets without
  a wave, and "Love you! *kiss*" read as talk is lost entirely: nothing reads what she answered.
- **The gate adds nothing measurable.** On the play set (179 lines, laya-spike DATA.md) the shipped
  models score 169 with the gate and 169 without it (router, then skills). Without it two more
  requests come through ("you should eat too", "let's dance!"), which is the main error; two other
  lines are lost, one of them to SHOW_MOOD, which v15 retires. Wherever the gate and the router
  disagree the NPC does nothing, the wrong way for the commonest miss.
- **Memory.** The shipped models take 148 MB (gate 45, router 46, skills 57). A fourth model for
  gestures would take about 200 MB, too much for weaker computers.
- **One model can answer two questions.** Each call sends the text with a question and its options
  ("What is the player asking for?" and the skills). The same weights can learn a second question
  about a different text, with its own options; one question's options never appear in the other's.

## Decision

### 1. Two stages: router, then skills

The router chooses a group, TALKING (nothing asked) or BEYOND; the skills model chooses within the
group (two groups when the router is below 0.6), as now. The gate, its wording and its "second
opinion" are retired. The router's TALKING and BEYOND options keep the wording approved for v15.

> **Amended by ADR 028 (2026-11-26).** The gate stays. Where it and the router disagree, the reply
> LLM chooses instead of the engine doing nothing; at the same 26 escalations the play set read
> 173/179 with the gate and 170/179 with the best trigger two stages allow. The gate's wording is trained in v15 like the others.

### 2. The skills model also reads her reply for a gesture

> **Amended by ADR 031 (2026-11-29).** Her reply is only her spoken words, and she ends it with one tag from
> all thirty-three gestures (`{nod}`, `{hug}`), which the client takes out. No model reads her reply back.
> A tag that is a built skill starts it when she is free and willing (§4's checks still apply on the server).

```
player line -> router -> skills model -> server starts the skill -> reply written -> skills model -> gesture
               "What is the player asking for?"                                   "Which gesture does she make?"
```

After a reply is written, the client asks the same skills model, loaded once, a second question
about **her reply**: which gesture she makes, from the gesture list and "no gesture". It runs after
the text is shown, so it delays only the gesture, by a few tens of milliseconds.

"No gesture" covers every reply that names a gesture she does not make now: a refusal ("not in front
of everyone"), a wish, a memory ("last time you hugged me"), a gesture aimed at someone else ("*waves
at the merchant*"), the player's gesture described. These are the training data's hard cases, as the
player's own doings are for requests (ADR 023).

If the second question costs the first any accuracy on the play set, gestures get their own model
instead, and the memory saving is given up. Measured before shipping.

### 3. Gestures and requests

Thirty-three gestures in six families. Gestures a reader cannot tell apart from the text are one
(laugh or giggle, bow or curtsy).

| family | gestures | as a request |
| --- | --- | --- |
| greeting and respect | wave, bow or curtsy, salute, kneel, beckon, point at something | no |
| yes, no, unsure | nod, shake head, shrug, think (hand on chin), scratch head | no |
| joy and play | laugh, clap, jump, cheer, twirl, thumbs up, high five, wink | no |
| sad, tired, cross | sigh, yawn and stretch, cry, hide face, cross arms, hands on hips, stomp, facepalm | no |
| affection, with the player | hug, kiss, hold hands, pat the player's head | yes (hug, kiss, hold hands), unchanged |
| activity | dance, sing | yes, unchanged |

A gesture that is not a request is talk when the player asks for it: "wave at me" is nothing asked,
and she answers with a wave.

**Asked in two steps.** One question offers at most 15 options and "none" (the model's 16 slots) in
220 tokens; the whole list needs about 290. So the reply is asked first which family, then which
gesture within it, as a request is asked group then skill. Each family fits with room to spare.

WAVE and BOW are retired as skills (`SkillId.retired()`, as SHOW_MOOD) with v15, when her replies
are read: before that, "wave at me" would do nothing. PLAY becomes "play: dance, sing, a playful
shove".

**Gestures without an animation are added now.** Only wave, hug and kiss have animations; the rest
exist as `NpcGesture` values that play nothing yet, reported by name in chat under `/plasticmemories
debug` (`DeveloperMode`). They are there so the list is fixed before data is gathered and the model
trained; an animation is added to a gesture later without retraining.

### 4. The client decides, the server checks

Her reply stays on the client (ADR 002). The client sends only the gesture's name and the NPC; never
the reply. The server treats it as a hostile client's request:

- the NPC exists, is near the player, and was spoken to by that player in the last few seconds;
- rate-limited per player and NPC;
- a moment gesture only animates her; hug, kiss and hold hands start their tasks and pass
  `Willingness` (ADR 022) like any request, so a client cannot make her kiss someone she would not.

### 5. Her replies as training data, only when the player chooses

> **Amended by ADR 031 (2026-11-29).** No gesture between asterisks: she writes only her words, and the
> recording notes her tag's gesture as `gesture`.

Her reply rule lets her show a gesture or an expression, briefly between asterisks, and never an
action or a move: "*falls into step beside you*" after a refusal would be a promise she is not
keeping (ADR 014). It names no gesture list: the prompt carries no skill vocabulary (ADR 011).
In play her character card's own style won over that rule: told a task had failed, she wrote
"*reaching for a tin and placing it before you*". So a failure, a refusal and anything beyond her
now say to show at most a gesture, and her reply rule never to describe handing something over or a
task already done unless told it was done (2026-09-25).

Replies are never logged. `/plasticmemories record` turns on the player's own recording: from then
on, each exchange (the NPC's name, the player's line, her reply, what the models decided) is one
JSON line in an owner-only file under `config/plastic_memories/recordings/`, until it is turned off
or the game closes. It is for labelling in the training project; nothing is sent anywhere.

## Consequences

- One model fewer to train, ship and run; about 103 MB instead of 148.
- The skills model's data gains a second question: her replies, labelled with a gesture or none.
  Generated replies first; the player's exported sessions as they come, reviewed line by line and
  kept out of the play set's evaluation lines.
- v15's wording changes before training: WAVE and BOW out of PLAY; the gate's wording is no longer
  trained. CatalogueContractTest and the golden fixture follow the new catalogue.
- A kiss or hug missed on the player's line is caught when her reply describes it; the request
  models still matter for every task.
- Until the gesture model ships, "wave at me" makes her say she waves without waving. v15 ships the
  two together.

## Steps

1. Built: the reply rule for gestures between asterisks, and `/plasticmemories record`. Enough for
   the player to play and gather replies; no model reads them yet.
2. The gesture list in the mod (`NpcGesture`, in families), the server's gesture request and its
   checks, reachable from a command for testing.
3. v15: router and skills trained with the reply questions; the client asks them after each reply;
   WAVE and BOW retired. (The gate stays, per ADR 028.) Amended by ADR 031: no reply questions; her tag
   is her gesture.
