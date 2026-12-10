"""Rebuild the entity paint masks from the shipped stage-five GLBs. Requires Pillow.

Run python3 tools/paint_dragon_designs.py from the project root. All five growth
stages share the adult UVs. Markings are painted in the resting animal's space
so they cross UV seams and continue onto adjoining armor and membrane strips.
"""

import json
import struct
from concurrent.futures import ProcessPoolExecutor
from dataclasses import dataclass
from math import atan2, ceil, cos, floor, hypot, sin
from pathlib import Path

from PIL import Image


ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/dragonous"
# Native UV rectangles can be only two pixels wide on the narrow membrane strips.
RESOLUTION = 2
# Bring the markings on smaller species into proportion with their bodies.
MOTIF_SCALE = {"dragon": 1.0, "drake": 1.24, "sky": 1.65, "wyvern": 1.05}

# R and G address pigments from dragon_frames/palettes.json. B is the share of G.
(HIDE, SHADOW, PLATE, WEB, WEB_ALT, INK, RIM, ACCENT, BELLY,
 BELLY_BAND, HORN, HORN_BASE, EYE, PATCH, PATCH_ALT) = range(15)
BASE, BACK, MARKINGS, IVORY = (i << 4 for i in range(4))


def smooth(low, high, value):
    f = max(0.0, min(1.0, (value - low) / (high - low)))
    return f * f * (3 - 2 * f)


def blend(left, right, amount):
    return (left, right, round(255 * amount))


def mackerel(u, v):
    """Taper broad dark bars across the back into irregular, softly forked tips."""
    phase = 1.54 * u + 0.21 * sin(4.7 * v + u) + 0.11 * sin(6.2 * v - u)
    center = abs(phase - floor(phase + 0.5))
    width = 0.085 + 0.037 * sin(4.8 * v - 1.6 * u)
    return INK, 0.84 * (1 - smooth(width * 0.55, width + 0.075, center))


def jaguar(u, v):
    """Widely spaced, broken and lobed rings enclose a softer center."""
    row = 1.52 * v + 0.08 * sin(3 * u)
    j = floor(row)
    column = 1.55 * u + 0.5 * (j % 2) + 0.06 * sin(3.7 * v)
    i = floor(column)
    seed = (i * 23 + j * 37) % 29
    x = column - i - 0.50 - 0.06 * sin(seed)
    y = row - j - 0.50 - 0.05 * cos(seed)
    angle = atan2(y, x)
    radius = hypot(x, y)
    center = 0.24 + 0.032 * sin(3 * angle + seed) + 0.021 * cos(5 * angle)
    ring = (1 - smooth(0.032, 0.088, abs(radius - center)))
    gap = 1 - smooth(0.62, 0.97, cos(2 * angle + seed * 1.7))
    dot = 0 if seed % 3 == 0 else 0.56 * (1 - smooth(0.025, 0.09, hypot(x + .025, y - .02)))
    return INK, max(0.91 * ring * gap, dot)


def fissures(u, v):
    """One main vein with short, lighter offshoots."""
    vein = 0.91 * v + 0.42 * u + 0.17 * sin(3.5 * u) + 0.065 * sin(6 * u + 2 * v)
    fault = abs(vein - floor(vein + 0.5))
    fork = abs((1.60 * u - v + 0.09 * sin(3.8 * v) + 0.5) % 1 - 0.5)
    distance = min(fault, fork * 1.55 + fault * 0.28)
    return RIM, 0.82 * (1 - smooth(0.021, 0.084, distance))


def fern(u, v):
    """One midrib with paired, tapering leaflets."""
    stem = 1.05 * v + 0.37 * u + 0.11 * sin(2.5 * u)
    offset = (stem + .5) % 1 - .5
    distance = abs(offset)
    vein = abs((2.20 * u - 1.45 * distance + (0.22 if offset < 0 else 0) + .5) % 1 - .5)
    leaflet = (1 - smooth(.025, .104, vein)) * (1 - smooth(.22, .37, distance))
    midrib = 1 - smooth(.018, .075, distance)
    return RIM, 0.78 * max(midrib, leaflet)


def diamonds(u, v):
    """Loosely spaced, single diamond outlines around a small central facet."""
    row = v * 1.19 + 0.07 * sin(2.6 * u)
    col = u * 1.28 + (floor(row) % 2) * 0.5
    d = abs(col % 1 - 0.5) + 1.1 * abs(row % 1 - 0.5)
    if d < .13:
        return RIM, .68 * (1 - smooth(.04, .13, d))
    return INK, .79 * (1 - smooth(.035, .105, abs(d - .30)))


MOTIFS = {"mackerel": mackerel, "jaguar": jaguar, "fissures": fissures,
          "fern": fern, "diamonds": diamonds}
PATTERNS = (*MOTIFS, "mosaic")


def rotated(point, quaternion):
    x, y, z = point
    a, b, c, w = quaternion
    tx, ty, tz = 2 * (b * z - c * y), 2 * (c * x - a * z), 2 * (a * y - b * x)
    return (x + w * tx + b * tz - c * ty, y + w * ty + c * tx - a * tz,
            z + w * tz + a * ty - b * tx)


@dataclass(eq=False)
class Box:
    center: tuple
    axes: tuple
    half: tuple
    bounds: tuple

    @classmethod
    def from_node(cls, origin, scale, rotation):
        axes = tuple(rotated(axis, rotation) for axis in ((1, 0, 0), (0, 1, 0), (0, 0, 1)))
        half = tuple(s * .5 for s in scale)
        extent = [sum(abs(axis[i]) * h for axis, h in zip(axes, half)) for i in range(3)]
        return cls(origin, axes, half, tuple((p-e, p+e) for p, e in zip(origin, extent)))

    def close_to(self, other, reach):
        return all(lo <= hi2 + reach and lo2 <= hi + reach
                   for (lo, hi), (lo2, hi2) in zip(self.bounds, other.bounds))

    def distance(self, x, y, z):
        dx, dy, dz = x-self.center[0], y-self.center[1], z-self.center[2]
        outside = [max(0, abs(ax*dx + ay*dy + az*dz) - h)
                   for (ax, ay, az), h in zip(self.axes, self.half)]
        return hypot(*outside)


@dataclass
class Face:
    uv: tuple
    xyz: tuple
    normal: tuple
    part: str
    bone: str
    material: str
    box: Box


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
        box = Box.from_node(origin, node["scale"], rotation)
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
                           node["name"].lower(), parent, material, box)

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


class DorsalProfile:
    """Interpolate the belly and back heights along the curved core, across joint seams."""
    def __init__(self, faces):
        core = [f for f in faces if surface(f) in ("face", "hide", "belly")]
        self.start = min(f.box.bounds[2][0] for f in core)
        end = max(f.box.bounds[2][1] for f in core)
        self.step = .065
        count = ceil((end - self.start) / self.step)
        slices = [[] for _ in range(count)]
        for face in core:
            a, b, c = face.xyz
            d = tuple(second + third - first for first, second, third in zip(a, b, c))
            loop = (a, b, d, c, a)
            for k in range(count):
                z = self.start + (k + .5) * self.step
                for p, q in zip(loop, loop[1:]):
                    if min(p[2], q[2]) <= z < max(p[2], q[2]):
                        t = (z - p[2]) / (q[2] - p[2])
                        slices[k].append(p[1] + t * (q[1] - p[1]))
        self.bands = []
        for k in range(count):
            nearby = [y for row in slices[max(0, k-1):k+2] for y in row]
            self.bands.append((min(nearby), max(nearby)) if nearby else self.bands[-1])

    def dorsal_share(self, y, z):
        station = max(0, min(len(self.bands) - 1, (z - self.start) / self.step - .5))
        left = int(station)
        a, b = self.bands[left]
        c, d = self.bands[min(left + 1, len(self.bands) - 1)]
        t = station - left
        low, high = a + t*(c-a), b + t*(d-b)
        fraction = (y - low) / max(.075, high-low)
        return smooth(.30, .87, fraction), fraction


def is_ivory(face, role):
    return role in ("horn", "claw") or "cranial crest" in face.part or "swept brow crest" in face.part


def coat(role, upper, height, wing_extent):
    if role in ("membrane", "spar"):
        # Both structures share the coat field at the shoulder; the outer wing picks up dorsal color.
        upper += (0.92 - upper) * smooth(.13, .85, wing_extent)
        return BASE + HIDE, BACK + (PLATE if role == "spar" else WEB), upper
    if role == "belly":
        return BASE + BELLY_BAND, BASE + HIDE, smooth(-.1, .50, height)
    if role == "limb":
        return BASE + HIDE, BACK + HIDE, upper
    return BASE + HIDE, BACK + PLATE, upper


def paint_motif(pattern, role, u, v):
    if pattern == "mosaic":
        # Spot the outer wings and drake side armor, stripe the spine.
        return jaguar(u, v) if role in ("membrane", "flank", "saddle") else mackerel(u, v)
    return MOTIFS[pattern](u, v)


def shade(role, x, y, z, s, t, scale, profile, near, ivory):
    """Return two pigment endpoints, the coat weight, and whether markings can overlay them."""
    if role == "ink":
        return BASE + INK, BASE + INK, 0, False
    if role == "eye":
        if .16 < s < .39 and .12 < t < .36:
            return BASE + BELLY, BASE + BELLY, 0, False
        pigment = INK if abs(s-.53) < .075 and .20 < t < .84 else EYE
        return BASE + pigment, BASE + pigment, 0, False

    upper, height = profile.dorsal_share(y, z)
    base, back, upper = coat(role, upper, height, abs(x)*scale)
    if ivory or near:
        distance = min((box.distance(x, y, z) for box in near), default=1) * scale
        if ivory:
            # The darkest part of the *white* material is the root, closest to skin.
            return IVORY + HORN_BASE, IVORY + HORN, .23 + .77*smooth(0, .105, distance), False
        root = 1 - smooth(.005, .10, distance)
        if root > 0:
            # Continue the surrounding skin through the same intermediate dorsal tone before ivory.
            source = back if upper >= .5 else base
            return source, IVORY + HORN_BASE, root * .95, False
    markings = role in ("hide", "plate", "saddle", "flank", "membrane")
    return base, back, upper, markings


def paint_species(species):
    directory = ASSETS / "textures/entity"
    with Image.open(directory / f"{species}.png") as reference:
        width, height = (size * RESOLUTION for size in reference.size)
    atlases = {pattern: Image.new("RGB", (width, height)) for pattern in PATTERNS}
    outputs = [(pattern, img.load()) for pattern, img in atlases.items()]
    scale = MOTIF_SCALE[species]
    faces = list(read_faces(ASSETS / f"dragon_frames/{species}/s5.glb"))
    profile = DorsalProfile(faces)
    horns = {f.box for f in faces if is_ivory(f, surface(f))}
    skin = {f.box for f in faces if not is_ivory(f, surface(f))
            and surface(f) in ("face", "belly", "limb", "spar", "crest", "hide")}
    for face in faces:
        role = surface(face)
        ivory = face.box in horns
        adjacent = skin if ivory else horns if face.box in skin else ()
        near = [box for box in adjacent if face.box.close_to(box, .11 / scale)]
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
                x, y, z = [a + dx * s for a, dx in zip(start, across)]
                base, back, dorsal, marked = shade(role, x, y, z, s, t, scale, profile, near, ivory)
                plain = blend(base, back, dorsal)
                wing = role == "membrane"
                u = (z + (0.13*y if wing else 0)) * scale
                v = (abs(x) + (0.29 if wing else -0.78)*y) * scale
                for pattern, pixels in outputs:
                    color = plain
                    if marked:
                        pigment, coverage = paint_motif(pattern, role, u, v)
                        # Pass continuously from base to dorsal coat, then to the marked coat.
                        # The weight returns through the same colors at both edges of a stripe.
                        amount = dorsal * (1 + coverage)
                        if amount > 1:
                            color = blend(back, MARKINGS + pigment, amount - 1)
                        elif coverage > 0:
                            color = blend(base, back, amount)
                    pixels[px, py] = color
    for pattern, img in atlases.items():
        dest = ASSETS / f"dragon_frames/{species}/{pattern}_paint.png"
        img.save(dest, optimize=True)
    return species


if __name__ == "__main__":
    with ProcessPoolExecutor(max_workers=4) as pool:
        for finished in pool.map(paint_species, MOTIF_SCALE):
            print(f"Painted {len(PATTERNS)} blended masks for {finished}")
