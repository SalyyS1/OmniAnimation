"""Generate the resource pack that hides the vanilla first-person weapon.

Why this exists
---------------
While a flex rig is applied, the wielder sees TWO weapons: the ModelEngine rig's
`ir_item` bone, and the vanilla item the client draws in first person. The vanilla one
cannot be removed from the server: the first-person hand is rendered from the client's
own inventory, not from entity-equipment packets, so `sendEquipmentChange` does not
touch it. The reference Ice Greatsword pack solves it the only way available — in the
resource pack, by zeroing the weapon model's `firstperson_*` display scale:

    "firstperson_righthand": {"scale": [0, 0, 0]}

That vendor model is a custom item (`STICK` + Model 200). Our categories match plain
vanilla materials, so the same override has to be applied to each configured material's
own item model instead.

What it writes
--------------
`assets/minecraft/models/item/<material>.json` per material listed under
`detect.materials` in config.yml, each one inheriting the vanilla look and hiding only
the first-person copy. Third person is left untouched, so other players still see the
real weapon in your hand.

Usage: python scripts/generate_hide_firstperson_hand_pack.py [--out DIR]
"""
from __future__ import annotations

import argparse
import json
import re
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CONFIG = ROOT / "src" / "main" / "resources" / "config.yml"
DEFAULT_OUT = ROOT / "assets" / "resourcepack" / "omnianimation-hide-firstperson-hand"

# Vanilla swords/axes are "handheld"; keeping the vanilla parent means the GUI icon,
# ground item and third-person hand all stay exactly as they were.
PARENT = "minecraft:item/handheld"

PACK_MCMETA = {
    "pack": {
        # 15 = 1.20.2. `supported_formats` keeps one file valid across the 1.21.x range
        # this plugin targets, so the pack does not need a rebuild per MC update.
        "pack_format": 15,
        "supported_formats": [15, 32767],
        "description": "OmniAnimation - hides the vanilla first-person weapon while a flex rig is active",
    }
}

HIDDEN = {"scale": [0, 0, 0]}


def configured_materials(config_text: str) -> list[str]:
    """Material ids from every `detect.materials.<category>: [...]` list in config.yml.

    Parsed with a regex rather than a YAML dependency: this script is a build-time helper
    and the block it reads is a flat list-of-scalars, the one shape a regex handles safely.
    """
    block = re.search(r"^\s*materials:\s*$(.*?)^\S", config_text, re.M | re.S)
    region = block.group(1) if block else config_text
    materials: list[str] = []
    for line in region.splitlines():
        entry = re.match(r"\s*#?\s*\w+:\s*\[(.+)\]\s*$", line)
        if not entry or line.lstrip().startswith("#"):
            continue
        for name in entry.group(1).split(","):
            name = name.strip().lower()
            if name and name not in materials:
                materials.append(name)
    return materials


def item_model(material: str) -> dict:
    return {
        "parent": PARENT,
        "textures": {"layer0": f"minecraft:item/{material}"},
        # Only the two first-person transforms are overridden; every other context
        # inherits from the vanilla parent untouched.
        "display": {
            "firstperson_righthand": HIDDEN,
            "firstperson_lefthand": HIDDEN,
        },
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT)
    args = parser.parse_args()

    materials = configured_materials(CONFIG.read_text(encoding="utf-8"))
    if not materials:
        raise SystemExit(f"ERROR: no materials found under detect.materials in {CONFIG}")

    models = args.out / "assets" / "minecraft" / "models" / "item"
    if args.out.exists():
        shutil.rmtree(args.out)
    models.mkdir(parents=True)

    (args.out / "pack.mcmeta").write_text(json.dumps(PACK_MCMETA, indent=2), encoding="utf-8")
    for material in materials:
        (models / f"{material}.json").write_text(
            json.dumps(item_model(material), indent=2), encoding="utf-8"
        )

    print(f"OK: wrote pack to {args.out.relative_to(ROOT)}")
    print(f"materials ({len(materials)}): {', '.join(materials)}")
    print("Merge this pack with the ModelEngine-generated pack; ME's pack must load too.")


if __name__ == "__main__":
    main()
