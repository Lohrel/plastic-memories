# ADR 019: NPCs blink and show expressions, by swapping the face texture

- Status: Accepted
- Date: 2026-09-24
- Builds on: [ADR 017](017-npc-appearance.md) (layered look), [ADR 018](018-drawn-parts-and-presets.md) (drawn parts)

## Context

A still face reads as a doll. Resource packs and mods give entities life in two ways: swapping the
face texture for a moment (a blink, a smile), or small moving pieces of geometry in front of the face.
Our faces are 8x8 pixel art in stacked layers; any player can draw them. We want blinking for every
NPC, faces that follow what the NPC does and feels, and players able to draw those faces too.

## Decision

### Texture swaps, not geometry

An expression is another version of the face, 8x8 like the face itself. Blinking and expressions swap
the face for that version; nothing moves in 3D. It stays pixel art, costs one more cached texture per
look and expression, and a player can draw every frame of it.

### The expressions

Neutral (the face as drawn), **closed**, **happy**, **sad** and **angry**. Each non-neutral one has an 8x8
block in the top row of the skin layout, which the model never reads: closed at x 0, happy at 24, sad
at 32, angry at 56 (y 0 to 7). When an expression shows, each layer's face is swapped for its block.

- A block drawn by hand is used as drawn, on any layer: a skin may change its mouth, the eyes layer
  its eyes, hair its fringe.
- An empty block on the **eyes layer** is made from the eyes: a lash line where they were (closed),
  the line raised a pixel (happy), a brow over the inner corner (sad), a slanted brow (angry). It
  follows the eyes as they are redrawn, as the chest follows the torso (ADR 017).
- An empty block on any other layer leaves that layer's face as it is.

The part editor shows the four blocks as faces to paint, like the chest.

### Blinking

Every NPC with eyes blinks: closed for three ticks, at intervals that vary by NPC and repeat about
every five seconds with an occasional double blink. It is drawn by each client alone; nothing is sent.

### What sets the expression

The server sets it, and everyone sees the same face:

- What the NPC does: happy while waving, eating, petting an animal or sharing a meal; closed during
  a hug, a kiss and a bath; sad for a few seconds when hurt.
- How a conversation goes: when the NPC answers, the reply's tone (decided on the client, ADR 011)
  shows for a few seconds, warm as happy and hostile as angry. The client sends only that expression,
  happy or angry, like a gesture: never words. The server checks the player is near the NPC, the
  value is one of those two, and the rate.
- Later, mood (ADR 016) sets the face the NPC rests with.

An expression from an activity wins over one from a conversation; either ends after its time.

## Consequences

- The appearance texture cache holds a few versions per look.
- Players see an NPC smile or frown after a reply in someone else's private conversation. The tone
  comes from the NPC's standing with that player (relationship, mood), not from the words, so what an
  onlooker learns is roughly how the NPC feels about that player; no words leave the client.
- A PNG dropped into the parts folder by hand (for example a whole player skin) may have pixels in
  the expression blocks; they will show as faces. Parts drawn in the editor before this change could
  not paint there.
- The protocol gains an expression request; the version is bumped.
