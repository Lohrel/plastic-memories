# ADR 031: She speaks, the game shows

- Status: Accepted (2026-11-29): the owner's call ("the NPC's reply as if narrating what they are doing, and
  we need to work on this to fix the hallucinations"), gestures as one tag (option A), no safety net
- Date: 2026-11-29
- Builds on: [ADR 011](011-conversation-pipeline.md), [ADR 014](014-outcome-first-cascade.md),
  [ADR 024](024-gestures-from-her-reply.md), [ADR 029](029-markers-of-the-moment.md)
- Amends: ADR 024 §2, §5 and step 3 (her gesture is her tag, not read back by a model)

## Context

- **Her replies were half narration.** In the owner's session of 2026-11-28 (b65, Shinobu, 35 replies),
  every reply had narration between asterisks, and it was 51% of all reply text. The narration is where
  she invented what had not happened: "*I step over and peer into the kitchen*" (she never moved), "*I lead
  the way to the kitchen and crouch by the hearth*" (the EAT had just failed, she stayed put), "*I turn the
  mutton in the pan*". The spoken parts alone read well.
- **The rules already said "at most a brief gesture, never an action".** Four things beat them:
  1. The card's first message, a 2,178-character narrated SillyTavern opening scene (a Demon Slayer
     one), sat in the system prompt as "First message": the strongest example of how to write.
  2. Her past replies went back unchanged, so each narrated reply taught the next one.
  3. The rules invited "a gesture between asterisks", and the card was labelled "roleplay facts" and
     "narrative"; a gesture grew into a paragraph.
  4. The provider (DeepSeek V4.1 Flash) follows the conversation's style over the system rules. The same
     thing made her say "there's no coal" while she was cooking: her earlier reply had said so.
- **What she does is already shown.** She walks, cooks, bathes and hugs in the game. Described as
  well, it is at best repeated and at worst false. Spoken words are also what text to speech needs.

## Decision

### 1. Her reply is the words she says out loud

The rules say to write only the words she says, in one short turn: the game shows what she does, so no
actions, movements, looks or surroundings, and no asterisks. Told as what to write, not only what not to.
The decision directions no longer mention asterisks.

### 2. Her gesture is one tag at the end of her words

If a gesture goes with her words she ends with exactly one tag from a fixed list, such as `{nod}`; none
otherwise. The list is ADR 024's four moment families (27 gestures: greeting and respect; yes, no, unsure;
joy and play; sad, tired, cross), `MomentGesture`. Affection (hug, kiss, hold hands, pat) and activities
(dance, sing) are not offered: they start tasks, and only the player's line, read by the decision models,
starts a task (ADR 011).

The client takes the tag out of her words. A tag on the list is her gesture; a tag off it, or none, is no
gesture. A tag alone is a wordless reply ("..."). The gesture is named under developer mode and written to
the player's recording (`gesture`, and every tag as written in `tags`; both optional), as most have no
animation yet. Tags at either end, several in a row or with stray end punctuation, all come off; her gesture
is the first one on the list.

### 3. What goes in is cleaned, what is stored is not

- The card's first message is left out of the prompt. It is an opening scene written for SillyTavern.
- The card's example dialogue keeps what is said; the narration between asterisks is taken out.
- Her remembered replies go back without their narration; one that was all narration goes back as "...".
  The memory, logs and recordings keep them exactly as written (training data, v15).
- The player's lines go back as they wrote them: their narration is theirs ("Love you! *kiss*").
- The card and profile are labelled as facts, not "roleplay" or "narrative".

### 4. What she has decided is read last

The note on the last message (the rules' reminder, 2026-11) ends with what she has decided, the same
direction the system prompt carries, so the conversation cannot overrule it.

### 5. No safety net

Narration that still gets through is shown as written. The owner's call: the prompt is fixed at the cause,
and anything left is seen in play rather than hidden.

## Measured

`ReplyRulesReplayTest` against the owner's provider (DeepSeek V4.1 Flash through NanoGPT), the same made-up
scenes before (b68 prompt) and after, 8 replies each: a card with a narrated opening and examples, a narrated
history, and five scenes (a failed fetch, an invitation with nothing decided, a refused kiss, plain chat,
cooking after "no coal").

| | narration | "I'm coming" claims | gesture tag | tags off the list |
| --- | --- | --- | --- | --- |
| before | 40/40 | 0 | 0 | |
| after | 0/40 | 0 | 31/40 | 0 |

After, the tags were sigh 8, shake-head 7, shrug 5, laugh 4, cross-arms 4, nod 2, think 1. Before, every
cooking reply walked her somewhere in narration ("*push myself up from the bench, and head for the kitchen
chest*"); after: "Fine, fine. I found coal in the kitchen chest, so I suppose I am cooking after all. {sigh}".
The cooking scene did not reproduce the "no coal" contradiction before either (its direction names the coal
found), so §4 is not shown by it; play will tell.

## Consequences

- Her replies are shorter and plainer; the card's voice is kept through its description, personality and
  spoken examples, not its prose.
- v15 no longer needs a second question about her reply (ADR 024 §2): one model question fewer to train.
  Recordings from before this change hold narrated replies; their gestures, if wanted, are labelled by hand.
- A card that depends on its first message for the setting loses it; its scenario field still goes in.
- Small or local models may forget the tag or invent one; that only means no gesture. Every tag she wrote is
  recorded as written (`tags`), on the list or not, so what the model wrote is kept.
- The direction is sent twice, in the system prompt and in the closing note: up to about 1 KB more per
  request, which matters most on small local context windows.
- Her stored replies keep no tag, so the history shows the model no tag in use; watched in play.
- `MomentGesture` sits beside `NpcGesture` (the task animations) until ADR 024 step 2 joins them: until then
  `{wave}` names a wave without playing the animation that exists.

## Steps

1. Built: speech-only rules, the gesture tag (`MomentGesture`, `ModelReplyParser.parse`), cleaned card and
   history, the decision read last, `gesture` in recordings, the replay measurement.
2. ADR 024 step 2: the server's gesture request and its checks, so a tag plays its animation for everyone.
