"""Build the Dragon Wilds hamlets as native 1.20.1 structure templates."""

import gzip
import random
import struct
from pathlib import Path


OUTPUT = Path(__file__).resolve().parents[1] / "src/main/resources/data/dragonous/structures/hamlet"
SIZE = 49
GROUND = 4
DIRECTIONS = ["north", "east", "south", "west"]


def nbt_type(value):
    return {int: 3, str: 8, list: 9, dict: 10}[type(value)]


def string(value):
    data = value.encode("utf-8")
    return struct.pack(">H", len(data)) + data


def nbt(value):
    if isinstance(value, str):
        return string(value)
    if isinstance(value, int):
        return struct.pack(">i", value)
    if isinstance(value, list):
        tag = nbt_type(value[0]) if value else 0
        return struct.pack(">Bi", tag, len(value)) + b"".join(map(nbt, value))
    return b"".join(bytes([nbt_type(v)]) + string(k) + nbt(v) for k, v in value.items()) + b"\x00"


class Hamlet:
    def __init__(self, seed):
        self.rand = random.Random(seed)
        self.blocks = {}
        self.palette = {}

    def block(self, x, y, z, name, *, data=None, **properties):
        pos = (x, y + GROUND, z)
        assert 0 <= x < SIZE and 0 <= z < SIZE and 0 <= pos[1] < 17, pos
        state = (name, tuple(sorted(properties.items())))
        if state not in self.palette:
            self.palette[state] = len(self.palette)
        self.blocks[pos] = (self.palette[state], data)

    def terrace(self, x, z, surface, headroom):
        for y in range(-GROUND, 0):
            self.block(x, y, z, "dirt" if y < -1 else "coarse_dirt")
        self.block(x, 0, z, surface)
        for y in range(1, headroom + 1):
            self.block(x, y, z, "air")

    def road(self, x, z, stone=False):
        mix = ["gravel", "cobblestone", "andesite", "mossy_cobblestone"] if stone else [
            "dirt_path", "dirt_path", "dirt_path", "coarse_dirt", "gravel"]
        self.terrace(x, z, self.rand.choice(mix), 5)

    def save(self, name):
        palette = []
        for block, props in self.palette:
            state = {"Name": "minecraft:" + block}
            if props:
                state["Properties"] = dict(props)
            palette.append(state)
        blocks = []
        for pos, (state, data) in sorted(self.blocks.items(), key=lambda entry: (entry[0][1], entry[0][0], entry[0][2])):
            record = {"pos": list(pos), "state": state}
            if data:
                record["nbt"] = data
            blocks.append(record)
        structure = {"DataVersion": 3465, "size": [SIZE, 17, SIZE], "palette": palette, "blocks": blocks, "entities": []}
        OUTPUT.mkdir(parents=True, exist_ok=True)
        (OUTPUT / (name + ".nbt")).write_bytes(gzip.compress(b"\x0a\x00\x00" + nbt(structure), mtime=0))


class Plot:
    """Local x runs along the front wall, local z runs from the doorway into the house."""

    def __init__(self, hamlet, front_x, front_z, west):
        self.hamlet = hamlet
        self.x = front_x
        self.z = front_z
        self.turns = 1 if west else 3

    def point(self, u, v):
        return (self.x - v, self.z + u) if self.turns == 1 else (self.x + v, self.z - u)

    def block(self, u, y, v, block, **props):
        x, z = self.point(u, v)
        if "facing" in props and props["facing"] in DIRECTIONS:
            props["facing"] = DIRECTIONS[(DIRECTIONS.index(props["facing"]) + self.turns) % 4]
        if props.get("axis") in ("x", "z"):
            props["axis"] = "z" if props["axis"] == "x" else "x"
        self.hamlet.block(x, y, z, block, **props)

    def ground(self, u, v, block="grass_block", headroom=9):
        self.hamlet.terrace(*self.point(u, v), block, headroom)


# Wall infill, framing, roof, bed linen, workstation, number of beds.
HOUSES = {
    "weaver": ("white_terracotta", "dark_oak", "oak", "cyan", "loom", 2),
    "baker": ("bricks", "oak", "spruce", "brown", "smoker", 1),
    "farm": ("packed_mud", "spruce", "mud_brick", "yellow", "composter", 2),
    "hunter": ("spruce_planks", "dark_oak", "deepslate_tile", "green", "fletching_table", 2),
    "shepherd": ("calcite", "spruce", "spruce", "light_gray", "cauldron", 1),
}


def cottage(p, style):
    infill, frame, roof, linen, job, beds = HOUSES[style]
    w = 4 if beds == 2 else 3  # half-width between corner timbers
    d = 7 if style in ("farm", "hunter") else 6
    b = p.block
    for u in range(-w - 1, w + 2):
        for v in range(-2, d + 2):
            p.ground(u, v)
    for u in range(-w, w + 1):
        for v in range(d + 1):
            exterior = abs(u) == w or v in (0, d)
            b(u, -1, v, "cobblestone")
            b(u, 0, v, "mossy_cobblestone" if exterior and (u + v) % 5 == 0 else "cobblestone" if exterior else "spruce_planks")
            if not exterior:
                continue
            corner = abs(u) == w and v in (0, d)
            post = corner or (abs(u) == w and v == d // 2) or (v == d and u == 0)
            for y in range(1, 4):
                b(u, y, v, frame + "_log" if post else infill)
            b(u, 4, v, frame + "_log", axis="x" if v in (0, d) else "z")
            if not post and ((v in (0, d) and abs(u) == w - 1) or (abs(u) == w and v in (2, d - 2))):
                b(u, 2, v, "glass_pane")
    for y, half in ((1, "lower"), (2, "upper")):
        b(0, y, 0, "oak_door", facing="north", hinge="left", half=half)
    b(0, 1, -1, "air")
    for side in (-1, 1):
        b(side, 3, -1, "spruce_stairs", facing="south", half="top")
    b(0, 3, -1, "spruce_slab", type="top")
    b(1, 2, -1, "lantern", hanging="true")

    # Stair courses continue over the gable ends and meet under a slab ridge.
    for u in range(-w - 1, w + 2):
        y = 4 + w + 1 - abs(u)
        for v in range(-1, d + 2):
            if u:
                b(u, y, v, roof + "_stairs", facing="east" if u < 0 else "west")
            else:
                b(u, y, v, roof + "_slab", type="bottom")
        for v in (0, d):
            for gable_y in range(5, y):
                b(u, gable_y, v, frame + "_log" if u == 0 else infill)
    b(0, 6, 0, "oak_trapdoor", facing="north", half="top", open="true")
    for u in range(-w + 1, w):
        b(u, 4, d // 2, frame + "_log", axis="x")
    b(0, 3, d // 2, "lantern", hanging="true")

    for i in range(beds):
        u = (-1 if i == 0 else 1) * (w - 1)
        b(u, 1, d - 2, linen + "_bed", facing="south", part="foot")
        b(u, 1, d - 1, linen + "_bed", facing="south", part="head")
        role = "farmer" if style == "farm" else style
        # Residents share a household by their cottage entrance, even across chunk borders.
        b(u, 1, d - 3, "structure_block", mode="data",
          data={"id": "minecraft:structure_block", "mode": "DATA", "metadata": f"{role}@{p.x},{p.z}"})
        # One reachable workstation per resident so both can restock on their own.
        facing = "east" if u < 0 else "west"
        b(u, 1, 1, job, **({"facing": facing} if job in ("loom", "smoker") else {}))
    shelf = w - 2 if beds == 2 else w - 1
    b(shelf, 1, 1, "barrel", facing="up")
    b(shelf, 2, 1, "flower_pot")
    b(0, 1, d - 1, "oak_stairs", facing="south")
    if style == "baker":
        for y in range(1, 9):
            b(w - 1, y, d - 1, "bricks")
        b(w - 1, 1, d - 1, "furnace", facing="north")
        b(w - 1, 9, d - 1, "campfire", lit="true")
        for u in (w - 1, w):
            b(u, 1, -1, "hay_block", axis="z")
    elif style == "weaver":
        for u in range(-w, -1):
            for v in (-2, -1):
                b(u, 3, v, "cyan_carpet" if u % 2 else "white_carpet")
                b(u, 2, v, "spruce_slab", type="top")
        b(-w, 1, -2, "oak_fence")
        b(-2, 1, -2, "barrel", facing="up")
    elif style == "hunter":
        for v in (2, 3, 4):
            b(w + 1, 1, v, "stripped_spruce_log", axis="z")
        b(w + 1, 2, 3, "target")
        b(-w, 1, -1, "grindstone", facing="north", face="floor")
    elif style == "shepherd":
        b(-w, 1, -1, "barrel", facing="up")
        b(w, 1, -1, "white_wool")
        b(w - 1, 1, -1, "light_gray_wool")
    else:
        b(w, 1, -1, "hay_block", axis="z")
        b(w - 1, 1, -1, "hay_block", axis="x")
        b(w, 2, -1, "hay_block", axis="z")


def field(p, variant):
    b = p.block
    for u in range(-6, 7):
        for v in range(11):
            edge = abs(u) == 6 or v in (0, 10)
            p.ground(u, v, "coarse_dirt", 4)
            if edge:
                if u == 0 and v == 0:
                    b(u, 1, v, "oak_fence_gate", facing="north")
                else:
                    b(u, 1, v, "oak_fence")
            elif u in (-3, 3):
                b(u, 0, v, "water")
                if v == 5:
                    b(u, 0, v, "oak_slab", type="top", waterlogged="true")
            elif v == 5 or u == 0:
                b(u, 0, v, "dirt_path")
            else:
                crop = ("wheat" if variant else "carrots") if u < 0 else "beetroots" if v > 5 else "potatoes"
                maximum = 3 if crop == "beetroots" else 7
                b(u, 0, v, "farmland", moisture="7")
                b(u, 1, v, crop, age=str(p.hamlet.rand.randint(maximum - 2, maximum)))
    b(-5, 1, 9, "composter", level="4")
    b(5, 1, 1, "pumpkin")
    b(5, 1, 9, "hay_block", axis="z")


def sheepfold(h):
    """The shepherd's pen leaves a path between the gate and the main lane."""
    for x in range(26, 31):
        for z in range(31, 38):
            edge = x in (26, 30) or z in (31, 37)
            h.terrace(x, z, "coarse_dirt" if edge else "grass_block", 5)
            if (x, z) == (26, 34):
                h.block(x, 1, z, "spruce_fence_gate", facing="west")
            elif x in (26, 30) and z in (31, 37):
                h.block(x, 1, z, "stripped_spruce_log")
                h.block(x, 2, z, "lantern" if (x, z) == (26, 37) else "spruce_slab")
            elif edge:
                h.block(x, 1, z, "spruce_fence")
    h.terrace(25, 34, "dirt_path", 4)
    # Vegetation runs after structures. Cover the grassy half with a small lean-to and
    # use a hard-packed apron at the gate so trees can't grow into a spawn position.
    for z in range(32, 37):
        h.block(27, 0, z, "gravel" if z % 2 else "packed_mud")
        h.block(30, 3, z, "stripped_spruce_log", axis="z")
    for z in (31, 37):
        for y in (1, 2, 3):
            for x in (28, 30):
                h.block(x, y, z, "stripped_spruce_log")
        h.block(29, 3, z, "stripped_spruce_log", axis="x")
    for z in range(31, 38):
        h.block(28, 4, z, "spruce_stairs", facing="east")
        h.block(29, 4, z, "spruce_planks")
        h.block(30, 4, z, "spruce_stairs", facing="west")
    h.block(30, 2, 34, "lantern", hanging="true")
    h.block(29, 0, 32, "water_cauldron", level="3")
    for z in (33, 35):
        h.block(28, 1, z, "structure_block", mode="data",
                data={"id": "minecraft:structure_block", "mode": "DATA", "metadata": "sheep"})


def common(h, variant):
    # Covered draw-well. The bell stands on the apron and leaves both sides of the lane open.
    x, z = (24, 22) if variant else (23, 25)
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            for y in (-2, -1, 0):
                h.block(x + dx, y, z + dz, "water" if dx == dz == 0 else "stone_bricks")
            if (dx, dz) != (0, 0):
                h.block(x + dx, 1, z + dz, "andesite_slab", type="bottom")
    for dx in (-1, 1):
        h.block(x + dx, 1, z, "mossy_stone_bricks")
        for y in (2, 3):
            h.block(x + dx, y, z, "spruce_fence")
    for dx in range(-2, 3):
        h.block(x + dx, 4, z, "stripped_spruce_log", axis="x")
        h.block(x + dx, 5, z, "spruce_slab", type="bottom")
        for dz in (-1, 1):
            h.block(x + dx, 4, z + dz, "spruce_stairs", facing="south" if dz < 0 else "north")
    h.block(x, 3, z, "chain", axis="y")
    h.block(x, 2, z, "chain", axis="y")
    h.block(28, 1, 25, "stone_bricks")
    h.block(28, 2, 25, "bell", attachment="floor", facing="west")
    for x, z in ((19, 21), (29, 29), (23, 6), (25, 40)):
        h.terrace(x, z, "cobblestone", 4)
        h.block(x, 1, z, "cobblestone_wall")
        h.block(x, 2, z, "spruce_fence")
        h.block(x, 3, z, "lantern")


def build(name, variant):
    h = Hamlet(1204 + variant)
    # The last seven blocks at either end of the lane follow the generated hillside.
    for z in range(7, 42):
        x = 24 + (1 if z < 16 else -1 if z > 32 else 0)
        for dx in range(-1, 2):
            h.road(x + dx, z)
        if z % 3 == variant:
            h.road(x + (2 if z % 2 else -2), z)
    for x in range(19, 30):
        for z in range(18, 30):
            if (x in (19, 29) and z in (18, 29)):
                continue
            h.road(x, z, stone=True)
    west = ("weaver", "baker", "farm") if variant else ("field", "baker", "hunter")
    east = ("field", "hunter", "shepherd") if variant else ("farm", "weaver", "shepherd")
    for is_west, plots in ((True, west), (False, east)):
        for i, (z, style) in enumerate(zip((8, 23, 39), plots)):
            x = (15 if is_west else 33) + ((i + variant) % 2)
            for lane_x in range(min(x, 24), max(x, 24) + 1):
                for dz in (-1, 0, 1):
                    h.road(lane_x, z + dz, stone=19 <= lane_x <= 29 and 18 <= z + dz <= 29)
            p = Plot(h, x, z, is_west)
            if style == "field":
                field(p, variant)
            else:
                cottage(p, style)
            for v in (-2, -1):
                p.ground(0, v, "dirt_path", 2)
    common(h, variant)
    sheepfold(h)
    h.save(name)


if __name__ == "__main__":
    build("barleyfold", 0)
    build("flaxfield", 1)
