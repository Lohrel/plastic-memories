# ADR 013: NPCs walk through their brain, not their navigation

## Status

Accepted.

## Context

Every skill worth having moves the NPC somewhere: to a chest, to a furnace, back to the player, after
the player. The first implementation drove the entity's path directly, re-pathing every ten ticks:

```java
npc.entity().getNavigation().moveTo(x, y, z, speed);
```

In play the NPCs kept stopping short. They would set off towards a chest, then stand still beside it,
or halfway there, and the task would sit waiting until its two-minute cap expired.

The cause is in vanilla. A villager is brain-driven, and `MoveToTargetSink` is the behaviour that owns
its movement. When its own walk target ends — which happens constantly while a villager works,
wanders and looks around — it runs:

```java
mob.getNavigation().stop();
mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
```

That stop lands on whatever path is running, including ours. So a path set on the navigation survives
only until the villager next decides anything for itself, and the NPC stops mid-journey with no error
to report. Watching for a failure never helped, because there was no failure: the path was simply
thrown away.

## Decision

Movement goes through the brain, in `NpcNavigator`:

- Walking sets `MemoryModuleType.WALK_TARGET` (and `LOOK_TARGET`), and lets `MoveToTargetSink` do the
  pathing. Tasks tick after the brain does, so a target set by a task wins over what the villager
  decided for itself that tick.
- Unreachable targets come from `CANT_REACH_WALK_TARGET_SINCE`, which the walking behaviour sets while
  computing its path. That is a verdict, arrived at sooner and more certainly than by watching the NPC
  fail to arrive.
- `MovementProgress` is the backstop: an NPC that has not moved half a block in five seconds is stuck,
  whatever the pathfinder believes. Being caught on a fence post produces no error at all.
- Anything that is not brain-driven keeps the old path, so the navigator works for a future NPC that
  is not a villager.

Tasks ask for two things — "can it not get there" and "has it stopped getting there" — and treat both
as a reason to try the next chest, or to fail with `NO_PATH`.

## Consequences

- Villager pathfinding is reused rather than fought: doors, fences and stairs are handled by the same
  code that handles them for the village's own comings and goings.
- Movement is one class. `CHOP`, `HARVEST` and everything else that walks gets the stuck detection and
  the unreachable check for free, which is the point: pathing is about to be used far more.
- The NPC's own behaviours still run. A task borrows the villager rather than taking it over, so it
  keeps looking around and reacting while it walks, which is what makes it read as alive.
- Setting a walk target every tick is a memory write, not a path computation. The pathing itself stays
  on vanilla's own schedule.
- `MovementProgress` is pure and tested. The brain parts are not: they need a world, and are covered by
  playing the game.
