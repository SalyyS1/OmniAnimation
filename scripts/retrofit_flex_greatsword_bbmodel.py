"""Retrofit the Ice Greatsword bbmodel into the generic 'flex_greatsword' category model.

Blockbench 4.12+ format: bones live in top-level `groups` (uuid+name), hierarchy in
`outliner` (uuid skeleton), cubes in `elements`.

Transformations:
- Rename bone weapon_Ice_Greatsword -> ir_item (uuid preserved, so every animation
  keyframe that moved the sword now moves the item bone) and delete its child cubes.
  ModelEngine's `ir_` tag makes it a cube-less ITEM bone rendering a runtime ItemStack.
- Rename animation attack_5 -> special; duplicate attack_1 -> flourish.
- Rename model to flex_greatsword.

Output: assets/modelengine/flex_greatsword.bbmodel (drop into plugins/ModelEngine/blueprints/).
"""
import json
import sys
import uuid
from pathlib import Path

SRC = Path(r"C:/Users/Salyyy/Downloads/Ice Greatsword 1.1/Ice Greatsword 1.1/MythicMobs/packs/ice greatsword/models/ice_greatsword.bbmodel")
DST = Path(__file__).resolve().parent.parent / "assets" / "modelengine" / "flex_greatsword.bbmodel"
WEAPON_GROUP = "weapon_Ice_Greatsword"
ITEM_BONE = "ir_item"


def find_node(nodes, target_uuid):
    """Find the outliner dict node for a group uuid."""
    for node in nodes:
        if isinstance(node, dict):
            if node.get("uuid") == target_uuid:
                return node
            found = find_node(node.get("children", []), target_uuid)
            if found:
                return found
    return None


def collect_descendant_elements(node, acc):
    """Collect element uuid strings under a node (recursing into child groups)."""
    for child in node.get("children", []):
        if isinstance(child, str):
            acc.add(child)
        elif isinstance(child, dict):
            collect_descendant_elements(child, acc)


def main():
    data = json.loads(SRC.read_text(encoding="utf-8"))

    data["name"] = "flex_greatsword"
    if "model_identifier" in data:
        data["model_identifier"] = "flex_greatsword"

    weapon = next((g for g in data["groups"] if g.get("name") == WEAPON_GROUP), None)
    if weapon is None:
        sys.exit(f"ERROR: group '{WEAPON_GROUP}' not found in groups list")
    weapon["name"] = ITEM_BONE

    node = find_node(data.get("outliner", []), weapon["uuid"])
    if node is None:
        sys.exit(f"ERROR: outliner node for '{WEAPON_GROUP}' not found")
    removed_elements: set[str] = set()
    collect_descendant_elements(node, removed_elements)
    node["children"] = []  # cube-less item bone; nested groups (none expected) dropped too

    before = len(data.get("elements", []))
    data["elements"] = [e for e in data.get("elements", []) if e.get("uuid") not in removed_elements]

    flourish_src = None
    for anim in data.get("animations", []):
        # animator display names carry the old bone name; refresh for the renamed bone
        animator = anim.get("animators", {}).get(weapon["uuid"])
        if isinstance(animator, dict) and animator.get("name") == WEAPON_GROUP:
            animator["name"] = ITEM_BONE
        if anim.get("name") == "attack_5":
            anim["name"] = "special"
        if anim.get("name") == "attack_1":
            flourish_src = anim
    if flourish_src is None:
        sys.exit("ERROR: attack_1 animation not found for flourish duplication")

    flourish = json.loads(json.dumps(flourish_src))
    flourish["name"] = "flourish"
    flourish["uuid"] = str(uuid.uuid4())
    data["animations"].append(flourish)

    DST.parent.mkdir(parents=True, exist_ok=True)
    DST.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
    json.loads(DST.read_text(encoding="utf-8"))  # round-trip validation

    print(f"OK: wrote {DST}")
    print(f"removed cubes={before - len(data['elements'])}; item bone uuid={weapon['uuid'][:8]}")
    print("animations:", [a["name"] for a in data["animations"]])


if __name__ == "__main__":
    main()
