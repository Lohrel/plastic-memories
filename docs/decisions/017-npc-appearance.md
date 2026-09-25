# ADR 017: NPCs are dressed in layers, and everyone sees the same person

- Status: Accepted
- Date: 2026-09-24
- Builds on: [ADR 015](015-own-npc-entity.md) (our own entity), [ADR 006](006-shared-character-profiles.md) (shared profiles and who may edit them)

## Context

Our NPC wears one of the game's default player skins, chosen by its id. That proves the model and
the skin layout, but every NPC is somebody the game already drew. Players want to make their NPCs
look like the characters they are playing with, and some behaviour depends on the look: taking a
bath means taking the clothes off.

## Decision

### What can be set

| Setting | Range |
| --- | --- |
| Height | a slider, 40% (a child's size) to 110%; the hitbox follows, and at 110% (1.98 blocks) doors and two-high paths still fit |
| Build | a slider for width and depth, 40% to 125% |
| Skin, eyes, hair, clothes | one part each, from the parts available |
| Arms | wide or slim, its own choice |
| Chest | shown or hidden, with a small size slider; on by default for female NPCs, its own choice |
| Sex | female, male, or unspecified |

### Layers

Each part is a 64×64 PNG in the player-skin layout for wide arms, transparent wherever it does not
draw. For a slim-armed NPC the client narrows the arm areas to the slim layout, so one file serves
both. The client stacks them, skin, then eyes, then hair, then clothes, into one texture per look, built once and
cached, and draws the NPC with it: one texture, one draw, nothing flickering between layers.

The chest is two wedges on the torso, each a pentahedron with its base against the chest, built in
code since a model file only holds boxes, and a slightly larger pair on the jacket layer. They are
textured from the chest's own area: the torso's chest rows at twice the resolution, so a bigger chest
stays sharp. It sits in the strip the player-skin layout leaves unused (x 56-63, y 16-47), four 8x8
blocks: each half of the chest, for the skin and the jacket layer. A block a part leaves empty is
filled from its own torso, each pixel doubled; a drawn part may paint a block by hand to fit the clothes.

### One rule that is not a setting

The base skin layer always has underclothes painted in. Taking the clothes layer off, as a bath does,
never shows more than a swimsuit would, and the chest box only ever shows that same layered texture.
This keeps the mod fit for public mod sites and other people's servers without relying on what
players draw.

### Everyone sees the same NPC

The look is saved with the NPC on the server and sent to players with the entity. A look saved by a
newer build (parts or fields this one does not know) is written back untouched unless someone edits
it here, so moving a world back a version does not undress anyone; one in a newer format can be
viewed but not edited, as a field may mean something else there. Parts a player does not have are
sent by the server: a few KB each, sent once, capped in size and number, and cached by their hash.
Without that, a friend would see a different face. (Not built yet: the built-in parts ship with the
mod, so only drawn parts need it; see ADR 018.)

### Who may edit

Operators, the host of a single-player or LAN world, and the NPC's owner: the player who placed it.
The server checks every change (permission, ranges, parts that exist), as it does for skills.

### Behaviour

Sex is to become part of NpcState, so skills and dialogue can use it (not built yet). The first
use, built: during BATH the clothes
layer is swapped for her bath wear, and back when the bath ends. Bath wear is its own slot in the
look (2026-09-25): the towel unless other clothes, built in or drawn, are chosen. It is an optional
field (`Bathwear`), so looks saved before it keep the towel.

### Parts

- A small built-in set so it works out of the box: a few skin tones, eye colours, hair styles,
  outfits, and the towel. Generated as simple pixel art for now; real art replaces it file for file.
- A folder for players' own: `config/plastic_memories/appearance/{skin,eyes,hair,clothes}/` (ADR 018).

## Order

After the current decision-model work (retrain, context for the first stage, one shared model and a
smaller vocabulary), or beside it, as it touches different code.

## Consequences

- The NPC gains saved appearance data and an owner, both versioned from the first release like the
  rest of its data.
- The server starts serving small image files to clients, which needs limits and caching of its own.
- Art is now part of the project: the built-in parts are placeholders until someone draws better ones.
- The default skins from ADR 015 remain the fallback for an NPC nobody has dressed.
