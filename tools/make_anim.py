"""Starter animations for the NPC, in the Bedrock format GeckoLib reads. Placeholders by design:
real ones are made in Blockbench and replace these file for file."""
import json, sys

def rot(frames):
    return {"rotation": {f"{t:g}": v for t, v in frames}}

animations = {
    # A slow sway, so a standing NPC does not look switched off.
    "animation.npc.idle": {"loop": True, "animation_length": 4.0, "bones": {
        "right_arm": rot([(0, [0, 0, 2]), (2, [0, 0, 4]), (4, [0, 0, 2])]),
        "left_arm": rot([(0, [0, 0, -2]), (2, [0, 0, -4]), (4, [0, 0, -2])]),
        # No head keys: the head follows where the NPC looks, which would overwrite them anyway.
    }},
    # Arms swing against the legs, as the vanilla player's do.
    "animation.npc.walk": {"loop": True, "animation_length": 1.0, "bones": {
        "right_leg": rot([(0, [30, 0, 0]), (0.5, [-30, 0, 0]), (1, [30, 0, 0])]),
        "left_leg": rot([(0, [-30, 0, 0]), (0.5, [30, 0, 0]), (1, [-30, 0, 0])]),
        "right_arm": rot([(0, [-25, 0, 0]), (0.5, [25, 0, 0]), (1, [-25, 0, 0])]),
        "left_arm": rot([(0, [25, 0, 0]), (0.5, [-25, 0, 0]), (1, [25, 0, 0])]),
    }},
    # Sitting on the ground: hips down to the floor, legs out in front.
    "animation.npc.sit": {"loop": True, "animation_length": 1.0, "bones": {
        "root": {"position": {"0": [0, -11, 0]}},
        "right_leg": rot([(0, [-85, 8, 0])]),
        "left_leg": rot([(0, [-85, -8, 0])]),
        "right_arm": rot([(0, [-20, 0, 5])]),
        "left_arm": rot([(0, [-20, 0, -5])]),
    }},
    "animation.npc.wave": {"loop": False, "animation_length": 1.6, "bones": {
        "right_arm": rot([(0, [0, 0, 0]), (0.25, [-160, 0, 20]), (0.5, [-160, 0, -10]), (0.75, [-160, 0, 20]),
                          (1.0, [-160, 0, -10]), (1.25, [-160, 0, 20]), (1.6, [0, 0, 0])]),
    }},
    # Arms forward and in, held while the hug lasts.
    "animation.npc.hug": {"loop": "hold_on_last_frame", "animation_length": 0.4, "bones": {
        "right_arm": rot([(0, [0, 0, 0]), (0.4, [-80, -25, 0])]),
        "left_arm": rot([(0, [0, 0, 0]), (0.4, [-80, 25, 0])]),
    }},
}
with open(f"{sys.argv[1]}/npc.animation.json", "w") as f:
    json.dump({"format_version": "1.8.0", "animations": animations}, f, indent=2)
print("ok")
