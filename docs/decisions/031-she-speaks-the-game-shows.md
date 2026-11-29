# ADR 031: She speaks, the game shows

- Status: Accepted (2026-11-29): the owner's call ("the NPC's reply as if narrating what they are doing, and
  we need to work on this to fix the hallucinations"), gestures as one tag (option A), no safety net, and
  actions among the tags ("the NPC should have the autonomy to start actions")
- Date: 2026-11-29
- Builds on: [ADR 011](011-conversation-pipeline.md), [ADR 014](014-outcome-first-cascade.md),
  [ADR 024](024-gestures-from-her-reply.md), [ADR 029](029-markers-of-the-moment.md)
- Amends: ADR 024 §2, §4, §5 and step 3 (her gesture is her tag, not read back by a model; an action tag
  starts its skill), ADR 011 (her reply may start a skill, through a tag, within her willingness)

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

### 2. Her gesture, or something she does, is one tag at the end of her words

If a gesture or something she does goes with her words she ends with exactly one tag from a fixed list, such
as `{nod}` or `{hug}`; none otherwise. The list is all thirty-three of ADR 024's gestures in six families,
`ReplyGesture`, affection (hug, kiss, hold hands, pat the player's head) and activities (dance, sing)
included: the owner wants her free to start actions herself (2026-11-29). The rules say a tag is meant: she
really does it, now.

The client takes the tags out of her words; several in a row, at either end or with stray end punctuation,
all come off. Her gesture is the first action among them, else the first gesture: an action she names is
meant.

**She is offered only what she could do now** (`ReplyAction.offered`): every gesture that is no skill, and
the actions she could start this turn. Offered a kiss she cannot give, her words would promise one the game
never shows. A tag off the list, or none, is no gesture; a tag
alone is a wordless reply ("...").

**A tag that is a skill starts it** (`ReplyAction`): wave, hug, kiss and dance today; hold hands, sing and bow
once they are built; patting a head has no skill. Three conditions, all on the client:

- the skill is built;
- she is free: not busy with a task, and nothing at all was asked of the server this turn (an answer that
  came too late may still have started the task, and a hug just given would be given twice);
- she would agree to it if asked, for the same reasons (`Willingness`, ADR 022): no kiss below the
  relationship a kiss needs, no heavy work worn out.

The client then sends the same skill request a player's line would, marked as hers (`herOwn`, protocol 25),
and the server checks it the same way (relationship gates, distance, cooldowns), with one difference: what a
player asks next takes over her task for them, what she starts herself never does. The server refuses it as
busy whenever she has a task, whatever the client believed. How it ends is told to her next turn, a quick one
too (`SkillAftermath.trackOwn`): her line said she would, so if it fails she must not believe she did. This is the one way her
reply starts something; it stays within registered skills with no arguments, as the project's rules allow.

Every other gesture has no animation yet: it is named under developer mode. Her gesture is written to the
player's recording (`gesture`), with every tag as written (`tags`) and the skill it started (`started`), all
optional.

### 3. What goes in is cleaned, what is stored is not

- The card's first message is left out of the prompt. It is an opening scene written for SillyTavern.
- The card's example dialogue keeps what is said; the narration between asterisks is taken out.
- Her remembered replies go back without their narration; one that was all narration goes back as "...".
  The memory, logs and recordings keep them exactly as written (training data, v15).
- The player's lines go back as they wrote them: their narration is theirs ("Love you! *kiss*").
- The card and profile are labelled as facts, not "roleplay" or "narrative".
- A profile or card field that is empty is left out, label and all; a profile with no field filled is not
  sent at all (the owner, 2026-11-29).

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

Run again once action tags were offered (same scenes, 40 replies): narration 0/40, tags 31/40, none of them
an action; in the refused-kiss scene she tagged `{shake-head}` or `{cross-arms}`, never `{kiss}`.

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
- She can now hug or kiss the player unasked, when the relationship allows it and she is free: wanted, and
  bounded by the same rules as a request. A provider that tags a hug on every line would make her hug
  often; watched in play.
- `ReplyGesture` sits beside `NpcGesture` (the task animations) until ADR 024 step 2 joins them.

## Steps

1. Built: speech-only rules, the tag (`ReplyGesture`, `ModelReplyParser.parse`), action tags starting their
   skills (`ReplyAction`), cleaned card and history, the decision read last, `gesture` and `tags` in
   recordings, the replay measurement (made before action tags were offered).
2. ADR 024 step 2: the server's gesture request and its checks, so a tag plays its animation for everyone.
