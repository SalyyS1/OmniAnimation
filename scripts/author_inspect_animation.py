"""Author the 'inspect' (sword-viewing) animation into flex_greatsword.bbmodel.

The move, as requested: left arm rises in front, the right hand slides the blade up
along the left forearm, rolls the blade to the right, presents it out in front of the
face, then rolls it left and right so both faces of the blade are visible.

Why generate instead of hand-editing the bbmodel: every pose is expressed as a *delta*
from the rig's own `hold` end-pose, which is read out of the file at build time. That
keeps the inspect move anatomically consistent with the pose ModelEngine is already
blending out of, and it survives edits to `hold` in Blockbench.

Idempotent: re-running replaces any existing 'inspect' animation.

Usage: python scripts/author_inspect_animation.py
"""
from __future__ import annotations

import json
import uuid
from pathlib import Path

MODEL = Path(__file__).resolve().parent.parent / "assets" / "modelengine" / "flex_greatsword.bbmodel"
ANIM_NAME = "inspect"
BASE_ANIM = "hold"
LENGTH = 3.4

RIGHT_ARM = "limb[type=right_arm]_right_arm"
LEFT_ARM = "limb[type=left_arm]_left_arm"
RIGHT_FOREARM = "limb[type=right_forearm]_right_forearm"
LEFT_FOREARM = "limb[type=left_forearm]_left_forearm"
ITEM = "ir_item"

# Fallback pose used when `hold` does not key a channel for a bone at all.
NEUTRAL = {"rotation": (0.0, 0.0, 0.0), "position": (0.0, 0.0, 0.0)}

# (time, rotation delta, position delta) per bone, in Blockbench units:
# rotation degrees, position pixels (1 pixel = 1/16 block).
#
# t=0.00  hold pose (blend-in point)
# t=0.45  left arm up in front, sword lifted toward it
# t=0.95  blade meets the left forearm, roll starts
# t=1.45  blade slides up along the forearm, rolled 90 deg
# t=1.95  presented out in front of the face
# t=2.45  rolled left  (view face A)
# t=2.95  rolled right (view face B)
# t=3.40  back to the hold pose
KEYS: dict[str, list[tuple[float, tuple[float, float, float], tuple[float, float, float]]]] = {
    RIGHT_ARM: [
        (0.00, (0, 0, 0), (0, 0, 0)),
        (0.45, (-25, 10, 0), (0, 3, -2)),
        (0.95, (-45, 25, 10), (-3, 5, -3)),
        (1.45, (-50, 5, 15), (-1, 6, -6)),
        (1.95, (-70, -10, 0), (1, 7, -9)),
        (2.45, (-70, -10, 0), (1, 7, -9)),
        (2.95, (-70, -10, 0), (1, 7, -9)),
        (3.40, (0, 0, 0), (0, 0, 0)),
    ],
    RIGHT_FOREARM: [
        (0.00, (0, 0, 0), (0, 0, 0)),
        (0.95, (-15, 0, 0), (0, 0, 0)),
        (1.95, (-20, 0, 0), (0, 0, 0)),
        (2.95, (-20, 0, 0), (0, 0, 0)),
        (3.40, (0, 0, 0), (0, 0, 0)),
    ],
    LEFT_ARM: [
        (0.00, (0, 0, 0), (0, 0, 0)),
        (0.45, (-60, -20, 10), (0, 2, -4)),
        (0.95, (-70, -25, 15), (0, 3, -5)),
        (1.45, (-55, -20, 10), (0, 2, -4)),
        (1.95, (-30, -10, 5), (0, 1, -2)),
        (2.95, (-30, -10, 5), (0, 1, -2)),
        (3.40, (0, 0, 0), (0, 0, 0)),
    ],
    LEFT_FOREARM: [
        (0.00, (0, 0, 0), (0, 0, 0)),
        (0.45, (-25, 0, 0), (0, 0, 0)),
        (1.45, (-30, 0, 0), (0, 0, 0)),
        (1.95, (-15, 0, 0), (0, 0, 0)),
        (2.95, (-15, 0, 0), (0, 0, 0)),
        (3.40, (0, 0, 0), (0, 0, 0)),
    ],
    # The item bone sits at rot x=-90, so its local Y runs along the blade: rolling Y
    # spins the blade about its own long axis, which is what "xem kiếm" needs.
    ITEM: [
        (0.00, (0, 0, 0), (0, 0, 0)),
        (0.95, (0, 45, 0), (0, 0, 0)),
        (1.45, (0, 90, 0), (0, 0, 0)),
        (1.95, (0, 90, 0), (0, 0, 0)),
        (2.45, (0, 20, 0), (0, 0, 0)),
        (2.95, (0, 160, 0), (0, 0, 0)),
        (3.40, (0, 0, 0), (0, 0, 0)),
    ],
}


def group_uuid(data: dict, name: str) -> str:
    for group in data["groups"]:
        if group.get("name") == name:
            return group["uuid"]
    raise SystemExit(f"ERROR: bone '{name}' not found in groups")


def base_pose(anim: dict, bone_uuid: str) -> dict[str, tuple[float, float, float]]:
    """Last keyed value per channel for a bone in `anim` — the pose inspect blends from."""
    pose = dict(NEUTRAL)
    animator = anim.get("animators", {}).get(bone_uuid)
    if not isinstance(animator, dict):
        return pose
    for channel in ("rotation", "position"):
        frames = [k for k in animator.get("keyframes", []) if k.get("channel") == channel]
        if not frames:
            continue
        last = max(frames, key=lambda k: k.get("time", 0))
        point = last["data_points"][0]
        pose[channel] = tuple(float(point.get(axis, 0) or 0) for axis in ("x", "y", "z"))
    return pose


def keyframe(channel: str, time: float, value: tuple[float, float, float]) -> dict:
    return {
        "channel": channel,
        "data_points": [{axis: f"{component:.4f}" for axis, component in zip("xyz", value)}],
        "uuid": str(uuid.uuid4()),
        "time": round(time, 5),
        "color": -1,
        "interpolation": "catmullrom",
    }


def main() -> None:
    data = json.loads(MODEL.read_text(encoding="utf-8"))

    hold = next((a for a in data.get("animations", []) if a.get("name") == BASE_ANIM), None)
    if hold is None:
        raise SystemExit(f"ERROR: base animation '{BASE_ANIM}' not found")

    animators: dict[str, dict] = {}
    for bone_name, poses in KEYS.items():
        bone_uuid = group_uuid(data, bone_name)
        base = base_pose(hold, bone_uuid)
        frames = []
        for time, rotation_delta, position_delta in poses:
            frames.append(keyframe("rotation", time, tuple(
                base["rotation"][i] + rotation_delta[i] for i in range(3)
            )))
            frames.append(keyframe("position", time, tuple(
                base["position"][i] + position_delta[i] for i in range(3)
            )))
        animators[bone_uuid] = {
            "name": bone_name,
            "type": "bone",
            "rotation_global": False,
            "quaternion_interpolation": False,
            "keyframes": frames,
        }

    data["animations"] = [a for a in data.get("animations", []) if a.get("name") != ANIM_NAME]
    data["animations"].append({
        "uuid": str(uuid.uuid4()),
        "name": ANIM_NAME,
        # `once` + override: plays through and hands the pose back to `hold` underneath.
        "loop": "once",
        "override": True,
        "length": LENGTH,
        "snapping": 30,
        "selected": False,
        "group_name": "",
        "scope": 0,
        "anim_time_update": "",
        "blend_weight": "",
        "start_delay": "",
        "loop_delay": "",
        "animators": animators,
    })

    MODEL.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
    json.loads(MODEL.read_text(encoding="utf-8"))  # round-trip validation

    print(f"OK: wrote {ANIM_NAME} ({LENGTH}s) into {MODEL.name}")
    print("bones:", ", ".join(KEYS))
    print("animations:", [a["name"] for a in data["animations"]])


if __name__ == "__main__":
    main()
