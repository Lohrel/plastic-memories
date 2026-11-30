# ADR 034: Getting ready for the bath

- Status: Accepted (2026-11-30): the owner's answers are in §1 to §4, and the owner agreed every
  proposed detail.
- Date: 2026-11-30
- Builds on: [ADR 021](021-npc-life-rules.md), [ADR 025](025-she-knows-her-home.md),
  [ADR 032](032-a-wardrobe-for-every-npc.md), [ADR 033](033-her-pace-and-meal-times.md)
- Amends: ADR 032 §3 (she wears bathwear from changing to changing back, not only while seated in the
  water)

## Context

The owner, on making her more realistic: "when she is going to take a bath, she will first walk to the
bedroom to change into bathroom clothes, then head to the bathroom, if there is no bedroom she will just
stop for 3 seconds to play the changing animation then walk inside the bath."

Today (BathTask, NearbyBathLocator):

- She bathes in **any shallow water nearby** (a pond, a fountain, a river's edge). The bathroom marked
  with the deed is not looked at.
- Her clothes switch **at once**: bathwear the moment she sits in the water (the BATHING flag drives
  the outfit, ADR 032 §3), her everyday clothes the moment she gets out.
- There is no changing animation. The model has eat, hug, idle, kiss, sit, swing, walk and wave.

## Decision

### 1. She changes before and after

1. **Changing** is a 3-second stop with a new animation, `animation.npc.change`. Her clothes swap
   halfway through.
2. **At home** (§4.1): she walks to the **bedroom** and changes **beside a chest** there (where clothes
   are kept, ADR 025); with no chest, beside a bed; with neither, in the middle of the room.
   Then she walks to the bath or shower in her bathwear.
3. **At home with no bedroom**: she changes at the bath or shower, just before stepping in.
4. **After washing** she walks back to the bedroom in her bathwear and changes there. With no
   bedroom, she changes where she stands once out.
5. **Away from home**: she changes at the water's edge, before and after.
6. She wears **bathwear from one change to the other**, walking included: the server says what she
   wears (an explicit "dressed for" on the NPC, synced), no longer only while seated in the water.
7. **If the bath is called off** after she changed (another task takes over, or she is called away), she
   changes back where she is, with the 3 seconds, before anything else.

### 2. Bath or shower

1. **At home**: water in the **bathroom** → a **bath** (as today: seated in shallow water, 60 s).
2. No water there, but a **shower spot** → a **shower** (§3).
3. **Neither**: she says the bathroom has no bath and no shower, and does not wash.
4. **Away from home**: any shallow water nearby, as today.

### 3. The shower

1. **Marked with the deed**: its sneak-cycle gets one entry after the bathroom, **shower**. One
   right-click on a floor block **inside the bathroom** marks where she stands; no second corner. One
   shower per home. Sneak and right-click the spot to clear it. It is outlined with the
   areas while the deed is held.
2. **30 seconds**, standing, with a new looping animation `animation.npc.shower`. Water particles fall
   from above her head, with a rain-like sound. She wears her bathwear and closes her eyes, as in the bath.

### 4. Details

1. **At home** means she is inside her home's bounds when she sets off.
2. She walks at a person's pace throughout (ADR 033 §1), unless she was told to hurry.
3. The skill result tells the reply model what she did: `bath`, `shower`, or `no bath or shower at home`
   (ADR 031: she says it in her own words).
4. **The animations**: Claude drafts `change` (turns half away, arms across the body, a short twist)
   and `shower` (face up, hands over the head and arms) in the GeckoLib animation file, and the owner
   polishes them in Blockbench.

## Order

1. The "dressed for" state and the change step (animation draft, bedroom chest spot, fallbacks), on the
   existing bath. Game tests: home with a bedroom (walks there first, changes, bathes, goes back), home
   without one, away from home, called off midway.
2. The bathroom decides the water (§2.1, §2.3).
3. The shower: the deed's spot, the shower task, the animation draft, particles and sound. Game tests:
   a marked spot, a spot outside the bathroom refused, water preferred over the shower.
4. The facts for the reply model (§4.3).

Each step is its own branch off main, installed for the owner to play before the next.

## As built (2026-11-30)

- Step 1 (b124): bathwear is its own synced state; changing is a 3-second gesture
  (`animation.npc.change`, a first draft) with the clothes swapping halfway; a task asked for in
  bathwear waits for her to change back (`ChangeFirst`); idle in bathwear, she changes back.
- Step 2 (b126, b127): at home only the bathroom's water; `NO_BATH`, `BATHROOM_NOT_MARKED`. Play asked
  for a seat in the water: a waterlogged bottom slab, stairs or furniture-mod chair is a bath she sits on,
  half a block up, chosen before plain water.
- Step 3: the shower spot on the home (saved as `Shower`, cleared with the bathroom), the deed's
  `SHOWER` target (one click on the bathroom floor, sneak-click to clear), outlined while the deed is
  held (protocol 30), and the shower: 30 s standing on the spot, falling water and a rain sound, eyes
  shut, `animation.npc.shower` (a first draft). Bathroom water comes first.

## Consequences

- A bath takes a walk through the house: bedroom, bathroom, bedroom. That is the point.
- The deed has one more thing to mark, and it is the first one-click mark (the areas take two corners).
- Bathwear is seen in the halls; with no bathwear set she wears the towel (ADR 032).
