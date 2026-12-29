"""Build MG15 game assets. Run with Python 3 and Pillow, then render_mg15_models.py.

Side references (catalogue entry 50, photos 1 and 2):
https://github.com/92alanc/weapons/tree/9bf12ac7a56b68c1f1052f6e4cc9de224c197158/feature-catalogue/src/ww1/assets/50
All pixels and cuboids are generated here. No photographic assets are embedded.
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "addons/observation-aiming/src/main/resources/assets/descryaiming"
PALETTE = {"steel": (75, 85, 94), "dark": (48, 57, 65), "shadow": (25, 30, 36),
           "edge": (124, 132, 135), "wood": (130, 65, 36), "brass": (194, 148, 76),
           "glass": (72, 145, 150)}
DISPLAY = {
    "gui": ([15, 248, 0], [0, 0, 0], .47),
    "ground": ([0, 0, 0], [0, 3, 0], .36),
    "fixed": ([0, 90, 0], [0, 0, 0], .49),
    "thirdperson_righthand": ([0, 0, 0], [0, 2, -4], .88),
    "thirdperson_lefthand": ([0, 0, 0], [0, 2, -4], .88),
    "firstperson_righthand": ([0, 0, 0], [0, 1, -6], .7),
    "firstperson_lefthand": ([0, 0, 0], [0, 1, -6], .7),
}


def textures():
    folder = ASSETS / "textures/block/mg15"
    folder.mkdir(parents=True, exist_ok=True)
    for name, rgb in PALETTE.items():
        rng = random.Random(name)
        image = Image.new("RGB", (32, 32))
        for y in range(32):
            for x in range(32):
                grain = math.sin(y * 2.7 + math.sin(x * .26 + y * .09) * 1.4)
                change = rng.randint(-5, 5) + grain * (15 if name == "wood" else 3)
                if name == "glass":
                    change += 48 if (x + y) % 32 in (8, 9, 13) else -y
                elif name != "wood" and y == 0:
                    change += rng.randint(6, 26)
                image.putpixel((x, y), tuple(max(0, min(255, round(c + change))) for c in rgb))
        image.save(folder / (name + ".png"))


def box(start, end, low, high, width, material="steel", x=0, tilt=0, axis="x"):
    """Measure length from the butt toward -Z. Item pivot = (8, 8, 8)."""
    lo = [8 + x - width / 2, low, 24 - end]
    hi = [8 + x + width / 2, high, 24 - start]
    faces = {}
    for side, u, v in (("north", 0, 1), ("south", 0, 1), ("east", 2, 1), ("west", 2, 1),
                       ("up", 0, 2), ("down", 0, 2)):
        faces[side] = {"texture": "#" + material, "uv": [0, 0, min(16, (hi[u]-lo[u])*2),
                                                        min(16, (hi[v]-lo[v])*2)]}
    result = {"from": lo, "to": hi, "faces": faces}
    if tilt:
        result["rotation"] = {"origin": [(a+b)/2 for a, b in zip(lo, hi)], "angle": tilt, "axis": axis}
    return result


def write(path, data):
    def clean(v):
        if isinstance(v, float):
            return round(v, 4)
        if isinstance(v, list):
            return [clean(x) for x in v]
        if isinstance(v, dict):
            return {k: clean(x) for k, x in v.items()}
        return v
    path.write_text(json.dumps(clean(data), separators=(",", ":")).replace('{"from":', '\n    {"from":')
                    + "\n", encoding="utf8")


def model(name, parts, display=True):
    used = {face["texture"][1:] for p in parts for face in p["faces"].values()}
    data = {"parent": "minecraft:block/block",
            "textures": {k: "descryaiming:block/mg15/" + k for k in sorted(used)},
            "elements": parts}
    if display:
        data["display"] = {key: {"rotation": r, "translation": t, "scale": [s]*3}
                           for key, (r, t, s) in DISPLAY.items()}
    write(ASSETS / "models/item" / (name + ".json"), data)
    write(ASSETS / "items" / (name + ".json"), item(name))


def item(name):
    return {"model": {"type": "minecraft:model", "model": "descryaiming:item/" + name}}


def body():
    # Short hooked shoulder piece and a long, slab-sided receiver.
    parts = [
        box(0, .24, 11.68, 12, 1.3, "dark"),
        box(.16, 1.54, 9.45, 11.88, 1.58, "wood", tilt=6),
        box(.32, 1.76, 8.44, 9.75, 1.57, "wood"),
        box(.25, 1.45, 7.05, 8.86, 1.54, "wood", tilt=-15),
        box(.12, 1.05, 6.62, 7.42, 1.46, "wood", tilt=-21),
        box(1.43, 2.22, 9, 11.69, 2.12, "dark"),
        box(1.95, 14.56, 9.15, 11.73, 2.02),
        box(2.2, 9.3, 11.73, 11.92, 1.88, "dark"),
        box(5.65, 8.55, 8.48, 9.16, 1.66, "dark"),
        box(6.23, 7.98, 8.24, 8.48, 1.42),
        box(8.65, 13.95, 8.83, 9.16, 1.6, "dark"),
        box(9.34, 10.56, 6.25, 9.03, 1.19, "wood", tilt=-13),
        box(8.99, 10.23, 6.2, 6.48, 1.25, "dark"),
        box(10.5, 12.45, 7.93, 8.1, .52, "dark"),
        box(12.24, 12.46, 8, 8.93, .54, "dark", tilt=9),
        box(11.12, 11.32, 8.26, 8.93, .32, "shadow", tilt=14),
        box(2.46, 9.14, 10.11, 10.59, .12, "shadow", 1.04),
        box(2.61, 8.8, 10.44, 10.56, .1, "edge", 1.09),
        box(11.3, 14.05, 10.21, 11.51, .46, "dark", 1.11),
        box(11.52, 13.86, 10.51, 11.15, .2, "shadow", 1.31),
        box(12.19, 14.06, 10.39, 11.3, .3, "dark", -1.05),
    ]
    for side in (-1, 1):
        parts.extend([box(1.99, 2.39, 9.34, 11.61, .12, "edge", side*1.07),
                      box(6.88, 7.16, 9.13, 11.83, .22, "dark", side*1.14),
                      box(14.08, 14.46, 8.98, 11.95, .22, "dark", side*1.07)])
        for start, y, offset in [(2.91, 9.55, 1.04), (8.6, 11.21, 1.04), (9.81, 7.35, .6),
                                 (.85, 10.92, .81), (13.46, 9.45, 1.04)]:
            parts.append(box(start, start+.18, y, y+.18, .09, "edge", side*offset))

    # The jacket is narrower than the receiver. Separate rails leave actual slots.
    parts.extend([box(14.45, 31.98, 10.06, 10.74, .68, "shadow"),
                  box(14.52, 31.31, 10.02, 10.78, 1.49),
                  box(14.52, 31.31, 10.98, 11.16, 1.09),
                  box(14.52, 31.31, 9.64, 9.82, 1.09, "dark"),
                  box(14.4, 15, 9.52, 11.28, 1.82, "dark"),
                  box(30.83, 31.49, 9.52, 11.28, 1.8, "dark"),
                  box(31.49, 31.92, 9.95, 10.85, .9),
                  box(31.92, 32, 10.15, 10.65, .5, "shadow"),
                  box(30.55, 31.52, 11.24, 11.48, .86),
                  box(25.27, 25.58, 11.12, 11.77, .35, "dark")])
    for i in range(9):
        start = 15 + 1.78*i
        parts.append(box(start, start+.73, 9.71, 11.09, 1.42))

    # Fixed carry handle over the jacket and a splayed bipod at the receiver joint.
    for start in (16.1, 19.58):
        parts.append(box(start, start+.22, 11.06, 12.91, .51, "dark"))
    parts.extend([box(16.08, 19.82, 12.69, 13.18, .64, "wood"),
                  box(14.16, 14.94, 8.31, 9.69, 1.47, "dark"),
                  box(13.99, 15.09, 8.09, 8.97, 2.48)])
    for sign in (-1, 1):
        parts.extend([box(14.31, 14.77, 8.31, 8.77, .18, "edge", sign*1.25),
                      box(14.29, 14.81, .21, 8.9, .42, "steel", sign*2.45, sign*21, "z"),
                      box(14.25, 14.86, .31, 2.68, .54, "dark", sign*3.63, sign*21, "z"),
                      box(13.7, 15.18, 0, .56, 1.14, "dark", sign*4.09)])
    return parts


def ammunition():
    # The loose item is centered. The installed drum uses the same profile at the feed port.
    drum = []
    for x, width, radius, material in [(0, 5.6, 5.4, "steel"), (2.86, .24, 5.57, "edge"),
                                        (-2.86, .24, 5.57, "edge"), (3.11, .27, 4.45, "dark"),
                                        (3.36, .26, 1.75, "steel"), (3.58, .28, .82, "brass")]:
        for i in range(-3, 4):
            half = radius * math.sqrt(1 - (i/3.5)**2)
            drum.append(box(16-half, 16+half, 8+(i-.5)*radius/3.5, 8+(i+.5)*radius/3.5, width, material, x))
    drum.extend([box(14, 18, 13.4, 14.75, 4.6, "dark"), box(13.7, 18.3, 14.75, 15.21, 4.9)])
    model("mg15_drum", drum, False)
    mounted = []
    for part in drum:
        lo, hi = part["from"], part["to"]
        origin = (11.72, 7.21, 11.34)
        a, b = [[o + .46*(v-8) for o, v in zip(origin, point)] for point in (lo, hi)]
        mat = part["faces"]["east"]["texture"][1:]
        mounted.append(box(24-b[2], 24-a[2], a[1], b[1], b[0]-a[0], mat, (a[0]+b[0])/2-8))
    mounted.append(box(11.38, 13.92, 10.33, 11.15, 2.35, "dark", 2.47))
    model("mg15_mounted_drum", mounted)
    model("mg15_feed_link", [box(14.97, 16.61, 7.72, 8.28, .54, "brass"),
                             box(16.61, 17.26, 7.82, 8.18, .36, "edge"),
                             box(15.44, 15.92, 7.68, 8.32, 1.05, "dark")], False)
    for name in ("item/mg15_100_round_belt", "block/mg15_loose_belt"):
        path = ASSETS / "models" / (name + ".json")
        data = json.loads(path.read_text())
        data["textures"] = {key: "descryaiming:block/mg15/" + key for key in ("steel", "dark", "brass")}
        write(path, data)


def main():
    textures()
    ammunition()
    shared = {
        "mg15_light_body": body(),
        "mg15_light_bolt": [box(6.4, 8.67, 10.14, 10.41, .14, "edge", 1.16)],
        "mg15_light_handle": [box(8.1, 8.5, 10.08, 10.46, 1, "steel", 1.63),
                              box(7.97, 8.62, 9.92, 10.61, .48, "dark", 2.19)],
        "mg15_light_cover": [box(9.32, 14.38, 11.73, 12.03, 2.13),
                             box(10.28, 13.98, 12.03, 12.18, 1.75, "dark"),
                             box(14.11, 14.5, 11.67, 12.08, 2.32, "edge")],
    }
    # Gameplay optics stay separate from the historical silhouette.
    scope = [box(3.05, 9.26, 13, 13.82, .92, "dark"),
             box(2.66, 3.65, 12.82, 14, 1.19),
             box(8.97, 10.29, 12.78, 14.04, 1.27),
             box(2.61, 2.66, 12.97, 13.85, .89, "glass"),
             box(10.29, 10.34, 12.94, 13.88, .94, "glass")]
    for s in (4.16, 7.9):
        scope += [box(s, s+.52, 11.86, 13.17, .73, "dark"),
                  box(s, s+.35, 12.89, 13.94, 1.08)]
    ring = [box(7.23, 7.8, 11.8, 12.58, .46, "dark"),
            box(7.33, 7.7, 12.53, 13.04, .13, "brass")]
    for i in range(8):
        a = math.radians(45*i)
        h = 13.53 + 1.11 * math.cos(a)
        ring.append(box(7.39, 7.66, h-.097, h+.097, .99, "steel", -1.11*math.sin(a), 45*i, "z"))
    # The front post crosses the trench optic's axis at y=13.41.
    ring.append(box(30.93, 31.29, 11.44, 13.54, .34, "dark"))
    for i in range(4):
        ring.append(box(30.99, 31.23, 11.75+i*.44, 11.9+i*.44, .36, "edge"))
    for name, geometry in shared.items():
        model(name, geometry)
    for variant, optic, geometry in [("light", "mg15_light_sight", ring),
                                     ("trench", "mg15_trench_scope", scope)]:
        model(optic, geometry)
        layers = [item(k)["model"] for k in [*shared, optic]]
        if variant == "light":
            layers.append({"type": "minecraft:condition", "property": "minecraft:has_component",
                           "component": "descryaiming:rounds", "on_true": item("mg15_mounted_drum")["model"],
                           "on_false": {"type": "minecraft:empty"}})
        write(ASSETS / "items" / f"mg15n_a_{variant}.json",
              {"hand_animation_on_swap": False, "model": {"type": "minecraft:composite", "models": layers}})
        # Compatibility for resource packs referencing the old single-model paths.
        write(ASSETS / "models/item" / f"mg15n_a_{variant}.json",
              {"parent": "descryaiming:item/mg15_light_body"})
    for part in ("bolt", "cover", "handle"):
        write(ASSETS / "models/item" / f"mg15_trench_{part}.json",
              {"parent": "descryaiming:item/mg15_light_" + part})


if __name__ == "__main__":
    main()
