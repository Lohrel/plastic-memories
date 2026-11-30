# ADR 033: Her pace and meal times

- Status: Accepted (2026-11-30): the owner's answers are in §1 and §2, and the owner agreed the
  proposed hurry list (§1.3) and snack split (§2.4). Amended 2026-11-30 (§2.7): at meal times every
  food request is eaten together (owner: "during lunch and dinner time the priority is for eating
  together").
- Date: 2026-11-30
- Builds on: [ADR 025](025-she-knows-her-home.md), [ADR 027](027-a-players-body.md),
  [ADR 029](029-markers-of-the-moment.md), [ADR 031](031-she-speaks-the-game-shows.md)
- Amends: ADR 027 §1 (sprinting: no longer whenever the way is long)

## Context

The owner, polishing the mod: "we will dive into improving small things to make the NPC look more
realistic."

- **She runs to every task.** Each task already asks for about a player's walking pace (0.6 to 0.65;
  a player's walk is 0.63, `FollowPolicy.WALKING`). But her body sprints on its own whenever 10 or
  more steps of path are left (`PlasticNpc.sprintOrWalk`, ADR 027 §1), so anything more than a few
  blocks away becomes a run. People walk to fetch bread.
- **She hands over raw meat.** "Bring me food" (GIVE_FOOD with no item named) takes any 4 edible things
  from the kitchen (`FoodTransfer.FOOD`): raw beef, raw chicken, rotten flesh and spider eyes are all
  edible to the game. Cooking happens only when asked (COOK). Nothing looks at the clock, though the
  reply model is told the part of the day (ADR 029).

## Decision

### 1. She walks; she runs only for a reason

1. Every task walks at a player's walking pace (one value, `WALKING`, in place of the 0.6/0.65 spread).
2. Her body no longer sprints because the way is long. She sprints only when:
   - **following you while you sprint**, or catching up when she has fallen behind (as today);
   - **danger**: defending you or getting away from a threat (DEFEND_ME, GUARD and fleeing are not built
     yet; they get it when they are);
   - **you said to hurry**: the line that started the task has a hurry word (§1.3).
3. Hurry words are a fixed English list read from the player's line on the client: *hurry, hurry up,
   quick, quickly, asap, run, rush*. The task request carries a `hurry` flag (protocol bump). No
   decision-model change. Amended 2026-11-30 (play: "I'm going to take a bath right now" was the
   player's own bath, and she ran): *right now, now!* and *fast* dropped, and "a quick bath" (quick
   between an article and a thing) is not a hurry.
4. The hunger rule stays: too hungry (food 6 or less) she cannot sprint, hurry or not, and sprinting
   still costs her food as it costs a player.

### 2. Food follows the clock unless you name it

**Meal times** (the game clock, 0 ticks = 06:00): lunch **10:00 to 15:00**, dinner **17:00 to 22:00**.
Every other hour is snack time.

**When you just ask for food** (GIVE_FOOD with no item named: "bring me food", "I'm hungry"):

1. **Meal time: she cooks, and you eat together** (§2.7). She cooks **two portions**, one for you and
   one for her (COOK's own gathering, furnace and fuel rules, ADR 007). She brings you yours and **eats
   hers beside you, even if she is not hungry**: meal time is shared (her food bar stays capped as a
   player's does). If there is only enough raw food for one, you get it.
2. **Meal time but she can't cook** (nothing raw, no fuel, no furnace she can reach): you still eat
   together, on ready food (a snack each, §2.4), and she says why ("no coal left").
3. **Already-cooked food at meal time is not served first.** She cooks fresh if she can; leftovers are
   only the fallback of §2.2.
4. **Snack time: a snack.** Ready-to-eat food only, **1 or 2**. Light things (apple, cookie, carrot,
   berries, melon slice: 4 hunger or less) come as 2, filling things (bread, cooked meat, baked potato)
   as 1.
5. **Never brought unasked**: raw meat and raw fish (anything a furnace cooks into food), rotten flesh,
   spider eyes, poisonous potatoes, pufferfish, and the `MEAL` exclusions already in place (food with
   effects such as golden apples, bowls and bottles, chorus fruit).

**When you name it, your words win** (FETCH_ITEM or GIVE_FOOD with an item; COOK):

6. Named food is brought as asked, raw beef included; "cook me something" at 15:30 still cooks. She may
   remark on it ("a bit early for a full meal, but alright").

**At meal times, eating together comes first** (amended 2026-11-30):

7. During lunch and dinner, a food request becomes **eating together** (SHARE_MEAL, seated as in
   [ADR 035](035-somewhere-to-sit.md)), whichever of GIVE_FOOD, FETCH_ITEM of a food, COOK, EAT or
   SHARE_MEAL the decision engine picked (EAT and SHARE_MEAL added 2026-11-30: play, "I'm hungry" was
   read as her eating):
   - nothing named, "cook", "eat" or "eat together": she cooks two portions (§2.1, with §2.2 as the
     fallback);
   - **food named**: she fetches what you named, for you, and eats whatever ready food she has beside
     you (her portion is never raw, ADR 036 §1.5).

### 3. What she says about it

Her remark is hers, written by the reply model from facts (ADR 031): the game does not write lines.
The skill result tells the reply model what was done and why, for example:

- `meal: lunch, cooked 2 (one for her)`
- `snack: not meal time, next meal dinner at 17:00`
- `snack: meal time, could not cook: no fuel`
- `as asked: cooked outside meal time`

The reply model words it in her voice ("it's lunch time, you're getting real food", "too early for
supper, here's an apple").

## Order

1. §1 pace: one walking speed, sprinting only for a reason, the hurry flag. Game tests: a 30-block
   fetch is walked; with "quick" it is run; a hungry NPC walks even when hurried.
2. §2.4 to §2.5 snacks: what a snack is, the never-list. Game test: a kitchen with raw beef and bread
   gives bread.
3. §2.1 to §2.3 meal times: GIVE_FOOD at meal time becomes a cook of two, the shared eating, and the
   fallback. Game tests at 12:00 and 15:30, with and without fuel.
4. §3 facts for the reply model, and the recordings get them.

Each step is its own branch off main, installed for the owner to play before the next.

## Open questions

- Breakfast is not a meal time (the owner chose the wider lunch and dinner windows); mornings are snacks.

## Consequences

- She looks like a person doing chores: walking, unless asked to hurry or in danger.
- "Bring me food" stops handing over raw meat. Asking for raw beef by name still works.
- Meal-time requests take longer (a furnace takes 10 seconds a portion); that is the point.
- One protocol bump (the hurry flag) and one new skill-result field (§3).
