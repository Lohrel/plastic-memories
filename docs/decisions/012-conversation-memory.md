# ADR 012: Keep everything, send a little

- Status: Accepted
- Date: 2026-09-22
- Replaces: the fixed 12-turn memory from [ADR 002](002-client-private-chat.md)

## Context

Memory today is the last 12 turns. Anything older is gone, so an NPC cannot remember the player's
name a week later, or that they once gave her an axe. The goal is a conversation that never forgets.

"Remember everything" cannot mean "send everything": context costs the player money on every message
and small models lose the thread as the prompt grows. So the question is not what to keep, but what
to send.

## Decision

**Keep the whole history on disk. Choose carefully what enters each prompt.**

### The log

Every line is appended to a per world, player and NPC log and never deleted. Each entry carries the
event that produced it (ADR 011), which is how we know later what kind of line it was. Nothing is
guessed after the fact:

| Tag | Written when |
| --- | --- |
| `PLAYER` | the player typed it |
| `NPC_REPLY` | an answer to the player |
| `NPC_CHATTER` | unprompted talk during a task |
| `TASK_RESULT` | the line for a finished or failed skill |

### What a prompt gets

1. **Persona, card and profile**, as now.
2. **Facts**: a short distilled list, always included. *"The player is called Pedro. He gave me an
   iron axe. We agreed I would chop wood at dawn."* This is the part that makes an NPC feel like it
   knows you, and it is the cheapest part.
3. **Summary**: a rolling summary of older history. When summaries pile up they are summarised
   again, so the cost stays bounded however long the conversation runs.
4. **Recent**: the last dozen or so turns, verbatim.
5. **Recalled**: a few older entries that match what was just said.

### Who writes the summaries

The player's own configured provider, batched: one small request per block of roughly thirty turns,
not one per message, done after a reply rather than in front of the player. Extraction of facts
rides along with it. Both can be turned off.

### Recall

Semantic search, so that "do you remember my brother?" finds a conversation about family, in any
language. The bundled decision model is already trained to match sentences to descriptions across
languages, so it is measured first as the embedding source; a separate small embedding model is
added only if that measurement says it is needed.

Embeddings of past entries are computed once, when written, and stored beside the log.

### The player can see and edit the facts

Auto-extracted facts appear in a screen where they can be corrected, deleted or added by hand.
A memory that cannot be inspected is a memory that quietly gets things wrong and cannot be fixed.
Player-written facts are never overwritten by extraction.

### Privacy

Unchanged: logs, summaries, facts and embeddings are client-only, per world, player and NPC, and
never enter a packet, a save, or a log on the server. Summarising sends conversation text to the
player's own provider, which is where the conversation already goes.

## Consequences

- Chatter no longer has to be thrown away to protect the context: it is stored, tagged, and simply
  not prioritised for the prompt.
- Storage grows without limit. Logs are per conversation, plain text, and rotate by size; a player
  can delete one by deleting the conversation.
- Summarising and extraction cost tokens, so both are batched, optional, and visible in the client's
  settings.
- Memory quality becomes measurable: does the NPC recall the right thing when asked? That deserves
  its own fixtures, like the lorebook contract tests.
