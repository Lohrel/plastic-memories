# ADR 015: Our own NPC entity replaces MCA

- Status: Accepted
- Date: 2026-09-23
- Supersedes: [ADR 001](001-mca-first.md) (MCA first)
- Builds on: [ADR 010](010-decision-engine.md) (the state is ours), [ADR 013](013-npc-movement.md) (movement)

## Context

ADR 001 chose MCA Reborn's villagers as the first NPCs, behind our own interfaces, so that
conversation, memory and skills could be proven before anyone had to build an entity. They have been
proven, and MCA now costs more than it gives.

The first multiplayer playtest showed two brains driving one villager: MCA's follow command, its
canned lines ("Help me! Please! Anyone!") and its gift reactions ran alongside our tasks and
through the middle of a character card's persona. Every skill borrows a villager that has a mind of
its own, and our movement code (ADR 013) exists largely to win arguments with it. MCA also fixes
what an NPC can look like and how it can move: no model or animation of ours can reach its villagers.

## Decision

- **Our own entity.** A mob of ours, driven by our own behaviour only: no villager or MCA brain
  underneath it. The decision engine, private chat, memory, server validation and every task work
  unchanged, through `NpcHandle` and `NpcState`.
- **GeckoLib for models and animation** (MIT, maintained for NeoForge 1.21.1), authored in Blockbench.
  The humanoid model follows the standard player-skin layout, so any 64×64 skin fits it and every
  NPC can look different without new modelling. It is nested in our jar the way the decision runtime
  is, so players still install one file.
- **Gestures become animations.** Sitting, hugging, kissing, waving, bowing, nodding, bathing and
  petting are played as animations instead of arm swings and an invisible armour stand.
- **NPCs are placed first, populated later.** A spawn egg or `/plasticmemories spawn "Name"` places
  an NPC, optionally with a character card. Villages come to life on their own in a later step.
- **MCA is dropped entirely**, not kept as an option, once our entity covers what the mod uses. A
  world's MCA villagers go with it. Nothing is deleted: each player's private memories of those
  villagers stay in their client folder, keyed to villagers that no longer exist, and the release
  notes say so plainly. AGENTS.md's rule that players never lose data is why this is a stated,
  deliberate break rather than a quiet one, and why it happens while only test worlds exist.
- **Relationships become ours.** A per-player score saved with the world feeds `NpcState`, where MCA's
  hearts fed it before. A fuller relationship engine is its own later decision.

## What we take from mineflayer

[Mineflayer](https://github.com/PrismarineJS/mineflayer) (MIT) is a JavaScript bot that joins a
server as a player over the network, so none of its code applies to an entity that lives inside the
server. Its plugins, though, have already solved the shapes our skills are taking, and we follow
those shapes rather than invent our own:

| Mineflayer | What it does | Where it lands here |
| --- | --- | --- |
| pathfinder goals | a destination is a small object: near a block, next to an entity, following someone | the targets `NpcNavigator` walks to become goals a task composes, instead of raw positions |
| pathfinder movements | walking that may dig through or build over what is in the way | mining and building skills, later, with the player's permissions |
| collectblock | find the nearest blocks of a kind, walk, pick the right tool, dig, pick up the drops, empty into a chest when full | `CHOP`, `PROSPECT` and `HARVEST` with an amount and a delivery (ADR 014 section 3) |
| statemachine | behaviours joined by transitions | chains of steps (ADR 014 section 4), and the needs that later drive an NPC by herself |
| tool, armor-manager, auto-eat | pick the right tool, wear the best armour, eat when hungry | the NPC's own inventory, and the hunger need |
| pvp | attack and follow a target | `DEFEND_ME` and `GUARD` |

## Order

The decision model comes first (ADR 014, reordered): it must work with a large skill catalogue before
more of those skills are built. The entity follows, in this first slice:

1. A humanoid model in the player-skin layout, with idle and walk animations and a default skin.
2. Spawn egg and command, a name, a home position, a per-player relationship.
3. The existing skills running on it.
4. The first real animations: sit, wave, hug.
5. MCA removed from the build and the pack. Done 2026-11-29: the adapter, the build download and the
   `mods.toml` dependency are gone, and MCA's villagers are no longer someone to talk to.

## Consequences

- One brain per NPC. A task no longer competes with the villager it runs on, and ADR 013's workaround
  shrinks to ordinary pathfinding.
- The mod gains a dependency on GeckoLib and loses MCA's. The distributable stays a single jar.
- Models and animations are now ours to make, which is art work, not only code.
- Anything MCA did that players liked (families, jobs, gossip) is gone until we build our own; the
  decision engine is where it would live.
- Saved data keyed to MCA villagers does not carry over to the new NPCs. It is left in place, not
  deleted, and the change is announced before the release that makes it.
