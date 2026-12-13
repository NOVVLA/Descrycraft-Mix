"""Bake the patrol item and its first-person layers from a single pixel-space model."""
import json
import math
from pathlib import Path
import random

from PIL import Image, ImageDraw


ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/descrycraft"
PALETTE = {
    "walnut": (118, 62, 35), "grain": (150, 83, 42), "end": (72, 36, 23),
    "blue": (48, 56, 66), "edge": (89, 99, 105), "dark": (27, 31, 37),
    "nickel": (161, 163, 152), "brass": (201, 148, 67), "tip": (174, 92, 52),
    "glass": (30, 78, 89), "shine": (111, 183, 187), "sling": (90, 52, 28),
}


def textures():
    rng = random.Random(1916)
    for name, rgb in PALETTE.items():
        image = Image.new("RGB", (32, 16))
        wood = name in ("walnut", "grain", "end", "sling")
        for y in range(16):
            for x in range(32):
                if wood:
                    band = y * 2.8 + math.sin(x * .31 + y * .6) * .95 + math.sin(.42 * y)
                    light = 1 + .13 * math.sin(band) + rng.uniform(-.06, .06)
                elif name == "glass":
                    light = 1.35 - y * .046 + .55 * math.exp(-((x + y - 12) / 3) ** 2)
                else:
                    light = 1.06 - .013 * y + rng.uniform(-.04, .04)
                    if y == 0 or (y < 3 and rng.random() < .18):
                        light += .35
                    if y == 15:
                        light -= .14
                image.putpixel((x, y), tuple(min(255, round(c * light)) for c in rgb))
        path = ASSETS / "textures/item/patrol" / (name + ".png")
        path.parent.mkdir(parents=True, exist_ok=True)
        image.save(path)


def box(name, color, x0, y0, z0, x1, y1, z1, tilt=0, pivot=None):
    faces = {side: {"texture": "#" + color, "uv": [0, 0, 16, 16]}
             for side in ("west", "east", "north", "south", "up", "down")}
    for side in ("up", "down"):
        faces[side]["rotation"] = 90
    part = dict(name=name, faces=faces)
    part["from"] = [round(c, 3) for c in (x0, y0, z0)]
    part["to"] = [round(c, 3) for c in (x1, y1, z1)]
    if tilt:
        part["rotation"] = {"axis": "x", "angle": tilt, "origin": pivot}
    parts.append(part)


def cylinder(name, color, x, y, radius, front, back, segments=7):
    # Contiguous strips, no coincident end caps.
    for i in range(segments):
        lo, hi = 2*i/segments - 1, 2*(i+1)/segments - 1
        height = radius * math.sqrt(1 - ((lo+hi)/2)**2)
        box(name, color, x+lo*radius, y-height, front, x+hi*radius, y+height, back)


def body():
    box("heel", "dark", 6.96, 3.74, 27.4, 9.04, 8.06, 27.94)
    box("heel_line", "brass", 7, 3.76, 27.24, 9, 8.04, 27.4)
    box("stock", "walnut", 7, 4.95, 19.35, 9, 7.99, 27.24)
    box("lower_taper", "walnut", 7.06, 3.81, 19.45, 8.94, 5.23, 27.25, 9, [8, 3.81, 27.25])
    box("comb", "grain", 7.15, 7.96, 19.9, 8.85, 8.25, 26.96)
    box("neck", "walnut", 7.14, 5.7, 13.05, 8.86, 7.87, 20.25, 13, [8, 6.6, 19.6])
    box("wrist", "end", 7.08, 5.92, 15.55, 8.92, 7.91, 18.7, 13, [8, 6.6, 19.6])
    box("toe", "walnut", 7.09, 5.11, 17.1, 8.91, 6.5, 19.6, 24, [8, 5.11, 19.6])
    box("tang", "blue", 7.38, 8.21, 12.94, 8.62, 8.56, 15.5, 13, [8, 8.56, 13.1])
    box("lower", "walnut", 6.99, 6.89, 3.78, 9.01, 8.44, 14.25)
    box("fore", "walnut", 7.09, 7.41, -8.25, 8.91, 8.95, 3.78)
    box("top", "grain", 7.18, 8.95, -6.69, 8.82, 9.63, 4.28)
    for x in (6.92, 9.08):
        box("groove", "end", x-.06, 8.06, -5.2, x+.06, 8.45, 2.1)
        box("inlay", "grain", x-.05, 7.27, 4.15, x+.05, 7.49, 13.52)
        for z in (5.0, 12.7, 20.81, 26.53):
            y = 7.87 if z < 16 else 6.16
            box("pin", "brass", x-.095, y, z, x+.095, y+.28, z+.28)
    cylinder("barrel", "blue", 8, 9.12, .558, -13.27, -6.63, 5)
    cylinder("crown", "edge", 8, 9.12, .589, -13.59, -13.27, 5)
    cylinder("bore", "dark", 8, 9.12, .362, -13.63, -13.59, 5)
    box("post", "dark", 7.83, 9.47, -12.49, 8.17, 10.42, -12)
    box("bead", "brass", 7.88, 10.42, -12.45, 8.12, 10.58, -12.07)
    for z in (-8.26, -3.9, 3.1):
        box("band", "blue", 7, 7.33, z, 9, 9.7, z+.56)
        box("band_seam", "edge", 6.97, 7.3, z+.36, 9.03, 9.73, z+.46)
    box("receiver", "blue", 6.91, 8.44, 4.24, 9.09, 9.35, 13.66)
    box("port", "dark", 7.26, 9.35, 6.07, 8.8, 9.39, 12.21)
    for x in (7.03, 8.97):
        box("rail", "edge", x-.12, 9.35, 5.8, x+.12, 9.69, 13.34)
    box("bridge", "blue", 7.05, 9.35, 4.26, 8.95, 9.93, 6.02)
    box("rear_sight", "dark", 7.34, 9.93, 4.45, 8.66, 10.22, 5.65)
    box("magazine", "blue", 7.19, 5.28, 6.66, 8.81, 6.91, 10)
    box("base", "edge", 7.13, 5.08, 6.6, 8.87, 5.28, 10.06)
    box("guard", "blue", 7.62, 5.36, 10.03, 8.38, 5.67, 13.47)
    for z in (10.03, 13.15):
        box("guard", "blue", 7.62, 5.67, z, 8.38, 6.89, z+.32)
    box("trigger", "edge", 7.82, 5.95, 12.2, 8.18, 6.94, 12.56, 18, [8, 6.9, 12.3])
    for z in (-3.8, 22.32):
        box("sling_loop", "blue", 7.59, 6.55 if z < 0 else 3.99, z, 8.41, 7.35 if z < 0 else 4.7, z+.4)
    box("sling", "sling", 7.64, 6.55, -3.71, 8.36, 6.8, 7.68, 16, [8, 6.55, -3.71])
    box("sling", "sling", 7.64, 3.45, 7.13, 8.36, 3.7, 22.55, -2.8, [8, 3.45, 7.13])

    for z in (5.37, 10.46):
        box("mount", "blue", 5.21, 8.16, z, 7.03, 9.24, z+.54)
        box("mount_screw", "nickel", 5.13, 8.37, z+.11, 5.21, 8.68, z+.43)
    for name, color, r, a, b in [
        ("objective", "glass", 1.18, 1.23, 1.28), ("bell", "blue", 1.46, 1.28, 1.65),
        ("trim", "brass", 1.45, 1.65, 1.82), ("bell", "dark", 1.39, 1.82, 3.48),
        ("taper", "edge", 1.18, 3.48, 3.8), ("tube", "blue", .86, 3.8, 5.32),
        ("clamp", "dark", 1.02, 5.32, 6), ("tube", "blue", .86, 6, 10.4),
        ("clamp", "dark", 1.02, 10.4, 11.06), ("tube", "blue", .86, 11.06, 11.8),
        ("knurl", "edge", 1.21, 11.8, 12.15), ("trim", "brass", 1.39, 12.15, 12.34),
        ("rim", "dark", 1.61, 12.34, 13.75), ("bezel", "edge", 1.57, 13.75, 13.95),
        ("rim", "dark", 1.48, 13.95, 14), ("glass", "glass", 1.25, 14, 14.03)
    ]:
        cylinder(name, color, 5.3, 9.73, r, a, b, 11 if r > 1.2 else 7)
    box("dial", "dark", 4.75, 10.33, 7.45, 5.85, 11.16, 8.55)
    box("dial_edge", "edge", 4.65, 11.16, 7.35, 5.95, 11.41, 8.65)
    box("index", "brass", 5.23, 10.86, 8.55, 5.37, 11.16, 8.59)
    box("reflection", "shine", 4.51, 10.11, 14.03, 5.18, 10.3, 14.05)


def bolt():
    cylinder("bolt", "edge", 8.02, 9.73, .59, 6.13, 11.92, 5)
    box("guide", "nickel", 7.94, 10.29, 6.26, 8.19, 10.35, 11.55)
    cylinder("end", "blue", 8.02, 9.73, .63, 11.92, 12.39, 5)
    box("handle", "nickel", 8.46, 9.53, 11.13, 10.59, 9.91, 11.58)
    box("knob", "dark", 10.24, 9.16, 10.85, 11.29, 10.23, 11.87)
    box("knob_end", "edge", 11.29, 9.34, 11.05, 11.45, 10.04, 11.69)

def bayonet():
    # The attachment's origin is the guard, so it can rotate independently in first person.
    box("grip", "walnut", 7.68, 7.64, 8.16, 8.32, 8.36, 12.55)
    box("spine", "blue", 7.82, 8.36, 8.16, 8.18, 8.52, 12.54)
    box("pommel", "blue", 7.55, 7.55, 12.55, 8.45, 8.73, 13.22)
    for z in (9, 11.59):
        box("rivet", "brass", 7.61, 7.85, z, 8.39, 8.14, z+.23)
    box("quillon", "edge", 7.6, 6.92, 7.74, 8.4, 9.26, 8.16)
    box("edge", "nickel", 7.87, 7.57, -3.9, 8.13, 8.43, 7.74)
    box("fuller", "edge", 7.83, 8.03, -3.1, 8.17, 8.32, 6.96)
    box("point", "nickel", 7.89, 7.79, -4.74, 8.11, 8.43, -3.9)
    box("tip", "nickel", 7.92, 8.05, -5.59, 8.08, 8.43, -4.74)
    image = Image.new("RGBA", (32, 32))
    ink = ImageDraw.Draw(image)
    ink.line((3, 28, 10, 21), "#22242b", 5)
    ink.line((3, 28, 10, 21), "#975334", 3)
    ink.line((3, 27, 8, 22), "#db9150")
    ink.line((1, 27, 4, 30), "#465465", 2)
    ink.polygon([(8, 20), (24, 4), (30, 1), (27, 7), (11, 23)], "#314456")
    ink.line((10, 20, 27, 3), "#98acba", 2)
    ink.line((11, 21, 28, 4), "#effbfc")
    ink.line((6, 17, 14, 25), "#242934", 3)
    ink.line((6, 17, 14, 25), "#bd9659")
    ink.point((5, 26), "#f8d891")
    image.save(ASSETS / "textures/item/s22_bayonet.png")


def save(name, display=None):
    materials = sorted({f["texture"][1:] for p in parts for f in p["faces"].values()})
    materials = {key: "descrycraft:item/patrol/" + key for key in materials}
    materials["particle"] = next(iter(materials.values()))
    model = {"textures": materials, "display": display or {}}
    raw = json.dumps(model, indent=2)[:-2] + ',\n  "elements": [\n'
    raw += ",\n".join("    " + json.dumps(p, separators=(",", ":")) for p in parts)
    (ASSETS / f"models/item/{name}.json").write_text(raw + "\n  ]\n}\n", encoding="utf-8")
    item = {"model": {"type": "minecraft:model", "model": "descrycraft:item/" + name}}
    if name == "patrol_rifle":
        item["model"] = {"type": "minecraft:condition", "property": "minecraft:has_component",
                         "component": "descrycraft:bayonet", "on_false": item["model"],
                         "on_true": {"type": "minecraft:model", "model": "descrycraft:item/patrol_fixed"}}
    (ASSETS / f"items/{name}.json").write_text(json.dumps(item, indent=2) + "\n", encoding="utf-8")


def pose(rotation, translation, scale):
    return dict(rotation=rotation, translation=translation, scale=[scale]*3)


if __name__ == "__main__":
    textures()
    parts = []
    body()
    save("patrol_body")
    parts.clear()
    bolt()
    save("patrol_bolt")
    body()
    display = {
        "gui": pose([8, 90, -36], [0, 0, 0], .40),
        "ground": pose([0, 90, 0], [0, 3, 0], .43),
        "fixed": pose([0, 90, 0], [0, 0, 0], .39),
        **{f"thirdperson_{side}hand": pose([0, 0, 0], [0, 1, -3], .65) for side in ("left", "right")},
        **{f"firstperson_{side}hand": pose([8, 14, 0], [-4, 1, -6], .65) for side in ("left", "right")},
    }
    save("patrol_rifle", display)
    rifle = parts.copy()
    parts.clear()
    bayonet()
    save("patrol_bayonet")
    # Fit the combined model inside the vanilla element bounds without shortening the blade.
    for p in parts:
        for key in ("from", "to"):
            p[key][1] -= .22
            p[key][2] -= 21.1
    parts.extend(rifle)
    for p in parts:
        coords = [p["from"], p["to"]]
        if "rotation" in p:
            coords.append(p["rotation"]["origin"])
        for point in coords:
            point[:] = [round(8 + (v - 8) * .8 + (6 if i == 2 else 0), 4)
                        for i, v in enumerate(point)]
    for context, transform in display.items():
        if "person" in context:
            transform["scale"] = [s / .8 for s in transform["scale"]]
            transform["translation"][2] -= 6 * transform["scale"][0]
    save("patrol_fixed", display)
    parts.clear()
    cylinder("case", "brass", 8, 8, .325, 7.13, 8.96, 5)
    cylinder("rim", "brass", 8, 8, .37, 8.96, 9.12, 5)
    cylinder("center", "nickel", 8, 8, .16, 9.12, 9.14, 3)
    save("patrol_case")
    cylinder("tip", "tip", 8, 8, .25, 6.61, 7.13, 5)
    cylinder("tip", "tip", 8, 8, .16, 6.32, 6.61, 3)
    save("patrol_round")
