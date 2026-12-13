"""Check the 26.3 recipe, item-display and workbench mining resources."""

import json
from itertools import combinations
from pathlib import Path
import re


ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / "src/main/resources"
ASSETS = RESOURCES / "assets/descrycraft"


def check_rack(mesh):
    planes = {"west": (0, "from"), "east": (0, "to"), "down": (1, "from"),
              "up": (1, "to"), "north": (2, "from"), "south": (2, "to")}
    for a, b in combinations(mesh["elements"], 2):
        if a.get("rotation") != b.get("rotation"):
            continue
        for face in a["faces"].keys() & b["faces"].keys():
            axis, edge = planes[face]
            if a[edge][axis] == b[edge][axis]:
                assert any(max(a["from"][i], b["from"][i]) >= min(a["to"][i], b["to"][i])
                           for i in range(3) if i != axis), (a["name"], b["name"], face)


def main():
    registry = (ROOT / "src/main/java/dev/descrycraft/descrycraft/registry/ModItems.java").read_text(
        encoding="utf-8"
    )
    items = set(re.findall(r'ITEMS\.register\w*\("([a-z0-9_]+)"', registry))
    assert items, "No registered items found"
    for name in sorted(items):
        definition = json.loads((ASSETS / "items" / f"{name}.json").read_text())
        display = definition["model"]
        if name == "patrol_rifle":
            assert display["property"] == "minecraft:has_component" and display["component"] == "descrycraft:bayonet"
            assert display["on_true"]["model"] == "descrycraft:item/patrol_fixed"
            display = display["on_false"]
        if name in ("attack_drone", "recon_drone"):
            assert display["type"] == "minecraft:select"
            assert display["property"] == "minecraft:display_context"
            case, = display["cases"]
            assert set(case["when"]) == {
                f"{view}person_{hand}hand" for view in ("first", "third") for hand in ("left", "right")
            }
            assert case["model"] == {
                "type": "minecraft:special", "base": "descrycraft:item/held_drone",
                "model": {"type": "descrycraft:held_drone"},
            }
            held = json.loads((ASSETS / "models/item/held_drone.json").read_text())
            assert {"firstperson_righthand", "thirdperson_righthand"} <= held["display"].keys()
            display = display["fallback"]
        assert display["type"] == "minecraft:model", name
        model = display["model"]
        assert model == f"descrycraft:item/{name}", name
        assert (ASSETS / "models/item" / f"{name}.json").is_file(), name

    scope = json.loads((ASSETS / "models/item/periscope.json").read_text())
    parts = {part["name"]: part for part in scope["elements"]}
    for part in scope["elements"]:
        for lo, hi in zip(part["from"], part["to"]):
            assert -16 <= lo < hi <= 32, part
        for face in part["faces"].values():
            assert face["texture"].removeprefix("#") in scope["textures"], face
    # Vanilla applies a 0.625 scale at the head. The player's eyes are 0.18 below the crown.
    def height(name):
        part = parts[name]
        return (part["from"][1] + part["to"][1]) * 0.5
    span = (height("objective") - height("eyepiece")) * scope["display"]["head"]["scale"][1] * 0.625 / 16
    assert abs(span - 2.68) < 0.02, "Scope model and elevated camera disagree"
    for language in ("en_us", "zh_cn"):
        keys = json.loads((ASSETS / "lang" / f"{language}.json").read_text(encoding="utf-8"))
        for camera in ("copper_camera", "field_camera"):
            assert f"block.descrycraft.{camera}" in keys
        assert "block.descrycraft.server" in keys
        for item in ("periscope", "lure_module", "compute_module"):
            assert f"item.descrycraft.{item}" in keys and f"item.descrycraft.{item}.desc" in keys

    recipes = list((RESOURCES / "data/descrycraft/recipe").glob("*.json"))
    for path in recipes:
        recipe = json.loads(path.read_text())
        assert recipe["type"] == "minecraft:crafting_shaped", path
        assert recipe["key"], path
        for ingredient in recipe["key"].values():
            assert isinstance(ingredient, str), f"{path.name} uses a legacy ingredient"
            assert ":" in ingredient, path
            if ingredient.startswith("descrycraft:"):
                assert ingredient.removeprefix("descrycraft:") in items, path
        symbols = set("".join(recipe["pattern"])) - {" "}
        assert symbols == set(recipe["key"]), path
        assert recipe["result"]["id"].removeprefix("descrycraft:") in items, path

    tag = json.loads(
        (RESOURCES / "data/minecraft/tags/block/mineable/pickaxe.json").read_text()
    )
    assert not tag.get("replace", False), "Mining tag must preserve other blocks"
    assert "descrycraft:module_workbench" in tag["values"]
    assert "descrycraft:launch_box" in tag["values"]
    assert "descrycraft:livens_rack" in tag["values"]
    rack = json.loads((ASSETS / "blockstates/livens_rack.json").read_text())["variants"]
    assert len(rack) == 8
    for i, facing in enumerate(("north", "east", "south", "west")):
        for loaded, model_name in (("true", "livens_loaded"), ("false", "livens_rack")):
            variant = rack[f"facing={facing},loaded={loaded}"]
            assert variant["model"] == f"descrycraft:block/{model_name}" and variant["y"] == 90 * i
    for path in ("block/livens_loaded", "block/livens_rack", "item/patrol_rifle", "item/committee_ammo",
                 "item/patrol_body", "item/patrol_bolt", "item/patrol_case", "item/patrol_round",
                 "item/patrol_bayonet", "item/patrol_fixed"):
        mesh = json.loads((ASSETS / "models" / f"{path}.json").read_text())
        if path.startswith("block/livens_"):
            check_rack(mesh)
        if path.startswith("item/patrol_"):
            definition = json.loads((ASSETS / "items" / f"{path[5:]}.json").read_text())
            base = definition["model"]
            assert base.get("on_false", base)["model"] == "descrycraft:" + path
            for texture in mesh["textures"].values():
                assert (ASSETS / "textures" / (texture.split(":")[1] + ".png")).is_file()
        for part in mesh["elements"]:
            assert all(-16 <= a < b <= 32 for a, b in zip(part["from"], part["to"])), part
            assert all(face["texture"].removeprefix("#") in mesh["textures"] for face in part["faces"].values())
    assert (ASSETS / "textures/item/s22_bayonet.png").is_file()
    for name in ("fix_bayonet", "bayonet_charge"):
        advancement = json.loads((RESOURCES / f"data/descrycraft/advancement/adventure/{name}.json").read_text())
        assert advancement["criteria"]["done"]["trigger"] == "minecraft:impossible"
    assert "descrycraft:server" in tag["values"]
    assert json.loads((ASSETS / "blockstates/server.json").read_text())["variants"][""]["model"] == "descrycraft:block/server"
    assert (RESOURCES / "data/descrycraft/loot_table/blocks/server.json").is_file()
    for camera, size in (("copper_camera", 8), ("field_camera", 16)):
        assert f"descrycraft:{camera}" in tag["values"]
        variants = json.loads((ASSETS / "blockstates" / f"{camera}.json").read_text())["variants"]
        assert set(variants) == {"facing=" + face for face in ("up", "down", "north", "south", "east", "west")}
        assert all(v["model"] == f"descrycraft:block/{camera}" for v in variants.values())
        model = json.loads((ASSETS / "models/block" / f"{camera}.json").read_text())
        for axis in range(3):
            lo = min(part["from"][axis] for part in model["elements"])
            hi = max(part["to"][axis] for part in model["elements"])
            assert hi - lo == size, (camera, axis)
        for texture in model["textures"].values():
            if texture.startswith("descrycraft:"):
                assert (ASSETS / "textures" / (texture.split(":")[1] + ".png")).is_file()
    block = json.loads((ASSETS / "models/block/launch_box.json").read_text())
    for texture in block["textures"].values():
        assert (ASSETS / "textures" / (texture.split(":")[1] + ".png")).is_file()
    assert json.loads((ASSETS / "blockstates/launch_box.json").read_text())["variants"][""]["model"] == "descrycraft:block/launch_box"
    print(f"Verified {len(items)} item definitions, {len(recipes)} recipes, camera models, launch box resources and mining tags")


if __name__ == "__main__":
    main()
