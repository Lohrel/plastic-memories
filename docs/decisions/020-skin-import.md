# ADR 020: Importing a skin by sorting its pixels into layers

- Status: Accepted
- Date: 2026-09-24
- Builds on: [ADR 017](017-npc-appearance.md) (layers), [ADR 018](018-drawn-parts-and-presets.md) (drawn parts, presets)

## Context

Players have skins they like, downloaded or made elsewhere. A normal skin is one flat picture: it does
not say which pixels are skin, eyes, hair or clothes, and our NPCs are dressed in those four layers.
Importing must turn one picture into four parts, quickly, with the player in charge of the result.

## Decision

### Getting the skin in

- Drag a PNG onto the import screen, or pick one from `config/plastic_memories/appearance/import/`.
- 64x64 skins are read as they are; old 64x32 skins are widened the way the game does, the right arm
  and leg copied to the left.
- Slim skins (arms three pixels wide, found by the empty strip they leave in the right arm's area) are
  widened to our wide layout, and the look is set to slim arms; the game narrows them back (ADR 017).
- Anything outside the model's faces is dropped: skins keep odd pixels there, and those places are
  the chest area and the expression faces in our parts.

### A first split, always

Every pixel of the skin gets an owner, guessed from where it is and its colour:

- The skin tone is the most common colour in the middle of the face and on the hands. A pixel close
  to it, on the head, body, arms or legs, belongs to **skin**; so do the mouth rows of the face.
- On the face, other pixels in the eye rows are **eyes**; above them, **hair**.
- The rest of the head, and the whole hat layer, is **hair**.
- The rest of the body, arms and legs, and the jacket, sleeve and trouser layers, are **clothes**.

The skin layer then has holes wherever something else was: they are filled with the skin tone, so
changing clothes later never shows through the body.

### The player fixes it

The import screen shows the skin with every pixel tinted by its owner, and the NPC wearing the four
layers beside it. The tools move pixels between layers; they never change a colour:

- an assign brush, a wand that takes a patch of one colour in one click, and a rectangle selection;
- the skin tone can be picked again from any pixel, refilling the holes;
- each layer can be shown alone; undo and redo.

### Saving

The four layers are saved as parts named after the import ("Mia skin", "Mia eyes", ...), empty ones
left out, and a preset of the same name puts them together. From then on they are ordinary parts, for
the drawing editor like any other.

### Not now

Fetching a skin by player name from Mojang's servers: a network call, and a question of whose skin it
is. It can come later, if wanted.

## Consequences

- The guess is rough on purpose; the tools make fixing it quick, and it is the player's to fix.
- Imported parts are ordinary drawn parts: uploaded when used on an NPC, like any other (ADR 018).
