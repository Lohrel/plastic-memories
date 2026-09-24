"""Placeholder appearance parts for our NPC (ADR 017): 64x64 PNGs in the player-skin layout.

Simple generated pixel art, meant to be replaced by drawn parts file for file. Every base skin has
underclothes painted in, which is a rule, not a style choice: taking the clothes layer off (a bath)
never shows more than a swimsuit would.

    python3 tools/make_parts.py src/main/resources/assets/plastic_memories/textures/npc
"""
import random
import sys
from pathlib import Path

from PIL import Image

# The player model's boxes: (u, v, width, height, depth) of each part's texture area.
HEAD, HAT = (0, 0, 8, 8, 8), (32, 0, 8, 8, 8)
BODY, JACKET = (16, 16, 8, 12, 4), (16, 32, 8, 12, 4)
R_ARM, R_SLEEVE = (40, 16, 4, 12, 4), (40, 32, 4, 12, 4)
L_ARM, L_SLEEVE = (32, 48, 4, 12, 4), (48, 48, 4, 12, 4)
R_LEG, R_PANTS = (0, 16, 4, 12, 4), (0, 32, 4, 12, 4)
L_LEG, L_PANTS = (16, 48, 4, 12, 4), (0, 48, 4, 12, 4)
LIMBS = [R_ARM, L_ARM, R_LEG, L_LEG]


def faces(box):
    """Each face of a box as (name, x, y, width, height) in texture pixels."""
    u, v, w, h, d = box
    return [("top", u + d, v, w, d), ("bottom", u + d + w, v, w, d), ("right", u, v + d, d, h),
            ("front", u + d, v + d, w, h), ("left", u + d + w, v + d, d, h), ("back", u + d + w + d, v + d, w, h)]


def shade(colour, rng, spread=10):
    """A colour nudged a little, so a flat area reads as pixel art rather than paint."""
    return tuple(max(0, min(255, c + rng.randint(-spread, spread))) for c in colour) + (255,)


def paint(img, box, colour, rng, rows=None, sides=("top", "bottom", "right", "front", "left", "back"), spread=10):
    """Paints a box's faces; `rows` limits the side faces to a band of rows, counted from the top."""
    for name, x, y, w, h in faces(box):
        if name not in sides:
            continue
        top, bottom = (0, h) if rows is None or name in ("top", "bottom") else rows
        if rows is not None and name in ("top", "bottom"):
            if (name == "top" and rows[0] > 0) or (name == "bottom" and rows[1] < h):
                continue
        for py in range(y + top, y + min(bottom, h)):
            for px in range(x, x + w):
                img.putpixel((px, py), shade(colour, rng, spread))


def blank():
    return Image.new("RGBA", (64, 64), (0, 0, 0, 0))


SKIN_TONES = {"light": (236, 200, 170), "tan": (205, 160, 120), "medium": (160, 110, 75), "dark": (100, 65, 45)}


def skin(tone):
    rng = random.Random(tone)
    img = blank()
    for box in [HEAD, BODY] + LIMBS:
        paint(img, box, SKIN_TONES[tone], rng, spread=6)
    # Mouth: a darker line low on the face.
    for px in (11, 12):
        img.putpixel((px, 14), shade(tuple(int(c * 0.7) for c in SKIN_TONES[tone]), rng, 4))
    under = (70, 72, 80)
    # A band over the chest and shorts over the hips and the tops of the legs: always painted in.
    paint(img, BODY, under, rng, rows=(2, 6), sides=("front", "back", "left", "right"))
    paint(img, BODY, under, rng, rows=(9, 12), sides=("front", "back", "left", "right"))
    for leg in (R_LEG, L_LEG):
        paint(img, leg, under, rng, rows=(0, 3), sides=("front", "back", "left", "right", "top"))
    return img


EYE_COLOURS = {"brown": (90, 55, 30), "blue": (60, 110, 200), "green": (60, 140, 70), "grey": (120, 125, 130)}


def eyes(colour):
    rng = random.Random(colour)
    img = blank()
    white = (240, 240, 240, 255)
    # The face is x 8..15, y 8..15; eyes sit on the fourth row down, white outside, colour inside.
    for x, value in ((9, white), (10, shade(EYE_COLOURS[colour], rng, 4)),
                     (13, shade(EYE_COLOURS[colour], rng, 4)), (14, white)):
        img.putpixel((x, 12), value)
    return img


HAIR = {"short_brown": ((95, 60, 35), "short"), "long_black": ((30, 28, 32), "long"),
        "bun_red": ((150, 55, 30), "bun"), "bob_blonde": ((225, 190, 110), "bob")}


def hair(name):
    colour, style = HAIR[name]
    rng = random.Random(name)
    img = blank()
    paint(img, HEAD, colour, rng, sides=("top",))
    paint(img, HEAD, colour, rng, rows=(0, {"short": 4, "long": 8, "bun": 5, "bob": 6}[style]), sides=("back",))
    paint(img, HEAD, colour, rng, rows=(0, {"short": 2, "long": 7, "bun": 3, "bob": 6}[style]), sides=("left", "right"))
    paint(img, HEAD, colour, rng, rows=(0, 1), sides=("front",))
    if style in ("long", "bob", "bun"):
        # Volume on the outer layer.
        paint(img, HAT, colour, rng, sides=("top",))
        paint(img, HAT, colour, rng, rows=(0, 8 if style == "long" else 4), sides=("back", "left", "right"))
    if style == "long":
        paint(img, BODY, colour, rng, rows=(0, 5), sides=("back",))
    return img


CLOTHES = {"tunic": (70, 110, 150), "dress": (170, 70, 90), "overalls": (60, 90, 140), "robe": (110, 80, 140)}


def clothes(name):
    colour = CLOTHES[name]
    rng = random.Random(name)
    img = blank()
    if name == "tunic":
        paint(img, BODY, colour, rng)
        for arm in (R_ARM, L_ARM):
            paint(img, arm, colour, rng, rows=(0, 4), sides=("front", "back", "left", "right", "top"))
        paint(img, JACKET, tuple(int(c * 0.8) for c in colour), rng, rows=(10, 11), sides=("front", "back", "left", "right"))
    elif name == "dress":
        paint(img, BODY, colour, rng)
        for leg in (R_LEG, L_LEG):
            paint(img, leg, colour, rng, rows=(0, 8), sides=("front", "back", "left", "right", "top"))
        for arm in (R_ARM, L_ARM):
            paint(img, arm, colour, rng, rows=(0, 3), sides=("front", "back", "left", "right", "top"))
    elif name == "overalls":
        paint(img, BODY, (200, 190, 170), rng)
        paint(img, BODY, colour, rng, rows=(5, 12), sides=("front", "back", "left", "right", "bottom"))
        for strap_x in (21, 26):
            for y in range(20, 26):
                img.putpixel((strap_x, y), shade(colour, rng))
        for leg in (R_LEG, L_LEG):
            paint(img, leg, colour, rng, rows=(0, 11), sides=("front", "back", "left", "right", "top"))
    elif name == "robe":
        # Long sleeves that stop two rows short, so a whole hand shows rather than a line of skin; and
        # down to the ground.
        paint(img, BODY, colour, rng)
        for arm in (R_ARM, L_ARM):
            paint(img, arm, colour, rng, rows=(0, 10), sides=("front", "back", "left", "right", "top"))
        for leg in (R_LEG, L_LEG):
            paint(img, leg, colour, rng, sides=("front", "back", "left", "right", "top"))
    return img


def towel():
    rng = random.Random("towel")
    img = blank()
    paint(img, BODY, (235, 235, 230), rng, rows=(2, 12), sides=("front", "back", "left", "right"))
    for leg in (R_LEG, L_LEG):
        paint(img, leg, (235, 235, 230), rng, rows=(0, 4), sides=("front", "back", "left", "right", "top"))
    return img


def main():
    out = Path(sys.argv[1])
    for layer, names, make in (("skin", SKIN_TONES, skin), ("eyes", EYE_COLOURS, eyes),
                               ("hair", HAIR, hair), ("clothes", CLOTHES, clothes)):
        (out / layer).mkdir(parents=True, exist_ok=True)
        for name in names:
            make(name).save(out / layer / f"{name}.png")
    towel().save(out / "clothes" / "towel.png")
    print("ok")


if __name__ == "__main__":
    main()
