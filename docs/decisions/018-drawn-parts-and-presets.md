# ADR 018: Players draw their own parts, and keep looks as presets

- Status: Accepted; amended by [ADR 032](032-a-wardrobe-for-every-npc.md) (limits 256 per player and
  4,096 per world; presets become saved outfits and saved looks; parts become a wardrobe)
- Date: 2026-09-24
- Builds on: [ADR 017](017-npc-appearance.md) (layered appearance, who may dress an NPC)

## Context

ADR 017 dresses NPCs from a small built-in set of parts and promised a folder for players' own. The
built-in parts are placeholders, and players want NPCs that look like their characters: their own
skin, eyes, hair and clothes, drawn in the game, and a way to keep a finished look to use again.

## Decision

### Drawing

A pixel editor for one layer at a time: the unfolded 64×64 player-skin layout, with every body area
outlined and named on hover, and the NPC beside it showing the drawing live, on the look being edited.

- Tools: pencil and eraser with a brush (1 to 4 pixels, square or round; modes normal, lighten,
  darken and dither, shading once per pixel per stroke), fill (stays inside the face it starts in),
  a colour picker tool, and a rectangle selection: while one is set, painting and fill stay inside it
  (the mirrored side too, so a selection on one arm keeps the other untouched), and it can be filled
  or erased at once (not mirrored: the selection is exactly what changes).
- The chest's own area (ADR 017) shows as two faces per layer (each half a block). A block the player
  has not painted follows the torso as it is drawn and is saved empty, so the game keeps filling it
  from the torso; painting in a block makes it the player's. "Refit chest" hands every block back to
  the torso (both layers, whatever is selected). Erasing a block does not hide that half of the
  chest: an empty block means "follow the torso".
- Colour: a saturation and brightness square beside a hue bar, an opacity bar, a palette, the last
  colours used, and a hex field.
- Undo and redo, and a mirror switch that paints the matching pixel on the other side (left arm to
  right arm, and across the middle of the head and torso). Keyboard: B, E, G, I, M for the tools,
  [ and ] for the brush size, Delete to erase the selection, Ctrl+D to deselect.
- The other layers of the look are shown faded under the canvas, so eyes land on the face.
- Start from nothing, from a built-in part, or from one of the player's own.
- Parts are drawn for wide arms. The editor greys out what slim arms do not use, and the game narrows
  the arms for slim NPCs (ADR 017), so one drawing serves both.

### Where drawings live

On the player's computer, as PNG files, one per part: `config/plastic_memories/appearance/<layer>/<name>.png`,
with layer one of `skin`, `eyes`, `hair`, `clothes`. Files dropped there by hand appear too, if they
are 64×64.

### Sharing a drawing with the world

A drawn part is named by its pixels: `c:` and the first 32 hex digits of the SHA-256 of its 64×64
RGBA bytes (fully transparent pixels zeroed first, so what looks the same is the same part). The
appearance holds that name like any built-in part's.

When a player saves a look with a drawn part, the client uploads the part first; the server keeps it
with the world, then accepts the look. Anyone who sees the NPC and lacks the part asks the server for
it by name, checks the bytes match the name, and keeps it in a local cache.

- Only a player who may dress that NPC (ADR 017) may upload a part for it, so storage is not open to
  every visitor.
- Parts travel as raw pixels (16 KB): the server never decodes an image file.
- Limits: 64 parts per player and 1,024 per world. The world notes which NPCs wear each part; at a
  limit, the oldest part nobody wears (the uploader's own, for the player limit) gives up its place,
  and a worn part is never removed. `/plasticnpc parts clear` lets an operator remove every unworn part.
- Uploads are rate-limited; clients ask for missing parts one per tick, the server answers a few per
  tick per player, and a part the world does not have is not asked for again in that world.
- A part the server does not have is refused in a look; a part a client cannot get is drawn without,
  falling back to the default skin until it arrives.

### Presets

A preset is a named look, saved on the player's computer in
`config/plastic_memories/appearance/presets.json`: every setting of the appearance, with drawn parts
by name. Applying one fills the editor; nothing reaches the NPC until Save. A preset whose drawn part
is no longer on the computer or the server keeps the name and shows the layer as missing.

### What players draw

Players are trusted with their own art, as with player skins. The built-in parts keep ADR 017's rule
(underclothes painted into every base skin); drawn parts are the responsibility of whoever draws them,
and on a server, of the operators who decide who may dress NPCs.

## Consequences

- The world gains a store of drawn parts, versioned like the rest of our saved data. A store saved by a
  newer build refuses changes but still serves its parts, since each is checked against its name.
- The protocol gains upload and fetch messages; the version is bumped.
- The appearance editor gains a presets list and a draw button beside each part.
