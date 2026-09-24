"""Writes GeckoLib geometry for a player-shaped NPC: the vanilla player's boxes and skin layout.

Box UVs are the player model's texture offsets, so any 64x64 skin (Steve, Alex, or a player's own)
fits without new modelling. Wide arms are 4 pixels, slim arms 3; everything else is shared.
"""
import json, sys

def cube(origin, size, uv, inflate=0.0):
    c = {"origin": origin, "size": size, "uv": uv}
    if inflate:
        c["inflate"] = inflate
    return c

def geometry(slim):
    arm = 3 if slim else 4
    right_arm_x = -4 - arm
    # Slim arms hang half a pixel lower than wide ones, as the player model's do.
    arm_y = 11.5 if slim else 12
    bones = [
        {"name": "root", "pivot": [0, 0, 0]},
        {"name": "body", "parent": "root", "pivot": [0, 24, 0], "cubes": [
            cube([-4, 12, -2], [8, 12, 4], [16, 16]), cube([-4, 12, -2], [8, 12, 4], [16, 32], 0.25)]},
        {"name": "head", "parent": "body", "pivot": [0, 24, 0], "cubes": [
            cube([-4, 24, -4], [8, 8, 8], [0, 0]), cube([-4, 24, -4], [8, 8, 8], [32, 0], 0.5)]},
        {"name": "right_arm", "parent": "body", "pivot": [-5, 22 if not slim else 21.5, 0], "cubes": [
            cube([right_arm_x, arm_y, -2], [arm, 12, 4], [40, 16]), cube([right_arm_x, arm_y, -2], [arm, 12, 4], [40, 32], 0.25)]},
        {"name": "left_arm", "parent": "body", "pivot": [5, 22 if not slim else 21.5, 0], "cubes": [
            cube([4, arm_y, -2], [arm, 12, 4], [32, 48]), cube([4, arm_y, -2], [arm, 12, 4], [48, 48], 0.25)]},
        # The chest (ADR 017): an empty bone, pivoting where the chest meets the torso. Its two wedges are
        # built in code (client/entity/ChestShape), as a model file can only hold boxes. Hidden unless chosen.
        {"name": "chest", "parent": "body", "pivot": [0, 20.5, -2]},
        # Where held items are drawn: the end of each arm, where the fist is.
        {"name": "right_hand", "parent": "right_arm", "pivot": [right_arm_x + arm / 2, arm_y + 1, 0]},
        {"name": "left_hand", "parent": "left_arm", "pivot": [4 + arm / 2, arm_y + 1, 0]},
        {"name": "right_leg", "parent": "root", "pivot": [-1.9, 12, 0], "cubes": [
            cube([-3.9, 0, -2], [4, 12, 4], [0, 16]), cube([-3.9, 0, -2], [4, 12, 4], [0, 32], 0.25)]},
        {"name": "left_leg", "parent": "root", "pivot": [1.9, 12, 0], "cubes": [
            cube([-0.1, 0, -2], [4, 12, 4], [16, 48]), cube([-0.1, 0, -2], [4, 12, 4], [0, 48], 0.25)]},
    ]
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry.plastic_memories.npc_" + ("slim" if slim else "wide"),
                        "texture_width": 64, "texture_height": 64,
                        "visible_bounds_width": 2, "visible_bounds_height": 3, "visible_bounds_offset": [0, 1.5, 0]},
        "bones": bones}]}

out = sys.argv[1]
for slim in (False, True):
    with open(f"{out}/npc_{'slim' if slim else 'wide'}.geo.json", "w") as f:
        json.dump(geometry(slim), f, indent=2)
print("ok")
