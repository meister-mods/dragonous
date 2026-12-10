"""Rebuild the entity paint masks from the shipped stage-five GLBs. Requires Pillow.

Run python3 tools/paint_dragon_designs.py from any directory. All five growth
stages share the adult UVs. Markings are painted in the resting animal's space
so they cross UV seams and continue onto adjoining armor and membrane strips.
"""

import json
import struct
from concurrent.futures import ProcessPoolExecutor
from dataclasses import dataclass
from math import atan2, cos, floor, pi, sin
from pathlib import Path

from PIL import Image


ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/dragonous"
# Native UV rectangles can be only two pixels wide on the narrow membrane strips.
RESOLUTION = 2
# Bring the markings on smaller species into proportion with their bodies.
MOTIF_SCALE = {"dragon": 1.0, "drake": 1.24, "sky": 1.65, "wyvern": 1.05}

# Within each of the five anatomical slots these indices select pigments from
# dragon_frames/palettes.json. Each RGB channel stores (slot << 4) | pigment.
(HIDE, SHADOW, PLATE, WEB, WEB_ALT, INK, RIM, ACCENT, BELLY,
 BELLY_BAND, HORN, HORN_BASE, EYE, PATCH, PATCH_ALT) = range(15)
BODY, WING, BACK_PRIMARY, BACK_SECONDARY, HORNS = range(5)


def mackerel(u, v):
    """Wavy bars, forked in places, with short pale edges and a clear ground."""
    wave = 2.62 * u + 0.40 * sin(5.2 * v + 2.1 * u) + 0.21 * sin(8 * v - u)
    line = abs(wave - floor(wave + 0.5))
    width = 0.12 + 0.037 * sin(7 * v - 3 * u)
    if line < width:
        return INK
    if line < width + 0.038:
        return RIM
    if sin(7.5 * v + 4 * u) > 0.25 and abs(line - 0.26) < 0.045:
        return INK


def jaguar(u, v):
    """Stagger broken, lobed rosettes; some rings enclose a second black dot."""
    row = v * 2.15 + 0.10 * sin(4 * u)
    j = floor(row)
    column = u * 2.30 + 0.5 * (j % 2) + 0.07 * sin(5 * v)
    i = floor(column)
    seed = (i * 23 + j * 37) % 29
    x = column - i - 0.50 - 0.07 * sin(seed)
    y = row - j - 0.50 - 0.06 * cos(seed)
    angle = atan2(y, x)
    radius = (x * x + y * y) ** 0.5
    outside = 0.366 + 0.035 * sin(3 * angle + seed) + 0.019 * cos(5 * angle)
    inside = outside * (0.56 + 0.10 * cos(3 * angle - seed))
    if radius < inside:
        if seed % 3 != 1 and (x + 0.04) ** 2 + (y - 0.035) ** 2 < 0.006:
            return INK
        return RIM
    if radius < outside and cos(2 * angle + seed * 1.7) < 0.88:
        return INK
    if radius > 0.45 and (x + 0.37) ** 2 + (y + 0.31) ** 2 < 0.006:
        return INK


def fissures(u, v):
    """Long dark fault lines with a hot core and tapering offshoots."""
    bend = 1.18 * v + 0.64 * u + 0.23 * sin(4.5 * u) + 0.10 * sin(8 * u + 3 * v)
    fault = abs(bend - floor(bend + 0.5))
    fork = abs((2.1 * u - 1.32 * v + 0.14 * sin(6 * v) + 0.5) % 1 - 0.5)
    distance = min(fault, fork * 1.5 + fault * 0.33)
    if distance < 0.032:
        return ACCENT
    if distance < 0.066:
        return RIM
    if distance < 0.11:
        return INK


def fern(u, v):
    """Alternating leaflets branching from the lighter midrib of each frond."""
    stem = 1.48 * v + 0.47 * u + 0.15 * sin(3.3 * u)
    offset = (stem + 0.5) % 1 - 0.5
    if abs(offset) < 0.042:
        return ACCENT
    leaflet = (3.4 * u - 1.22 * abs(offset) + (0.23 if offset < 0 else 0)) % 1
    if abs(offset) < 0.40 and leaflet < 0.29 - abs(offset) * 0.39:
        return RIM
    if abs(offset) < 0.42 and leaflet > 0.92:
        return INK


def diamonds(u, v):
    """Staggered jewel eyespots with stepped diamond outlines and light cores."""
    row = v * 1.66 + 0.12 * sin(3.6 * u)
    col = u * 1.88 + (floor(row) % 2) * 0.5
    x, y = col % 1 - 0.5, row % 1 - 0.5
    diamond = abs(x) + 1.08 * abs(y)
    if diamond < 0.095:
        return BELLY
    if diamond < 0.18:
        return ACCENT
    if diamond < 0.29:
        return INK
    if diamond < 0.37:
        return RIM
    if diamond < 0.43:
        return INK


MOTIFS = {"mackerel": mackerel, "jaguar": jaguar, "fissures": fissures,
          "fern": fern, "diamonds": diamonds}
PATTERNS = (*MOTIFS, "mosaic")


def rotated(point, quaternion):
    x, y, z = point
    a, b, c, w = quaternion
    tx, ty, tz = 2 * (b * z - c * y), 2 * (c * x - a * z), 2 * (a * y - b * x)
    return (x + w * tx + b * tz - c * ty, y + w * ty + c * tx - a * tz,
            z + w * tz + a * ty - b * tx)


@dataclass
class Face:
    uv: tuple
    xyz: tuple
    normal: tuple
    part: str
    bone: str
    material: str


def read_faces(path):
    """The source GLBs store one local cuboid mesh per named body part."""
    data = path.read_bytes()
    json_size, = struct.unpack_from("<I", data, 12)
    document = json.loads(data[20:20 + json_size])
    binary = memoryview(data)[28 + json_size:]

    def accessor(index, fmt):
        a = document["accessors"][index]
        v = document["bufferViews"][a["bufferView"]]
        start = v.get("byteOffset", 0) + a.get("byteOffset", 0)
        size = struct.calcsize(fmt) * a["count"]
        return list(struct.iter_unpack(fmt, binary[start:start + size]))

    def visit(index, origin, parent):
        node = document["nodes"][index]
        origin = tuple(a + b for a, b in zip(origin, node["translation"]))
        if "mesh" not in node:
            for child in node.get("children", []):
                yield from visit(child, origin, node["name"])
            return
        rotation = node.get("rotation", (0, 0, 0, 1))
        for mesh in document["meshes"][node["mesh"]]["primitives"]:
            attrs = mesh["attributes"]
            uv = accessor(attrs["TEXCOORD_0"], "<2f")
            local = accessor(attrs["POSITION"], "<3f")
            normals = accessor(attrs["NORMAL"], "<3f")
            indices = [i for i, in accessor(mesh["indices"], "<H")]
            material = document["materials"][mesh["material"]]["name"]
            for i in range(0, len(indices), 6):
                corners = [indices[i + k] for k in (0, 1, 2, 5)]
                corners.sort(key=lambda k: (uv[k][1], uv[k][0]))
                # Top left, top right, bottom left establish the UV → surface basis.
                a, b, c = corners[:3]
                points = []
                for k in (a, b, c):
                    p = rotated([v * s for v, s in zip(local[k], node["scale"])], rotation)
                    points.append(tuple(t + o for t, o in zip(p, origin)))
                yield Face((uv[a], uv[b], uv[c]), points, rotated(normals[a], rotation),
                           node["name"].lower(), parent, material)

    for root in document["scenes"][document["scene"]]["nodes"]:
        yield from visit(root, (0, 0, 0), "")


def surface(face):
    name, material = face.part, face.material
    if "nostril" in name or "nasal slit" in name or "mouth seam" in name or "pupil" in name:
        return "ink"
    if material in ("eye", "joint", "horn", "claw", "membrane"):
        return material
    if any(k in name for k in ("sternum", "belly", "lower jaw", "throat shield", "throat plate",
                                "pale neck scute", "ventral", "chin", "breast shield")):
        return "belly"
    if "wing" in face.bone:
        return "spar"
    if any(k in face.bone for k in ("leg", "shin", "shank", "foot")):
        return "limb"
    if face.bone in ("head", "jaw"):
        if any(k in name for k in ("crest", "crown", "brow", "vane", "spur", "blade")):
            return "crest"
        return "face"
    if material == "plate":
        # Give the wingless drake a continuous patch across three rows of armor.
        if name.startswith(("dorsal_shield_", "shield_lip_")) and name.split("_")[-2] in ("02", "03", "04"):
            return "saddle"
        return "flank" if "flank" in name or "lateral" in name else "plate"
    return "hide"


def anatomical_slot(species, role, face):
    name = face.part
    if role in ("horn", "claw") or "cranial crest" in name or "swept brow crest" in name:
        return HORNS
    if role == "membrane" or (species == "drake" and name.startswith("flank_")):
        return WING
    if (name.startswith(("dorsal blade", "shield_lip_")) or
            name in ("vertebral scute", "shoulder plate")):
        return BACK_SECONDARY
    if role in ("plate", "saddle", "flank") or (role == "hide" and face.normal[1] > 0.34):
        return BACK_PRIMARY
    return BODY


def pigment(pattern, role, x, y, z, normal_y, s, t):
    # Mirroring the transverse coordinate gives homologous markings to both wings.
    x = abs(x)
    if role == "ink":
        return INK
    if role == "eye":
        if 0.16 < s < 0.39 and 0.12 < t < 0.36:
            return BELLY
        return INK if abs(s - 0.53) < 0.075 and 0.2 < t < 0.84 else EYE
    if role == "joint":
        return SHADOW
    if role in ("horn", "claw"):
        return HORN_BASE if normal_y < -0.35 or (z + y) * 5 % 1 < 0.14 else HORN
    if role == "crest":
        return ACCENT if normal_y > 0.40 else RIM
    if role == "belly" or (role in ("hide", "face") and normal_y < -0.66):
        return BELLY_BAND if (z * 3.5 + x * 0.8) % 1 < 0.21 else BELLY
    if role == "spar":
        return ACCENT if normal_y > 0.58 else (SHADOW if normal_y < -0.25 else HIDE)
    if role == "limb":
        bar = (y * 3.2 + 0.32 * sin(z * 4.4)) % 1
        return INK if bar < 0.12 else (PLATE if bar < 0.34 else HIDE)

    wing = role == "membrane"
    # A wing is broad in X/Z and tilts up in Y. Across the back, the projection
    # wraps down the animal's sides so a bar crosses the spine and both flanks.
    v = x + (0.29 if wing else -0.78) * y
    u = z + (0.13 * y if wing else 0)
    spotted_patch = pattern == "mosaic" and (wing or role in ("flank", "saddle"))
    if pattern == "mosaic":
        motif = jaguar if spotted_patch or (role == "hide" and abs(normal_y) < 0.58) else mackerel
    else:
        motif = MOTIFS[pattern]
    paint = motif(u, v)
    if paint is not None:
        if pattern == "mackerel" and paint == RIM and role in ("plate", "saddle") and normal_y > 0.6:
            return ACCENT
        return paint
    if wing or spotted_patch:
        secondary = (0.80 * u - 0.77 * v + 0.21 * sin(v * 4)) % 1 < 0.31
        if spotted_patch:
            return PATCH_ALT if secondary else PATCH
        return WEB_ALT if secondary else WEB
    if role in ("plate", "flank", "saddle"):
        return PLATE if normal_y >= -0.2 else SHADOW
    return HIDE if normal_y > -0.35 else SHADOW


def paint_species(species):
    directory = ASSETS / "textures/entity"
    with Image.open(directory / f"{species}.png") as reference:
        width, height = (size * RESOLUTION for size in reference.size)
    atlases = {pattern: Image.new("L", (width, height), HIDE) for pattern in PATTERNS}
    outputs = [(pattern, img.load()) for pattern, img in atlases.items()]
    scale = MOTIF_SCALE[species]
    for face in read_faces(ASSETS / f"dragon_frames/{species}/s5.glb"):
        role = surface(face)
        slot = anatomical_slot(species, role, face)
        (u0, v0), (u1, _), (_, v1) = face.uv
        x0, y0, x1, y1 = round(u0 * width), round(v0 * height), round(u1 * width), round(v1 * height)
        origin, right, bottom = face.xyz
        across = [b - a for a, b in zip(origin, right)]
        down = [c - a for a, c in zip(origin, bottom)]
        # Extend each island through half the source gutter to avoid pale edge texels.
        for py in range(max(0, y0 - RESOLUTION), min(height, y1 + RESOLUTION)):
            t = (min(max(py, y0), y1 - 1) + 0.5 - y0) / (y1 - y0)
            start = [a + dy * t for a, dy in zip(origin, down)]
            for px in range(max(0, x0 - RESOLUTION), min(width, x1 + RESOLUTION)):
                s = (min(max(px, x0), x1 - 1) + 0.5 - x0) / (x1 - x0)
                x, y, z = [(a + dx * s) * scale for a, dx in zip(start, across)]
                for name, pixels in outputs:
                    color = pigment(name, role, x, y, z, face.normal[1], s, t)
                    # The second back palette colors surface markings and the sculpted ridge.
                    marked_back = slot == BACK_PRIMARY and color in (INK, RIM, ACCENT, BELLY)
                    channel = BACK_SECONDARY if marked_back else slot
                    pixels[px, py] = (channel << 4) | color
    for pattern, img in atlases.items():
        dest = ASSETS / f"dragon_frames/{species}/{pattern}_paint.png"
        img.convert("RGB").save(dest, optimize=True)
    return species


if __name__ == "__main__":
    with ProcessPoolExecutor(max_workers=4) as pool:
        for finished in pool.map(paint_species, MOTIF_SCALE):
            print(f"Painted {len(PATTERNS)} five-slot masks for {finished}")
