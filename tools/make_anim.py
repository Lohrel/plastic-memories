"""Starter animations for the NPC, in the Bedrock format GeckoLib reads. Placeholders by design:
real ones are made in Blockbench and replace this file for file.

Keyframes use catmull-rom interpolation, so motion flows through them instead of snapping.
"""
import json, math, sys

def curve(times_values):
    # GeckoLib reads lerp_mode only beside "post" (the Bedrock form Blockbench writes), not beside "vector".
    return {f"{t:g}": {"post": v, "lerp_mode": "catmullrom"} for t, v in times_values}

def cycle(period, steps, fn):
    """Keyframes for one loop of fn(phase) with phase 0..2pi, closed at both ends."""
    return curve([(round(period * i / steps, 4), fn(2 * math.pi * i / steps)) for i in range(steps + 1)])

def r(v):
    return [round(x, 2) for x in v]

walk_period = 1.0
animations = {
    # A slow breath: arms sway a touch, the body rises and falls by a fraction of a pixel.
    "animation.npc.idle": {"loop": True, "animation_length": 4.0, "bones": {
        "right_arm": {"rotation": cycle(4.0, 4, lambda a: r([0, 0, 2 + 2 * math.sin(a)]))},
        "left_arm": {"rotation": cycle(4.0, 4, lambda a: r([0, 0, -2 - 2 * math.sin(a)]))},
        "body": {"position": cycle(4.0, 4, lambda a: r([0, 0.15 * math.sin(a), 0]))},
    }},
    # Legs and arms on a sine, the body bobbing twice a stride and leaning slightly into the walk.
    "animation.npc.walk": {"loop": True, "animation_length": walk_period, "bones": {
        "right_leg": {"rotation": cycle(walk_period, 8, lambda a: r([35 * math.sin(a), 0, 0]))},
        "left_leg": {"rotation": cycle(walk_period, 8, lambda a: r([-35 * math.sin(a), 0, 0]))},
        "right_arm": {"rotation": cycle(walk_period, 8, lambda a: r([-30 * math.sin(a), 0, 3]))},
        "left_arm": {"rotation": cycle(walk_period, 8, lambda a: r([30 * math.sin(a), 0, -3]))},
        "body": {"rotation": cycle(walk_period, 8, lambda a: r([3, 2 * math.sin(a), 0])),
                 "position": cycle(walk_period, 8, lambda a: r([0, 0.6 * abs(math.sin(a)), 0]))},
    }},
    # Sitting on the ground: hips down to the floor, legs out in front.
    "animation.npc.sit": {"loop": True, "animation_length": 1.0, "bones": {
        "root": {"position": {"0": [0, -11, 0]}},
        "right_leg": {"rotation": {"0": [-85, 8, 0]}},
        "left_leg": {"rotation": {"0": [-85, -8, 0]}},
        "right_arm": {"rotation": {"0": [-20, 0, 5]}},
        "left_arm": {"rotation": {"0": [-20, 0, -5]}},
    }},
    "animation.npc.wave": {"loop": False, "animation_length": 1.6, "bones": {
        "right_arm": {"rotation": curve([(0, [0, 0, 0]), (0.25, [-160, 0, 20]), (0.5, [-160, 0, -10]),
                                         (0.75, [-160, 0, 20]), (1.0, [-160, 0, -10]), (1.25, [-160, 0, 20]),
                                         (1.6, [0, 0, 0])])},
    }},
    # Both arms around the other person, drawn in close.
    "animation.npc.hug": {"loop": "hold_on_last_frame", "animation_length": 0.5, "bones": {
        "right_arm": {"rotation": curve([(0, [0, 0, 0]), (0.5, [-85, -40, -10])])},
        "left_arm": {"rotation": curve([(0, [0, 0, 0]), (0.5, [-85, 40, 10])])},
        "body": {"rotation": curve([(0, [0, 0, 0]), (0.5, [5, 0, 0])])},
    }},
    # Leaning in, hands on the other's shoulders, head tilted.
    "animation.npc.kiss": {"loop": "hold_on_last_frame", "animation_length": 0.6, "bones": {
        "right_arm": {"rotation": curve([(0, [0, 0, 0]), (0.6, [-70, -15, 0])])},
        "left_arm": {"rotation": curve([(0, [0, 0, 0]), (0.6, [-70, 15, 0])])},
        "body": {"rotation": curve([(0, [0, 0, 0]), (0.6, [12, 0, 0])])},
        "head": {"rotation": curve([(0, [0, 0, 0]), (0.6, [8, 0, 12])])},
    }},
    # The hand going to the mouth and back, for as long as the meal lasts.
    "animation.npc.eat": {"loop": True, "animation_length": 1.2, "bones": {
        "right_arm": {"rotation": curve([(0, [-40, 10, 0]), (0.4, [-110, 25, 0]), (0.7, [-110, 25, 0]),
                                         (1.2, [-40, 10, 0])])},
    }},
    # One swing of the right arm: an axe into a tree, a hand into a chest.
    "animation.npc.swing": {"loop": False, "animation_length": 0.3, "bones": {
        "right_arm": {"rotation": curve([(0, [0, 0, 0]), (0.1, [-120, 10, 0]), (0.3, [0, 0, 0])])},
        "body": {"rotation": curve([(0, [0, 0, 0]), (0.1, [0, -15, 0]), (0.3, [0, 0, 0])])},
    }},
    # The same with the left arm, for work done with both hands in turn (washing, scrubbing).
    "animation.npc.swing_left": {"loop": False, "animation_length": 0.3, "bones": {
        "left_arm": {"rotation": curve([(0, [0, 0, 0]), (0.1, [-120, -10, 0]), (0.3, [0, 0, 0])])},
        "body": {"rotation": curve([(0, [0, 0, 0]), (0.1, [0, 15, 0]), (0.3, [0, 0, 0])])},
    }},
}
with open(f"{sys.argv[1]}/npc.animation.json", "w") as f:
    json.dump({"format_version": "1.8.0", "animations": animations}, f, indent=2)
print("ok")
