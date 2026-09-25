# ADR 011: One event pipeline for decisions, dialogue and tasks

- Status: Accepted; "later" as an outcome superseded by [ADR 022](022-refusals-from-real-reasons.md)
- Date: 2026-09-22
- Builds on: [ADR 010](010-decision-engine.md) (the decision engine), [ADR 004](004-client-chat-command.md) (private chat)

## Context

ADR 010 established that a decision engine decides and the language model only speaks. That covers a
player asking for something, but not the rest of a conversation's life: a task that takes two
minutes, the NPC commenting while working, the moment the wood is finally handed over, or a refusal
that means "not now" rather than "no".

Without a shared structure each of those becomes its own special case, and each one risks leaking
private text to the server or spending the player's money without them noticing.

## Decision

Everything is an **event on the client**. An event may produce a decision, a line of dialogue, both,
or nothing.

| Event | Source | What happens |
| --- | --- | --- |
| `PlayerSpoke` | the player types | decide, then usually speak |
| `SkillStarted` | server accepted the request | speak: the NPC agrees and sets off |
| `SkillProgress` | server, at phase changes and on a heartbeat | maybe speak, rate-limited |
| `SkillFinished` | server result code | speak: hand over, or explain the failure |
| `NpcFreed` | server, when a queued request can start | speak: "I'm free now, I'll get that wood" |

A later group chat adds `OtherNpcSpoke` to the same list rather than a second system.

### One decision call, three questions

For `PlayerSpoke` the engine is asked three typed questions in a single call (about 40 ms with the
bundled model):

- `compliance`: `OBEY`, `REFUSE`, `DELAY`, `IGNORE`
- `intent`: which skill, from the ones the server implements
- `tone`: `warm`, `neutral`, `curt`, `hostile`

`tone` is what makes a refusal from a friend read differently from a refusal from someone who
dislikes the player, without the language model deciding anything.

### The model is told, never asked

The decision reaches the prompt as one plain sentence, for example *"You agree, and set off to chop
wood. Answer curtly: you are tired and it is nearly dark."* There is no protocol, no JSON, no skill
vocabulary in the prompt. That is what keeps small models reliable.

`IGNORE` makes no provider call at all: the chat shows that the NPC ignored the player. It costs
nothing, which matters when someone pesters an NPC who dislikes them.

### Talking during a task

Progress events carry only the phase and how long it has been running. For each one the engine is
asked a probability question ("would she say something now?"), weighed against a chatter budget.

Chatter is a client setting, **Off / Rare / Normal / Chatty**, because every line is a paid request
on the player's own key. Rare is one line per minute and at most two per task.

### "I'll do it later" actually happens

`DELAY` queues the request on the server: one pending request per NPC, with the requesting player,
the skill, and an expiry. When the NPC finishes what it was doing, the server validates the request
again from scratch (distance, permission, cooldown, inventory, as if it had just arrived) and starts
it, then tells the client, which produces a line. The queue is dropped when it expires, when the
player leaves, or when either party moves too far apart.

A queued request is a promise, not an authorisation: nothing skips validation because it was queued.

### What crosses the network

Unchanged in principle from ADR 002 and ADR 004. To the server: `(npcId, requestId, skillId)`. To
the client: the NPC's sanitised state, task progress, and result codes. No dialogue in either
direction, and the decision runs on the client because the message it reads is private.

New packets mean a protocol version bump.

## Consequences

- Adding a skill or an event type does not touch the prompt.
- Group chat becomes another event type rather than a parallel implementation.
- The server gains a small amount of per-NPC state (one queued request) and a progress packet.
- Idle chatter costs money, so its default must stay conservative and the setting obvious.
- Every generated line is stored with the event that caused it, which is what makes the memory
  policy in [ADR 012](012-conversation-memory.md) possible.
