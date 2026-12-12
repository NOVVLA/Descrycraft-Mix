"""Check the 26.3 recipe, item-display and workbench mining resources."""

import json
from pathlib import Path
import re


ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / "src/main/resources"
ASSETS = RESOURCES / "assets/descrycraft"


def main():
    registry = (ROOT / "src/main/java/dev/descrycraft/descrycraft/registry/ModItems.java").read_text(
        encoding="utf-8"
    )
    items = set(re.findall(r'ITEMS\.register\w*\("([a-z0-9_]+)"', registry))
    assert items, "No registered items found"
    for name in sorted(items):
        definition = json.loads((ASSETS / "items" / f"{name}.json").read_text())
        display = definition["model"]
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
    block = json.loads((ASSETS / "models/block/launch_box.json").read_text())
    for texture in block["textures"].values():
        assert (ASSETS / "textures" / (texture.split(":")[1] + ".png")).is_file()
    assert json.loads((ASSETS / "blockstates/launch_box.json").read_text())["variants"][""]["model"] == "descrycraft:block/launch_box"
    print(f"Verified {len(items)} item definitions, {len(recipes)} recipes, launch box resources and mining tags")


if __name__ == "__main__":
    main()
