"""Check the actual 26.3 item graphs and render orthographic MG15 previews with Pillow and NumPy."""
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from generate_mg15 import ASSETS, ROOT

OUT = ROOT / "outputs"
FACES = {"east": (1, 5, 3), "west": (4, 0, 6), "up": (2, 3, 6),
         "down": (4, 5, 0), "south": (4, 5, 6), "north": (1, 0, 3)}
LIGHT = {"east": .96, "west": .86, "up": 1.22, "down": .53, "south": .76, "north": .82}
VANILLA = {"iron_block": (149, 155, 156), "raw_copper_block": (190, 113, 67),
           "deepslate_tiles": (51, 56, 63), "gray_concrete": (82, 86, 90),
           "light_gray_concrete": (143, 151, 152), "black_concrete": (30, 36, 40)}


def load(folder, name):
    path = ASSETS / folder / (name.removeprefix("descryaiming:") + ".json")
    return json.loads(path.read_text(encoding="utf8"))


def geometry(item):
    graph = load("items", item)["model"]
    parts = graph.get("models", [graph])
    result = []
    for part in parts:
        if part["type"] == "minecraft:condition":
            assert part["component"] == "descryaiming:rounds"
            part = part["on_true"]
        model = load("models", part["model"])
        while "elements" not in model:
            model = load("models", model["parent"])
        for e in model["elements"]:
            lo, hi = np.array(e["from"]), np.array(e["to"])
            assert np.all((-16 <= lo) & (lo < hi) & (hi <= 32)), (item, lo, hi)
            points = np.array([np.where(i & np.array([1, 2, 4]), hi, lo) for i in range(8)])
            if r := e.get("rotation"):
                i, j = {"x": (1, 2), "z": (0, 1)}[r["axis"]]
                a = np.radians(r["angle"])
                c, s = np.cos(a), np.sin(a)
                points = points - r["origin"]
                points[:, [i, j]] = points[:, [i, j]] @ [[c, s], [-s, c]]
                points += r["origin"]
            result.append((points - 8, e["faces"], model["textures"]))
    if item.startswith("mg15n_a"):
        pts = np.concatenate([p for p, _, _ in result])
        assert np.all(pts.min(0) >= [-8, -8, -16]) and np.all(pts.max(0) <= [8, 8, 16])
        assert np.isclose(np.ptp(pts[:, 2]), 32)
    return result


def render(parts, yaw, pitch, scale, size):
    w, h = size
    depth = np.full((h, w), -np.inf)
    rgb = np.full((h, w, 3), (233, 234, 225), dtype=np.uint8)
    a, b = np.radians([yaw, pitch])
    images = {}
    for points, faces, textures in parts:
        x, y, z = points.T
        forward = x*np.cos(a) - z*np.sin(a)
        sx = w/2 + scale*(x*np.sin(a) + z*np.cos(a))
        sy = h/2 - scale*(y*np.cos(b) - forward*np.sin(b))
        screen = np.stack((sx, sy, forward*np.cos(b) + y*np.sin(b)), axis=1)
        for side, face in faces.items():
            key = textures[face["texture"][1:]]
            if key not in images:
                if key.startswith("minecraft:"):
                    images[key] = np.array([[VANILLA[key.split("/")[-1]]]])
                else:
                    path = ASSETS / "textures" / (key.split(":")[1] + ".png")
                    images[key] = np.array(Image.open(path).convert("RGB"))
            tex = images[key]
            i, j, k = FACES[side]
            base, u, v = screen[i], screen[j]-screen[i], screen[k]-screen[i]
            det = u[0]*v[1]-v[0]*u[1]
            if abs(det) < 1e-8:
                continue
            corners = np.array([base, base+u, base+v, base+u+v])
            left, top = np.maximum(0, np.floor(corners.min(0)[:2]).astype(int))
            right, bottom = np.minimum([w, h], np.ceil(corners.max(0)[:2]).astype(int))
            yy, xx = np.mgrid[top:bottom, left:right]
            dx, dy = xx+.5-base[0], yy+.5-base[1]
            r, t = (dx*v[1]-dy*v[0])/det, (dy*u[0]-dx*u[1])/det
            z0 = base[2] + u[2]*r + v[2]*t
            keep = (r >= 0) & (t >= 0) & (r < 1) & (t < 1) & (z0 > depth[yy, xx]+1e-7)
            p = yy[keep], xx[keep]
            depth[p] = z0[keep]
            x0, y0, x1, y1 = face.get("uv", [0, 0, 16, 16])
            tx = ((x0+(x1-x0)*r[keep])*tex.shape[1]/16).astype(int) % tex.shape[1]
            ty = ((y0+(y1-y0)*(1-t[keep]))*tex.shape[0]/16).astype(int) % tex.shape[0]
            rgb[p] = np.clip(tex[ty, tx]*LIGHT[side], 0, 255)
    return Image.fromarray(rgb)


def font(size):
    for path in ("DejaVuSans-Bold.ttf", "C:/Windows/Fonts/segoeuib.ttf", "/System/Library/Fonts/Helvetica.ttc"):
        try:
            return ImageFont.truetype(path, size)
        except OSError:
            pass
    return ImageFont.load_default()


def main():
    OUT.mkdir(exist_ok=True)
    light, trench, *ammo = [geometry("mg15" + suffix) for suffix in
                            ("n_a_light", "n_a_trench", "_assault_drum", "_loose_belt", "_100_round_belt")]
    link = geometry("mg15_feed_link")
    for i in range(10):
        t = i / 10
        shift = np.array([.097 + .5*t, .178 - .31*t - .38*t*(1-t), .20 + .30*t]) * 16
        angle = np.arctan2(-.31 - .38 + .76*t, .5)
        c, s = np.cos(angle), np.sin(angle)
        rotation = np.array([[c, s, 0], [-s, c, 0], [0, 0, 1]])
        trench.extend([(points @ rotation + shift, faces, textures) for points, faces, textures in link])
    sheet = Image.new("RGB", (1600, 1090), "#f7f6ef")
    draw = ImageDraw.Draw(sheet)
    draw.text((54, 34), "BERGMANN   /   MG 15 n.A.", font=font(38), fill="#233532")
    draw.text((1230, 51), "DESCRYCRAFT  /  26.3", font=font(22), fill="#356757")
    for i, (parts, name, yaw, pitch) in enumerate([(trench, "01    EMPLACEMENT   /   4x", 0, 0),
                                                 (light, "02    LIGHT   /   RING SIGHT", 34, 16)]):
        x = 54 + 758*i
        draw.text((x, 128), name, font=font(21), fill="#356757")
        image = render(parts, yaw, pitch, 40, (1468, 916))
        sheet.paste(image.resize((734, 458), Image.Resampling.LANCZOS), (x, 174))
        image.save(OUT / ("mg15-light.png" if i else "mg15-emplacement-side.png"))
    render(trench, 37, 18, 40, (1468, 916)).save(OUT / "mg15-emplacement-preview.png")
    for i, (parts, name) in enumerate(zip(ammo, ["ASSAULT DRUM", "LOOSE BELT", "100-ROUND BELT"])):
        x = 54 + 505*i
        draw.text((x, 686), f"0{i+3}    {name}", font=font(21), fill="#356757")
        image = render(parts, 34 if i == 0 else 62, 19, 32, (964, 610))
        sheet.paste(image.resize((482, 305), Image.Resampling.LANCZOS), (x, 730))
    sheet.save(OUT / "mg15-model-sheet.png")
    print("Verified two 32-unit MG15 assemblies and ammunition models")


if __name__ == "__main__":
    main()
