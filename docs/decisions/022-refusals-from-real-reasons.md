# ADR 022: She refuses only for a reason, and the player's next request comes first

- Status: Accepted
- Date: 2026-09-24
- Builds on: [ADR 010](010-decision-engine.md), [ADR 011](011-conversation-pipeline.md), [ADR 014](014-outcome-first-cascade.md)
- Supersedes: the weighted compliance draw of ADR 010, and ADR 011's "later" as an outcome

## Context

A full scan of how skill requests are handled, set against the 2026-09-24 playtest, found the pieces
working against each other. Each one was careful on its own; together they swallowed requests:

1. **Work blocked the player who asked for it.** While an NPC chopped for a player, anything else that
   player asked (except stop, wait or a glance) was refused as busy. A chop walking towards a tree it
   could not reach held her for minutes; "follow me" was refused twice, and the dialogue model dressed
   the refusal up as "the path folds up behind you".
2. **Agreement was a dice roll keyed to English trigger phrases.** The model read what was asked, but
   whether she agreed was drawn by the rules engine for whatever its phrase matcher found. Direct
   requests ("follow me", "chop wood") were rolled, other wordings and other languages never were. A
   close friend put off chopping at night one time in seven, and a "later" was never followed up.
3. **The client refused food skills while she was following.** A pre-check from before the server
   answered first (ADR 014) counted any task, company included, as busy.
4. **An unsure reading was told as "nothing was asked"**, which left the dialogue model explaining a
   plain request away.
5. **"Beyond her" was lost** on its way to the reply and told as small talk, so she could promise it.
6. **Skills the relationship does not allow were hidden from the model**, so "kiss me" from someone she
   is not close to was read as a hug, or as nothing, and never refused as a kiss.

## Decision

- **Willingness is a rule, not a draw.** Whether she goes along with what the model read follows from
  her state, for reasons she could name (`Willingness`): the relationship does not allow that skill;
  she dislikes the player (below -50); heavy work (effort 0.5 and up) while in a foul mood or worn
  out. At -80 or below she ignores the player. "Stop" is always obeyed. Nothing is put off: there is no
  "later" until something exists that comes back to it. Same request, same state, same answer.
- **The player's next request comes first.** Whatever an NPC is doing for a player, company or work,
  gives way to that player's next request: the new task starts, and the old one is dropped only if it
  did, quietly (what it carried stays with her, her hand is emptied). Said in passing ("how are
  you?", a wave), a request only turns her head and she carries on. Tasks for someone else are still
  refused as busy; stop, wait and glances are unchanged.
- **The server answers; the client does not guess.** The client's food pre-check is gone: fetching food
  now looks in the chests she may open before it starts, so the server's first answer (ADR 014) says
  whether there is any.
- **News follows what happened.** A new request supersedes the news of earlier ones only once it has
  started; one that could not start leaves the work before it running, and its ending still news.
- **The reply is told what was read.** Unsure: "the player may be asking you to ...; ask what they mean
  or offer, do not say you are doing it", only for a built skill she would agree to. Beyond her: "say so plainly, do not pretend". Refused: the
  reasons from `Willingness`, and only those.
- **Every request is read for what it is.** Relationship-gated skills are offered to the model; the
  relationship then refuses them (and the server still checks, `RELATIONSHIP_TOO_LOW`).

Developer messages show the reading and the answer on every turn, with a refusal's reasons.

## Consequences

- Randomness returns, if at all, with needs and mood (ADR 016), as reasons rather than dice. `DELAY` is
  gone from the code; it comes back only with something that keeps the promise.
- A quick request (a hug) during work ends the work; resuming it afterwards would need task phases
  (ADR 021, step 2).
- The server still computes the food hint in its state answer (protocol 13); no client reads it now.
  It goes, with its container scan, at the next protocol change.
- Measured on the play set (160 lines): the mod reads 0.944 (talk 0.962, requests 0.923).
