"""Rebuild the entity paint masks from the shipped stage-five GLBs. Requires Pillow.

Run python3 tools/paint_dragon_designs.py from the project root. All five growth
stages share the adult UVs. Markings are painted in the resting animal's space
so they cross UV seams from the back onto the flanks and upper legs.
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

# R/G are coat pigments, B is their mix. A holds the independent marking layer.
(HIDE, SHADOW, PLATE, WEB, WEB_ALT, INK, RIM, ACCENT, BELLY,
 BELLY_BAND, HORN, HORN_BASE, EYE, PATCH, PATCH_ALT) = range(15)
BASE, BACK, MARKINGS, IVORY = (i << 4 for i in range(4))


def smooth(low, high, value):
    f = max(0.0, min(1.0, (value - low) / (high - low)))
    return f * f * (3 - 2 * f)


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
    joint_origin: tuple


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
        joint_origin = origin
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
                           node["name"].lower(), parent, material, box, joint_origin)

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
        return "plate"
    return "hide"


class DorsalProfile:
    """Follow the spine, sides and limb roots of the animal in its resting pose."""
    def __init__(self, faces):
        core = [f for f in faces if surface(f) in ("face", "hide", "belly")]
        leg_roots = {f.joint_origin[2] for f in faces
                     if f.bone.startswith(("fore_leg_", "hind_leg_"))}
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
                        slices[k].append((p[0] + t * (q[0] - p[0]), p[1] + t * (q[1] - p[1])))
        self.bands = []
        for k in range(count):
            nearby = [point for row in slices[max(0, k-1):k+2] for point in row]
            if not nearby:
                # Bridge gaps between disconnected neck, body or tail meshes.
                nearest = min((i for i, row in enumerate(slices) if row), key=lambda i: abs(i-k))
                nearby = slices[nearest]
            xs, ys = zip(*nearby)
            low, high = min(ys), max(ys)
            mid = (min(xs) + max(xs)) * .5
            radius = max(.045, (max(xs) - min(xs)) * .5)
            z = self.start + (k + .5) * self.step
            # Extend the coat a little farther down the shoulder and the haunch.
            distance = min((abs(z - root) for root in leg_roots), default=float("inf"))
            lobe = 1 - smooth(.06, .16 + .50 * (high - low), distance)
            self.bands.append((low, high, mid, radius, lobe))

    def sample(self, x, y, z):
        station = max(0, min(len(self.bands) - 1, (z - self.start) / self.step - .5))
        left = int(station)
        a = self.bands[left]
        b = self.bands[min(left + 1, len(self.bands) - 1)]
        t = station - left
        low, high, mid, radius, lobe = (start + t * (end - start) for start, end in zip(a, b))
        height = (y - low) / max(.075, high - low)
        width = abs(x - mid)
        side = smooth(.18, .86, width / radius)
        # The same field passes through armor, lateral skin and the thigh beneath it.
        # Near the centerline it exposes the belly; at the hip it descends toward the knee.
        reach = height + side * (.27 + .23 * lobe)
        back = smooth(.04, .89, reach)
        belly = (1 - side) * (1 - smooth(-.04, .35, height))
        markings = smooth(.01, .67, reach) * smooth(-.34, .08, height)
        return back, belly, markings, width, max(0, high - y)


def is_ivory(face, role):
    return role in ("horn", "claw") or "cranial crest" in face.part or "swept brow crest" in face.part


def paint_motif(pattern, u, v, spotted):
    if pattern == "mosaic":
        # Crossfade the rosettes and bars around the side, across armor and skin alike.
        _, bars = mackerel(u, v)
        _, spots = jaguar(u, v)
        return INK, bars + (spots - bars) * spotted
    return MOTIFS[pattern](u, v)


def shade(role, x, y, z, s, t, scale, profile, near, ivory):
    """Return the coat blend and, on patterned skin, the motif strength and coordinates."""
    if role == "ink":
        return BASE + INK, BASE + INK, 0, None
    if role == "eye":
        if .16 < s < .39 and .12 < t < .36:
            return BASE + BELLY, BASE + BELLY, 0, None
        pigment = INK if abs(s-.53) < .075 and .20 < t < .84 else EYE
        return BASE + pigment, BASE + pigment, 0, None

    upper, belly, strength, width, depth = profile.sample(x, y, z)
    wing = smooth(.22, .98, width * scale) if role in ("membrane", "spar") else 0
    upper += (.92 - upper) * wing
    strength += (1 - strength) * wing
    signed_weight = upper - .67 * belly * (1 - wing)
    base = BASE + HIDE
    back = BASE + BELLY_BAND if signed_weight < 0 else BACK + (WEB if role == "membrane" else PLATE)
    weight = abs(signed_weight)
    if ivory or near:
        distance = min((box.distance(x, y, z) for box in near), default=1) * scale
        if ivory:
            # The darkest part of the *white* material is the root, closest to skin.
            return IVORY + HORN_BASE, IVORY + HORN, .23 + .77*smooth(0, .105, distance), None
        root = 1 - smooth(.005, .10, distance)
        if root > 0:
            # Feather the ivory root onto the adjacent skin.
            source = back if weight >= .5 else base
            return source, IVORY + HORN_BASE, root * .95, None
    if strength == 0 or role in ("face", "crest", "spar"):
        return base, back, weight, None
    # Unwrap from the local spine over the rib cage and down the leg, rather than
    # starting another copy of the motif on each plate or limb. Bending the stripes
    # with depth follows the shoulder/haunch without introducing a horizontal hem.
    u = (z + .15 * depth * sin(3 * z * scale) * (1 - wing) + .13 * y * wing) * scale
    v = (width + .90 * depth * (1 - wing) + .29 * y * wing) * scale
    spotted = max(wing, smooth(.08, .53, depth * scale))
    return base, back, weight, (strength, u, v, spotted)


def paint_species(species):
    directory = ASSETS / "textures/entity"
    with Image.open(directory / f"{species}.png") as reference:
        width, height = (size * RESOLUTION for size in reference.size)
    atlases = {pattern: Image.new("RGBA", (width, height), (0, 0, 0, 255)) for pattern in PATTERNS}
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
                base, back, coat_mix, marking = shade(
                    role, x, y, z, s, t, scale, profile, near, ivory)
                mix = round(255 * coat_mix)
                for pattern, pixels in outputs:
                    overlay = 255
                    if marking is not None:
                        strength, u, v, spotted = marking
                        pigment, coverage = paint_motif(pattern, u, v, spotted)
                        amount = round(127 * strength * coverage)
                        if amount:
                            overlay = (128 if pigment == RIM else 0) + 127 - amount
                    pixels[px, py] = (base, back, mix, overlay)
    for pattern, img in atlases.items():
        dest = ASSETS / f"dragon_frames/{species}/{pattern}_paint.png"
        img.save(dest, optimize=True)
    return species


if __name__ == "__main__":
    with ProcessPoolExecutor(max_workers=4) as pool:
        for finished in pool.map(paint_species, MOTIF_SCALE):
            print(f"Painted {len(PATTERNS)} blended masks for {finished}")
