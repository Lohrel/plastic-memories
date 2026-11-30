# ADR 032: A wardrobe for every NPC

- Status: Accepted (2026-11-29). The owner chose the slots (three accessories, always on top), the four
  occasions, "ask, update all by default" for edited items, that saved outfits and looks stay on the
  player's computer, the part limits, and that an imported skin's body is drawn first and is the base
  every slot is worn over.
- Built: 2026-11-29, all seven steps (saved outfits and Take into my wardrobe came with the wardrobe
  screen, step 4). Not yet seen in play.
- Date: 2026-11-29
- Builds on: [ADR 017](017-npc-appearance.md) (layers, everyone sees the same NPC, who may dress),
  [ADR 018](018-drawn-parts-and-presets.md) (drawn parts named by their pixels, the world's part store),
  [ADR 020](020-skin-import.md) (importing a skin)
- Amends: ADR 017 (clothes and bath wear become outfits of slots; the layer order), ADR 018 (presets
  become saved outfits and saved looks; the player's parts become a wardrobe), ADR 020 (an import's
  clothes are split into top, bottom and shoes)

## Context

The owner's way of playing: download a skin for an NPC, then make it theirs, drawing clothes,
hairstyles, sleepwear and bathwear, and putting the same shirt on another NPC, as in The Sims.

Today an NPC has one clothes layer that covers the whole body, and a bath wear slot. A part is named
by its pixels, so redrawing a shirt makes a new shirt: every NPC and preset wearing it keeps the old
one. Presets save a whole look and cannot be renamed. Parts are picked by clicking through a button
one at a time. Saving happens on three screens (the part file, the preset, the NPC), and only the last
changes the NPC. Players found this confusing; the quick fixes on `ui/appearance-quick-fixes` make it
usable, not good.

## Decision

### 1. Body and outfits

An NPC's look is split in two:

- **The body**: skin, eyes, height, build, arms, chest, sex. One of each, as today.
- **Outfits**, one per occasion: **Everyday, Sleepwear, Bathwear, Swimwear**. An outfit is a choice for
  each clothing slot.

### 2. Slots

| Slot | Drawn on | Notes |
| --- | --- | --- |
| Hair | the head and the hat layer | per outfit, so hair can be tied up for the bath |
| Hat | the head and the hat layer | hidden under a helmet |
| Top | the torso and arms, with the jacket and sleeve layers | |
| Bottom | the legs and the trouser layer, down to the shoes | |
| Shoes | the lowest four rows of the legs and their soles | |
| Full outfit | the torso, arms and legs | a dress or overalls: worn instead of top and bottom |
| Accessory 1-3 | anywhere | bracelets, hairpins, glasses, a sword on the back: always on top |

Stacked bottom first: skin, eyes, bottom, shoes, top (or the full outfit), hair, hat, then the three
accessories. Accessories always win: over the clothes, the hair, the fringe and the hat, so a hairpin
sits on the hair and glasses in front of a fringe. Only the armour layer (ADR 027) is drawn over them.

A slot can be **empty**, and in every outfit but Everyday a slot can be **"as everyday"**. An outfit
nobody set falls back: Sleepwear to Everyday, Bathwear to the towel (today's behaviour), Swimwear to the
underclothes. A bath outfit with nothing on the body (no full outfit, top or bottom) wears the towel: a
bath is never without something on. The underclothes rule of ADR 017 stands: the base skin always has them painted in, so an
empty outfit never shows more than a swimsuit would.

### 3. Occasions switch by themselves

The server works out which outfit she wears each tick and sends it with the NPC, so every player sees
the same, the few seconds after a swim included:

- **Bathwear** while she bathes (the flag that switches to bath wear today).
- **Swimwear** while she is in water deep enough to swim, and not bathing. She keeps it on for a few
  seconds after climbing out, so walking along a shore does not flicker between outfits.
- **Sleepwear** while she sleeps (the sleeping pose). Nothing puts her to bed yet: the SLEEP skill is
  still only a name in the catalogue, and switches on this once it is built.
- **Everyday** otherwise. The appearance screen can show any outfit on her while it is open.

Until the wardrobe screen (step 4) lets Swimwear be chosen, every NPC swims in the fallback: her
underclothes, with her everyday hair.

### 4. What lives where

- **On the player's computer, only**: the wardrobe (every item and body part they drew, imported or
  took), saved outfits and saved looks. The server never receives any of it.
- **On the server, with the NPC**: what she wears, and nothing else: her body and the slots of her four
  occasions, each part named by its pixels, with those parts' pixels in the world's part store (ADR 018).
  Her four occasions are kept because each client switches her outfit by itself (section 3), and the
  player who dressed her may not be online when she takes a bath.
- Saving an NPC sends exactly that: a part she does not wear is never uploaded.

### 5. The wardrobe: named items, shared by every NPC

The player's own items live on their computer, a library per slot, plus the body parts (skin, eyes).
Each item has a **name**, a **slot**, and its **picture**, shown as a thumbnail of an NPC wearing it.

- Any NPC can wear any item. Putting "Blue hoodie" on Felix is choosing it in Felix's Top slot.
- An item has its own stable id on this computer, kept in an index beside the files. Its name and its
  pixels can both change; it stays the same item.
- What the world receives does not change: when a look is saved, each item is sent as its pixels and
  named by them (ADR 018), so every player sees the same NPC and the server never needs the wardrobe.
- **Take into my wardrobe**: on any NPC the player can see, an item it wears can be copied into the
  player's own wardrobe (named "From Mia: top" until renamed). This is how friends share clothes.

### 6. Editing an item updates it everywhere, after asking

Redrawing "Blue hoodie" saves the new picture under the same item. Then:

- Saved outfits and saved looks name items by their id, so they wear the new version at once.
- The NPCs wearing the old version are found among those nearby that this player may dress, and the
  player is asked: **"3 NPCs wear Blue hoodie. Update them?"**, with Update all (the default), Only this
  one, and Not now. Updating saves each look in turn, at the server's pace.
- An NPC that was not nearby keeps the old version until its wardrobe is next opened, which says so and
  offers the same update. The index remembers which old pictures each item replaced, for this.

### 7. Saved outfits and saved looks

- A **saved outfit** is one occasion's slots under a name ("Mia's pyjamas"). It can be put into any
  occasion of any NPC: the pyjamas as Felix's Sleepwear.
- A **saved look** is a body and all four outfits ("Mia"): a whole character, to clone.
- Both can be renamed, replaced only after asking, and deleted after asking. Both stay on the player's
  computer (section 4): putting one on an NPC and pressing Save sends only what she then wears.

### 8. One screen, one Save

The wardrobe screen: the NPC on the left, wearing the tab that is open; tabs **Body, Everyday,
Sleepwear, Bathwear, Swimwear** across the top; under them, one row per slot, each a strip of
thumbnails (empty, as everyday, built-in items, then the player's own), with Draw new, Edit, Rename,
Duplicate and Delete for the chosen item. Saved outfits and saved looks, and Import, are on the same
screen.

There is one Save, and it dresses the NPC. Drawing an item, importing a skin or saving an outfit keeps
things on this computer and says so ("in your wardrobe: press Save to dress her"). Close asks before
throwing changes away.

### 9. Drawing for a slot

The drawing editor greys out what lies outside the slot's area (a top draws on the torso and arms) and
paints only inside it, so a top and a bottom from different drawings always fit together. A switch,
"paint anywhere", lifts that for the rare item that needs it, such as a long coat. Everything else in
ADR 018's editor stays.

### 10. Importing a skin

A downloaded skin nearly always comes fully dressed: under its clothes there is no body. So an import
goes in this order:

1. **Sort**, as ADR 020, with the clothes split by area: the torso, arms and their layers to **Top**, the
   legs to **Bottom**, the lowest four rows of the legs to **Shoes**. Hair stays hair. The import screen's
   tools gain these three owners.
2. **The body.** The skin layer is what is left: holes where the clothes were, filled with the skin tone
   and the built-in underclothes, so it already keeps ADR 017's rule. The player then finishes it in the
   drawing editor, with the sorted clothes shown faded over it, into the bare body with underclothes
   that this NPC will have.
3. **The items.** Hair, top, bottom, shoes (and anything moved to a hat or an accessory) become wardrobe
   items. Each is only its own pixels, worn over whatever body the NPC has: never over the original
   picture, which is not kept. The same top fits another NPC's body as it fits this one.

Saving puts the body parts and the items in the wardrobe, and the whole as a saved look; Save on the
main screen dresses the NPC.

### 11. Saved data

- **The NPC's look, version 2**: the body, and per occasion a map from slot to part. Loading version 1:
  clothes become Everyday's Full outfit, hair Everyday's Hair, bath wear Bathwear's Full outfit (empty
  stays the towel). Version 1 keeps its frozen fixture; version 2 gets one. A look from a newer build is
  written back untouched, as ADR 017 already requires.
- **The network message for a look** grows the same way; the protocol is bumped.
- **The wardrobe index** (`config/plastic_memories/appearance/wardrobe.json`, version 1): items (id,
  name, slot, file, the pixels' name now, the pictures it replaced), saved outfits and saved looks.
  On first use it adopts what is there: clothes parts become Full outfit items, hair parts Hair items,
  skin and eyes parts body parts, and `presets.json` saved looks. Nothing is deleted.
- **The world's part limits** (ADR 018) rise from 64 per player and 1,024 per world to 256 and 4,096,
  as one NPC can now wear up to 40 parts across its outfits (16 KB each: 64 MB for a full world store).

## Order

1. Look version 2, migration, protocol and drawing the slots, with the current screen mapping its
   clothes to the Full outfit. Nothing new to see yet; everything old still works.
2. Occasions: Swimwear and Sleepwear switching (Bathwear already does).
3. The wardrobe index and its adoption of today's parts and presets.
4. The wardrobe screen, with one Save; the old appearance screen retires.
5. Slot areas in the drawing editor; editing an item and the update question.
6. Saved outfits; Take into my wardrobe.
7. Import's top, bottom and shoes.

## Open questions

- Are the new part limits right for a server with many players?

## Consequences

- An NPC can wear up to four times as many parts; more to fetch the first time she is seen, each part
  still sent once and cached.
- Items keep a stable identity only on the computer that drew them. Another player's copy, taken with
  Take into my wardrobe, is a new item of theirs: editing it never changes the original.
- The appearance screen, part library and presets screen are replaced; the drawing editor and import
  screen stay, extended.
- The quick fixes stay useful until step 4 lands.
- A world's part store can reach 4,096 parts, about 64 MB, kept in memory and written as one file when it
  changes. If that proves slow on busy servers, the store is split by uploader; the limits stay.
