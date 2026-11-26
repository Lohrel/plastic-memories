# ADR 028: When the decision models disagree, the reply LLM chooses

- Status: Accepted (2026-11-26), with option A (the gate stays, as the trigger)
- Date: 2026-11-26
- Builds on: [ADR 010](010-decision-engine.md), [ADR 011](011-conversation-pipeline.md),
  [ADR 014](014-outcome-first-cascade.md), [ADR 024](024-gestures-from-her-reply.md)
- Amends: [ADR 024](024-gestures-from-her-reply.md) section 1 and step 3: the gate stays, as the trigger

## Context

Measured on the play set (179 scored lines) with the shipped v14 models (gate coarse-v7, router
route-v4, skills clean-56m-v14: 169/179 = 0.944), with Laya 0.5.5. Scripts and numbers are in the
training project, `benchmarks/abstain-and-llm-escalation.md`.

- **The misses are mostly missed requests.** Of the 10 wrong lines, 7 are requests answered with
  nothing ("let's dance my friend!", "You should eat too", "Love you! *kiss*", "...follow me", two
  SIT lines, "I need to cross the lake"). Only 3 are wrong actions.
- **Confidence does not find them.** All three models are over-confident. Fitted on 3,000 held-out
  generated lines, their temperatures are 3.15 (gate), 3.14 (router) and 4.89 (skills, near Laya's
  cap of 5). Abstain thresholds fitted there for 5% error act on only 83 of 179 play lines, at 0.940.
  The least confident 10% of play lines hold 4 of the 10 errors. Laya's new abstain, conformal sets
  and `unbound` need its vega engine, a frozen LLM of 0.8B or more per decision: not for the mod.
- **Disagreement does find them.** When the gate sees a request and the router sees talk, or the
  reverse, the engine today does nothing (the "second opinion"). That happens on 26 of 179 play
  lines, and 5 of the 10 errors are among them.
- **The reply LLM reads those lines well, but over-acts on its own.** DeepSeek V4.1 Flash, given
  the line alone, the 47 skills, "nothing" and "beyond her", and the labelling rules, scores
  165/179 = 0.922: it turns hints and scenes into tasks ("this fish sucks, I can't eat that" ->
  COOK). It is a good second opinion, not a replacement.
- AGENTS.md already allows this: the LLM may select only registered skills with bounded arguments,
  its output is hostile input, and anything malformed becomes `NONE`.

## Decision

### 1. Escalate only when the models disagree

When the decision models disagree about whether anything is asked of her, the client asks the reply
LLM which skill, before anything is sent to the server. When they agree, nothing changes and no
extra call is made.

### 2. The choice call

- The same provider and model as her reply, in a call of its own, before the reply call.
- Its own short prompt: the labelling rules, every skill in the catalogue (built or not) with its
  description, `NONE` and `BEYOND`, and the conversation's recent turns, as the reply call has them.
- Answer: JSON `{"skill": "<ID>"}`, temperature 0, a few tokens, a short timeout.

### 3. Validated, and failing closed

- An ID not in the catalogue, malformed output, a timeout, a provider error or no provider: the
  models' own answer stands, which is today's behaviour (nothing, with the "not sure, ask what they
  mean" direction when a skill was close).
- A valid choice goes the way a model's choice goes: willingness and refusals (ADR 022), the server
  answering first (ADR 014), the server's own checks. Arguments (item, count) are read by the rules
  as now (ADR 025, ADR 026); the LLM chooses only the skill.

### 4. Privacy

Nothing new leaves the computer: the line and the recent turns already go to this provider for her
reply. The choice is never logged. A recording (`/plasticmemories record`, ADR 024) notes that the
line was escalated and what was chosen, so escalated lines can be reviewed as training data.

### 5. The trigger: the owner's choice

| | A. Keep the gate as the trigger | B. Two stages, as ADR 024 says |
|---|---|---|
| Trigger | gate and router disagree | router and skills disagree, or the least sure stage is below a threshold |
| Escalated play lines | 26 of 179 (15%) | 26 for 0.950; 44 (25%) for 0.966 |
| Play set | **0.966** (fixed 5, broke 1) | 0.950 (fixed 3, broke 2); 0.966 (fixed 7, broke 3) |
| Cost | the gate stays: 45 MB, and v15 trains its wording | more extra calls; more wrong actions |

Option B's thresholds were picked on the play set, so its numbers are optimistic; a real threshold
would be fitted on held-out lines. Option A amends ADR 024: the gate stops being retired in v15 and
becomes the escalation trigger: at the same 26 escalations the play set reads 173/179 with it and
170/179 without it. (Without the gate, "...follow me" and "you should eat too" are already right: it
is the gate that hears them as talk, and the LLM that puts them right in option A. The two-stage
pipeline has other misses, which its disagreement trigger mostly does not reach.)

**Chosen by the owner: A** (2026-11-26), for v14 and v15; revisited when the v15 router is measured.

### 6. Latency

On an escalated line she waits for the choice before her reply starts: median 1.6 s, 90th
percentile 2.4 s with DeepSeek V4.1 Flash on NanoGPT (about 970 prompt tokens, mostly cacheable).
With option A that is 15% of real play lines and 3% of generated ones; the hard lines are the real ones.

## Consequences

- The commonest miss, a request read as talk, is answered by a model that reads it, on the lines
  where our models disagree.
- A new kind of error: the LLM acting on talk (option A broke one of Zeh's lines, "this fish
  sucks, I can't eat that" -> COOK). The trigger bounds it to disagreement lines; the server's
  checks still apply.
- Escalated lines cost a second call and a second or two.
- Without a provider, or when it fails, she behaves as today.
- Escalated lines and the LLM's choices are labelled candidates for the decision models' data,
  reviewed by the owner like any other line; never copied into the play set's training seeds.
- The play set is scored with and without the LLM step from now on; the escalation benchmark joins
  the training project's measuring how-to.

## Measured (2026-11-26)

Play set (main labels), DeepSeek V4.1 Flash given the line alone, no conversation:

| pipeline | escalated | score | fixed | broke |
|---|---|---|---|---|
| v14 today (gate, router, skills) | 0 | 169/179 = 0.944 | | |
| DeepSeek on every line | 179 | 165/179 = 0.922 | 8 | 12 |
| A: gate and router disagree | 26 | 173/179 = 0.966 | 5 | 1 |
| A, wider (also the least sure 10%) | 32 | 173/179 = 0.966 | 5 | 1 |
| B: router and skills disagree | 26 | 170/179 = 0.950 | 3 | 2 |
| B, also the least sure 20% | 44 | 173/179 = 0.966 | 7 | 3 |

With the v15 labels (two wood lines relabelled) every row is one lower, the same gains.

## Steps

1. The choice call and its validation on the client: prompt, parsing, failing closed, timeout,
   with unit tests. Reachable only from the escalation path.
2. The engine reports disagreement instead of answering `NONE`; the orchestrator makes the choice
   call, then continues as now. Recordings note escalations.
3. Play, record, and measure the play set with the conversation included; the prompt changes only
   with lines that are not in the play set.
4. With v15: confirm the trigger (A or B) on the v15 models before the gate's fate in ADR 024
   step 3 is settled.
