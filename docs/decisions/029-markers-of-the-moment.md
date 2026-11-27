# ADR 029: Each line carries the moment it was said

- Status: Accepted (2026-11-27): the design the owner set out ("a few markers with each message that cost a
  small number of tokens: game time, current weather, currently doing"), recorded here before it is built
- Date: 2026-11-27
- Builds on: [ADR 011](011-conversation-pipeline.md), [ADR 028](028-the-llm-chooses-when-the-models-disagree.md)

## Context

- **A model has no clock.** It knows only what is written in front of it. Her remembered turns are
  replayed with nothing about when they were said, so a request asked again two minutes later, or the next
  day, reads as the same request repeated at once: she hears insistence where there is none.
- **What she knows of the moment is thin.** The time of day and the weather reach the prompt only for a
  few skills (watching the sky); and what she is doing is never told for our own NPC: the state carries a
  `currentActivity`, filled for MCA's villagers, always empty for ours.
- **Small models follow short fixed markers** better than prose, and they cost little.

## Decision

### 1. A marker on the player's new line

```
[Day 12, 08:15 morning · Rain · She is: following you]
let's sit down
```

- **Game time:** the world's day and hour, with the part of the day (dawn, morning, midday, afternoon,
  evening, night).
- **Weather** where the player stands: clear, rain, snow, a thunderstorm.
- **What she is doing:** her running task in plain words ("following you", "chopping wood", "fishing"),
  or nothing at all when she is idle. The server reports it: the skill of the task it runs for her, told
  only to the player she runs it for; anyone else hears she is "busy with someone else's request", and
  nothing of what or for whom.

About 15 to 20 tokens.

### 2. A time-only marker on each remembered line

```
[Day 12, 08:10] fetch me 3 apples
[Day 12, 08:12] fetch me 3 apples
```

About 6 tokens a turn: two minutes apart is a second request, a day apart reads as a day apart.

### 3. Stored apart from the words

Each remembered turn keeps the world's day time (for its stamp), the world's tick count (for time away)
and the real time it was said, as **optional fields** of her memory file: no version change; a turn saved
before has no marker. The words stay as they were said.

### 4. Time away

The world's ticks stop when a single-player game is closed, so half an hour or more of real time in which
the world moved less than half as much is said once, on the new line: "You were away for a while", "for
many hours", "for days". Its tick count, not its clock: a world may stop its daylight cycle or set the
time back, and a slow server runs its ticks late without anyone leaving.

### 5. Notes, not speech

The system prompt says that text in square brackets is a note to her, not something said, and never to
be written; the reply cleaner removes any bracketed marker a model copies anyway. The rules' reminder
(post-history instructions) already uses the same brackets.

### 6. The same moments for the LLM step

ADR 028's choice call shows her recent turns and the new line with their time stamps, so a fresh request
is not taken for a repeat there either. Its system prompt, measured on the play set, does not change.

### Not in this decision

How she feels (tired, hungry) as a marker: offered, not chosen; her refusals already carry it.

## Consequences

- Repeated requests read as moments apart; "this morning", "yesterday" become things she can say.
- About 15 to 20 tokens on the new line and 6 on each remembered one.
- The decision models are untouched: they read the player's words alone. The rules that set her tone
  now see her busy while she works, as they always did for MCA's villagers: with a player she dislikes,
  a little curter mid-task.
- Her activity in the state is now real for our NPC; a daily routine later fills the same marker.

## Steps

1. The server reports her running task as her activity.
2. Turns remember when they were said (optional fields; old memories load unchanged).
3. The markers in her prompt, the note rule, the reply cleaner; the time-away note.
4. The same time markers in the LLM step's context.
