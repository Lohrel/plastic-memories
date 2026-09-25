# ADR 023: The options say who acts; SHOW_MOOD retired, sharing a meal is EAT

- Status: Accepted (wording and catalogue); the models trained on it ship once they beat the last
- Date: 2026-09-25
- Builds on: [ADR 014](014-outcome-first-cascade.md) (the cascade), [ADR 022](022-refusals-from-real-reasons.md)

## Context

The models choose by reading each option's description. Play showed three lines read wrong with every
stage certain of it: "I'm going to take a bath" (a bath), "you should eat too" (talk), "Love you!
*kiss*" (talk). A study of the wording (laya-spike: wording_lab.py, RESULTS.md) found:

- **Nothing said who acts.** Every request option read "the player wants ...", and TALKING "the player
  is talking, asking about the world, or saying nothing in particular". Nothing at the gate or the
  router covered the player telling what they themselves do; only the last stage's NONE did. Every
  bath the models had seen was one asked for.
- **Rewording alone does nothing** on trained models: eight variants moved at most a line or two. A
  wording has to be trained on to be judged.
- **SHOW_MOOD was conversation dressed as a skill.** Its gesture did nothing visible; its only effect
  was telling the reply to say how she feels, which it does when asked anyway. Its examples, mostly
  questions about her, taught the gate that a question can be a request.
- **SHARE_MEAL and EAT were one thing** from the player's side: both end with her eating. What tells
  food skills apart is who eats: the player (GIVE_FOOD) or she (EAT), alone or with the player.
- **The data had no contradictions** (no sentence under two skills); the confusions are in the options.

## Decision

- **Every option says who acts.** Requests are what "the player asks her" to do. TALKING (and NONE) is
  "nothing is asked of her: the player is talking, asking questions, or telling what they themselves
  are doing or will do". The player's own doings belong there; no new category. AFFECTION includes
  affection "given for her to return"; HUG and KISS read "..., or hug/kiss them back". GIVE_FOOD says
  the food is for the player to eat.
- **SHOW_MOOD is retired.** Questions about how she feels are conversation.
- **SHARE_MEAL is folded into EAT**: "eat something herself, alone or together with the player". She
  sits down beside the player and eats what they hold out, or her own food, or, with neither, a meal
  fetched from a chest as SHARE_MEAL did.
- Retired skills keep their place in `SkillId` (results are sent by ordinal), and are never offered
  or run (`SkillId.retired()`). The FEELINGS group, left with only a gift, becomes GIFTS.
- The models are retrained on this wording, with contrast pairs: the same activity as the player's
  own plan (nothing asked) and asked of her (laya-spike: dialogues_actor.py).

## Consequences

- The wording and the models change together: a model reads its options best in the words it was
  trained on (CatalogueContractTest checks the mod against the training project's export).
- "How are you?" no longer plays a gesture; her mood still shows in the reply's tone and her face.
- Left for the next training round: AFFECTION lists "a gift" among what the player gives her to
  return, while GIFTS is her giving one. "Here's a flower for you" is taught as affection, then sent to
  a group where only she gives. The next wording drops "a gift" from what the player gives.
