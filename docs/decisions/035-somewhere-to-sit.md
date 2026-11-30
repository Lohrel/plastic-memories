# ADR 035: Somewhere to sit

- Status: Accepted (2026-11-30): the owner's answers are in §1 to §3, including the seat facing and
  the head rule (§1.6), the look-around (§2.2) and the glass-roof rule (§2.3).
- Date: 2026-11-30
- Builds on: [ADR 033](033-her-pace-and-meal-times.md) (her pace)
- Amends: SocialTask's SIT and WATCH_SKY, SHARE_MEAL's sitting (all sat on the spot)

## Context

The owner: "For sitting, she should first look for a stair or slab, walk to it and then sit, currently
the NPC sits immediately on the spot, if there isn't a place to sit, she waits two seconds then sits on
the ground."

Today SIT walks to within 6 blocks of the player and sits where she stops, on an invisible seat
(NpcSeat), for 30 seconds. WATCH_SKY ("watch the sky with me") and SHARE_MEAL ("eat together") sit
the same way.

## Decision

### 1. What is a seat

1. **Stairs**, upright: she sits facing away from the stair's back, as on a chair.
2. **Bottom slabs** (not top or double slabs): she faces you.
3. **Modded chairs and benches**: blocks whose id says *chair, stool, bench, sofa, couch* or *seat*.
   She faces the way the block faces if it has a facing, else you.
4. **The edge of a bed**: on the long side, facing out from the bed.
5. A seat is free (nobody sitting on it), has room above it for her, and she can walk to it.
6. **Her head follows you** while she sits, up to 90 degrees either side of where she faces; with you
   further round, behind her, she looks straight ahead. Her body keeps the seat's facing.

### 2. Finding one

1. She looks for free seats **within 8 blocks of you**, the closest to you first, so she still sits
   with you. She walks there at her pace (ADR 033) and sits.
2. **No seat**: she stops, looks around for **2 seconds** (head turning left and right),
   then sits on the ground where she is, as today.
3. All three sitting actions do this: **SIT, WATCH_SKY and SHARE_MEAL**. For WATCH_SKY a seat must
   also see the sky: nothing above it but air, or a roof of glass (glass blocks, stained glass and
   panes; tinted glass hides the sky).

### 3. How long

1. After "sit down" she stays seated **60 seconds** (was 30). WATCH_SKY and SHARE_MEAL keep their own
   lengths.

## Order

1. The seat finder (§1, §2.1) with game tests: stairs facing, slab, a named modded block, bed edge,
   an occupied seat skipped, nothing within 8 blocks of the player → 2 s look then ground.
2. SIT uses it, 60 s (§3).
3. WATCH_SKY and SHARE_MEAL use it.

Each step is its own branch off main, installed for the owner to play before the next.

## Consequences

- She sits on furniture when there is some. Builds with stairs as chairs work without anything new.
- A furniture mod's chairs count by their names; one that names its chairs otherwise is not seen.
