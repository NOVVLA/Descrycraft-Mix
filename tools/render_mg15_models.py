"""Render and dimension-check the authored MG15 JSON geometry without launching Minecraft."""

from __future__ import annotations

import json
import math
from pathlib import Path
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "addons/observation-aiming/src/main/resources/assets/descryaiming"
OUT = ROOT / "outputs/mg15-model-sheet.png"
COLORS = {
    "iron_block": (126, 142, 151),
    "deepslate_tiles": (48, 59, 67),
    "dark_oak_planks": (82, 47, 35),
    "spruce_planks": (118, 80, 50),
    "raw_copper_block": (196, 121, 70),
    "gray_concrete": (83, 91, 96),
    "black_concrete": (31, 36, 40),
    "light_gray_concrete": (147, 151, 150),
    "glass": (91, 181, 194),
}
LIGHT = {"up": 1.08, "east": .84, "west": .70, "north": .63, "south": .92, "down": .46}
FACES = {
    "north": lambda a, b: [(a[0], a[1], a[2]), (b[0], a[1], a[2]), (b[0], b[1], a[2]), (a[0], b[1], a[2])],
    "south": lambda a, b: [(b[0], a[1], b[2]), (a[0], a[1], b[2]), (a[0], b[1], b[2]), (b[0], b[1], b[2])],
    "west": lambda a, b: [(a[0], a[1], b[2]), (a[0], a[1], a[2]), (a[0], b[1], a[2]), (a[0], b[1], b[2])],
    "east": lambda a, b: [(b[0], a[1], a[2]), (b[0], a[1], b[2]), (b[0], b[1], b[2]), (b[0], b[1], a[2])],
    "up": lambda a, b: [(a[0], b[1], a[2]), (b[0], b[1], a[2]), (b[0], b[1], b[2]), (a[0], b[1], b[2])],
    "down": lambda a, b: [(a[0], a[1], b[2]), (b[0], a[1], b[2]), (b[0], a[1], a[2]), (a[0], a[1], a[2])],
}


def model(name: str) -> dict:
    return json.loads((ASSETS / "models" / name).read_text(encoding="utf-8"))


def material(texture: str) -> tuple[int, int, int]:
    key = texture.removeprefix("#").split(":")[-1].rsplit("/", 1)[-1]
    return COLORS.get(key, (174, 174, 174))


def dimensions(items: list[dict]) -> tuple[float, float, float]:
    lo = [min(e["from"][i] for e in items) for i in range(3)]
    hi = [max(e["to"][i] for e in items) for i in range(3)]
    return tuple(round(hi[i] - lo[i], 2) for i in range(3))


def validate(name: str, m: dict, bounds: tuple[int, int, int] = (16, 16, 16)) -> None:
    for index, e in enumerate(m.get("elements", [])):
        a, b = e["from"], e["to"]
        if len(a) != 3 or len(b) != 3 or any(a[i] >= b[i] for i in range(3)):
            raise ValueError(f"{name}: invalid element {index}: {a} -> {b}")
        if any(a[i] < 0 or b[i] > bounds[i] for i in range(3)):
            raise ValueError(f"{name}: element {index} leaves the {bounds[0]}x{bounds[1]}x{bounds[2]} model bounds")


def light(color: tuple[int, int, int], factor: float) -> tuple[int, int, int]:
    return tuple(min(255, round(c * factor)) for c in color)


def render_geometry(draw: ImageDraw.ImageDraw, elements: list[dict], textures: dict,
                    cx: float, cy: float, scale: float, view: str = "iso") -> None:
    faces = []
    for e in elements:
        lo, hi = e["from"], e["to"]
        rotation = e.get("rotation")
        points = []
        center = tuple((lo[i] + hi[i]) * .5 for i in range(3))
        for k in range(8):
            p = (hi[0] if k & 1 else lo[0], hi[1] if k & 2 else lo[1], hi[2] if k & 4 else lo[2])
            if rotation:
                angle = math.radians(rotation.get("angle", 0))
                origin = rotation.get("origin", center)
                axis = rotation.get("axis", "y")
                x, y, z = (p[i] - origin[i] for i in range(3))
                if axis == "y": x, z = x * math.cos(angle) - z * math.sin(angle), x * math.sin(angle) + z * math.cos(angle)
                elif axis == "x": y, z = y * math.cos(angle) - z * math.sin(angle), y * math.sin(angle) + z * math.cos(angle)
                else: x, y = x * math.cos(angle) - y * math.sin(angle), x * math.sin(angle) + y * math.cos(angle)
                p = (origin[0] + x, origin[1] + y, origin[2] + z)
            points.append(p)
        for side, getter in FACES.items():
            if view == "side" and side != "west":
                continue
            descriptor = e.get("faces", {}).get(side)
            if not descriptor:
                continue
            poly3 = getter(lo, hi)
            if rotation:
                lookup = {tuple(round(v, 5) for v in p): pts for p, pts in zip(
                    [(hi[0] if k & 1 else lo[0], hi[1] if k & 2 else lo[1], hi[2] if k & 4 else lo[2]) for k in range(8)], points)}
                poly3 = [lookup[tuple(round(v, 5) for v in p)] for p in poly3]
            if view == "side":
                poly2 = [(cx + p[2] * scale, cy - p[1] * scale) for p in poly3]
                depth = sum(p[0] for p in poly3) / 4
            else:
                poly2 = [(cx + (p[0] - p[2]) * .8660254 * scale,
                          cy + (p[0] + p[2]) * .5 * scale - p[1] * scale) for p in poly3]
                depth = sum(sum(p) for p in poly3) / 4
            texture = descriptor.get("texture", "#steel")
            key = texture.removeprefix("#")
            concrete = textures.get(key, texture)
            faces.append((depth, side, poly2, material(concrete)))
    for _, side, poly, color in sorted(faces, key=lambda f: f[0], reverse=view == "side"):
        fill = light(color, LIGHT[side])
        draw.polygon(poly, fill=fill)
        draw.line(poly + [poly[0]], fill=(22, 29, 34), width=1, joint="curve")


def main() -> int:
    light = []
    light_textures = {}
    for part in ("item/mg15_light_body.json", "item/mg15_light_bolt.json",
                 "item/mg15_light_handle.json", "item/mg15_light_cover.json",
                 "item/mg15_light_sight.json"):
        part_model = model(part)
        for source in part_model.get("elements", []):
            element = json.loads(json.dumps(source))
            element["from"][2] *= 2
            element["to"][2] *= 2
            if element.get("rotation"):
                element["rotation"]["origin"][2] *= 2
            light.append(element)
        light_textures.update(part_model.get("textures", {}))
    drum = model("item/mg15_drum.json")
    belt100 = model("item/mg15_100_round_belt.json")
    loose = model("block/mg15_loose_belt.json")
    trench = []
    trench_textures = {}
    for part in ("item/mg15_light_body.json", "item/mg15_light_cover.json",
                 "item/mg15_light_bolt.json", "item/mg15_light_handle.json",
                 "item/mg15_trench_scope.json"):
        part_model = model(part)
        for source in part_model.get("elements", []):
            element = json.loads(json.dumps(source))
            lo, hi = element["from"], element["to"]
            lo[2], hi[2] = 32 - hi[2] * 2, 32 - lo[2] * 2
            rotation = element.get("rotation")
            if rotation:
                rotation["origin"][2] = 32 - rotation["origin"][2] * 2
                rotation["angle"] = -rotation["angle"]
            faces = element.get("faces", {})
            faces["north"], faces["south"] = faces.get("south"), faces.get("north")
            faces["east"], faces["west"] = faces.get("west"), faces.get("east")
            for side in ("north", "south", "east", "west"):
                if faces.get(side) is None:
                    faces.pop(side, None)
            trench.append(element)
        trench_textures.update(part_model.get("textures", {}))
    sources = [("LIGHT MG15N.a", {"elements": light, "textures": light_textures}),
               ("EMPLACEMENT MG15N.a", {"elements": trench, "textures": trench_textures}),
               ("LOOSE BELT", loose), ("100-ROUND BELT", belt100), ("ASSAULT DRUM", drum)]
    for name, m in sources:
        validate(name, m, (16, 20, 32) if name.startswith(("LIGHT", "EMPLACEMENT")) else (16, 16, 16))
    emplacement_dims = dimensions(trench)
    if emplacement_dims[2] != 32 or emplacement_dims[0] > 16:
        raise ValueError(f"Emplacement footprint must fit 1x2 blocks, got {emplacement_dims}")
    for name in ("mg15n_a_light.json", "mg15n_a_trench.json", "mg15_trench_scope.json",
                 "mg15_loose_belt.json", "mg15_100_round_belt.json", "mg15_assault_drum.json"):
        path = ASSETS / "items" / name
        if not path.is_file():
            raise ValueError(f"Missing 26.3 item definition: {path}")

    width, height = 1760, 880
    image = Image.new("RGB", (width, height), (19, 27, 32))
    draw = ImageDraw.Draw(image)
    font = ImageFont.truetype("C:/Windows/Fonts/segoeui.ttf", 23)
    small = ImageFont.truetype("C:/Windows/Fonts/segoeui.ttf", 17)
    title = ImageFont.truetype("C:/Windows/Fonts/segoeuib.ttf", 36)
    draw.text((48, 34), "MG15N.a / FIELD MODEL + AMMUNITION", font=title, fill=(232, 224, 202))
    draw.text((50, 85), "Bergmann 1917 profile  |  resource-model preview  |  emplacement footprint 1 x 2 blocks", font=small, fill=(145, 165, 172))
    panel_w, panel_h = 320, 660
    x0, gap, y0 = 40, 24, 145
    for i, (name, m) in enumerate(sources):
        x = x0 + i * (panel_w + gap)
        draw.rounded_rectangle((x, y0, x + panel_w, y0 + panel_h), radius=10, fill=(28, 38, 44), outline=(65, 80, 87), width=2)
        draw.text((x + 18, y0 + 20), name, font=font, fill=(223, 213, 187))
        dims = dimensions(m.get("elements", []))
        draw.text((x + 18, y0 + 54), f"Geometry: {dims[0]:g} x {dims[1]:g} x {dims[2]:g} / units", font=small, fill=(147, 169, 175))
        cy = y0 + 365
        bounds = (16, 20, 32) if name.startswith("EMPLACEMENT") else (16, 16, 32) if name.startswith("LIGHT") else (16, 16, 16)
        scale = 6.0 if name.startswith(("LIGHT", "EMPLACEMENT")) else 14.4
        frame_scale = 6.0 if name.startswith(("LIGHT", "EMPLACEMENT")) else 10.0
        corners = [(x + panel_w / 2 + (a - c) * .8660254 * frame_scale,
                    cy + (a + c) * .5 * frame_scale - b * frame_scale) for a, b, c in
                   [(0,0,0),(bounds[0],0,0),(bounds[0],bounds[1],0),(0,bounds[1],0),
                    (0,0,bounds[2]),(bounds[0],0,bounds[2]),(bounds[0],bounds[1],bounds[2]),(0,bounds[1],bounds[2])]]
        for a, b in [(0,1),(1,2),(2,3),(3,0),(4,5),(5,6),(6,7),(7,4),(0,4),(1,5),(2,6),(3,7)]:
            draw.line((corners[a], corners[b]), fill=(69, 83, 88), width=1)
        render_geometry(draw, m.get("elements", []), m.get("textures", {}), x + panel_w / 2, cy, scale)
        draw.line((x + 20, y0 + 518, x + panel_w - 20, y0 + 518), fill=(60, 74, 80), width=1)
        desc = ["Same rifle geometry / extended to 2 blocks / AA ring", "Shared rifle / 2-block frame / mounted 4x scope", "Eight linked rounds in a short draped feed", "Three folded belts / 21 visible cartridge links", "Stepped drum shell / raised feed neck / hub"][i]
        words, lines, line = desc.split(), [], ""
        for word in words:
            candidate = (line + " " + word).strip()
            if draw.textlength(candidate, font=small) > panel_w - 36:
                lines.append(line)
                line = word
            else:
                line = candidate
        if line:
            lines.append(line)
        draw.multiline_text((x + 18, y0 + 540), "\n".join(lines), font=small, fill=(169, 185, 185), spacing=7)
    image.save(OUT)
    emplacement_panel = image.crop((x0 + panel_w + gap, y0, x0 + panel_w + gap + panel_w, y0 + panel_h))
    emplacement_panel.resize((640, 1320), Image.Resampling.LANCZOS).save(OUT.with_name("mg15-emplacement-preview.png"))
    side = Image.new("RGB", (1280, 520), (19, 27, 32))
    side_draw = ImageDraw.Draw(side)
    side_draw.text((48, 30), "BERGMANN MG15 n.A. / SIDE PROFILE", font=title, fill=(232, 224, 202))
    side_draw.text((50, 82), "32 model units / 2 blocks long / 1 block wide / curved stock / slotted jacket / bipod", font=small, fill=(145, 165, 172))
    base_y, start_x, side_scale = 405, 320, 17
    side_draw.line((start_x, base_y + 24, start_x + 32 * side_scale, base_y + 24), fill=(82, 99, 105), width=2)
    for block in range(3):
        x = start_x + block * 16 * side_scale
        side_draw.line((x, base_y + 15, x, base_y + 34), fill=(125, 144, 149), width=2)
    side_draw.line((start_x + 16 * side_scale, 110, start_x + 16 * side_scale, base_y), fill=(53, 67, 73), width=1)
    render_geometry(side_draw, trench, trench_textures, start_x, base_y, side_scale, view="side")
    side_draw.text((start_x + 205, base_y + 42), "STOCK + RECEIVER", font=small, fill=(160, 174, 178))
    side_draw.text((start_x + 16 * side_scale + 155, base_y + 42), "BARREL / MUZZLE", font=small, fill=(160, 174, 178))
    side.save(OUT.with_name("mg15-emplacement-side.png"))
    print(f"Rendered {OUT}")
    print(f"Rendered {OUT.with_name('mg15-emplacement-preview.png')}")
    print(f"Rendered {OUT.with_name('mg15-emplacement-side.png')}")
    for name, m in sources:
        print(f"{name}: {dimensions(m.get('elements', []))} model units")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
