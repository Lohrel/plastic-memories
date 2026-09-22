# ADR 010: A decision engine decides, the LLM only speaks

- Status: Accepted
- Date: 2026-09-22

## Context

Today the dialogue model must end every reply with `SKILL: NONE` or `SKILL: COOK`. That asks one model to act and to speak at the same time. Small models handle it badly: the more protocol we add to the prompt, the more they drift, invent skills, or lose the format. Every new skill makes this worse, and the mod is meant to run well on small local models.

Whether a character *agrees* is also not a language problem. It follows from state we already have: how much they like the player, their mood, how tired they are, what they are already doing, and the time of day.

Systems for exactly this exist and share one contract: give them a **state** and a map of **typed questions**, and they return typed answers with calibrated probabilities. [Jev](https://docs.litellm.ai/docs/pass_through/typesafe) is a hosted model of this kind (`POST /v1/systemone`, $0.042 per million input tokens, 70–500 ms). [Laya](https://github.com/NandhaKishorM/laya) is an Apache-2.0 Python library of 322–421M-parameter encoders answering the same shape in ~33 ms on a GPU and 193–464 ms on a CPU.

## Decision

A `DecisionEngine` decides what an NPC does. The LLM only writes dialogue.

Every turn asks **two questions in one call**:

| Question | Type | Answers |
| --- | --- | --- |
| `compliance` | choice | `OBEY`, `REFUSE`, `DELAY`, `IGNORE` |
| `intent` | choice | the skills the server currently implements, plus `NONE` |

Each answer carries a probability per option and a confidence, so a near-tie can be treated as uncertainty rather than a decision.

The outcome reaches the prompt as one plain sentence, never as a protocol instruction:

- `OBEY` — the skill is requested and the NPC is told they agreed.
- `REFUSE` — the NPC is told they are unwilling, and why, and refuses in their own words.
- `DELAY` — the NPC agrees but not now (busy, tired, nightfall), and says so.
- `IGNORE` — no provider call at all. The chat shows that the NPC ignored the player. This costs nothing, which matters when a player pesters an NPC who dislikes them.

`SKILL:` disappears from the prompt and the parser becomes dialogue-only.

### Backends

`DecisionEngine` has three planned implementations. The state and questions are identical for all of them, so they are swappable:

1. **`WeightedDecisionEngine` (default, shipped).** Java, in-process, free, offline, instant. Scores each outcome from the NPC's state with tunable weights, turns the scores into a probability distribution, and samples from it, so the same situation does not always give the same answer.
2. **Jev (opt-in).** A small HTTP client for `POST /v1/systemone`. Needs its own endpoint and key, and it is a **different vendor** from the player's dialogue provider unless routed through a gateway that offers both. The setting must say so.
3. **A local model, later.** Laya as it stands needs Python, PyTorch and a ~1 GB install, which is not acceptable for a mod that ships as a JAR. If we want learned decisions offline, the route is an ONNX export run in-process through the JVM. Not now.

### The state is ours, not MCA's

Decisions read a project-owned `NpcState`: profession, relationship, mood, energy, current activity and traits. The MCA adapter fills it in today; a native NPC will fill it in later, and nothing else changes. Energy has no MCA equivalent and is ours from the start.

### Boundaries

- The decision engine **proposes**. The server still validates every skill request exactly as it does now: sender, NPC identity, distance, permission, cooldown, inventory. A client that lies about a decision gains nothing.
- Decisions run client-side, next to the private conversation, so no dialogue reaches the server.
- Fail closed: an error, or confidence below the threshold, means `NONE` and no skill.

## Consequences

- Prompts get shorter and small models get easier, which is the point.
- Adding a skill means adding it to the catalogue and implementing its task. The prompt does not change.
- Refusals become part of the roleplay instead of a mod message.
- `ModelReplyParser` and the `SKILL:` protocol are removed once the engine drives COOK end to end. This is a protocol change and needs its own version bump.
- The weights need tuning in play. They are data, not logic, so they can be moved to config later.
