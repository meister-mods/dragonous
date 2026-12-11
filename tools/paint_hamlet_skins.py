"""Build the original villagers' 64 × 64 wide-arm Minecraft player skins (Pillow)."""

from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path
from PIL import Image, ImageDraw


OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/dragonous/textures/entity/hamlet"


@dataclass(frozen=True)
class Person:
    skin: str
    hair: str
    eyes: str
    linen: str
    breeches: str
    hide: str


# A person's face is the same in every outfit, including after taking up farming.
PEOPLE = (
    Person("cd946a", "603b30", "536b58", "d2c2a5", "555553", "73513a"),
    Person("965f48", "392e2d", "493b32", "cfbfa7", "55494d", "78523a"),
    Person("e0b390", "a8a397", "657c81", "c6baa1", "595147", "664936"),
    Person("b78260", "493631", "586451", "cfc5b6", "555650", "644939"),
)

# Tunic, apron or mantle, headwear, and woven trim, in the order of the four faces.
WARDROBES = {
    "worker": (
        ("5b707c", "856246", "80534b", "c6a872"),
        ("985744", "636c70", "b9aa8d", "c9ad7b"),
        ("7b7661", "654d43", "a8a397", "bfad81"),
        ("687877", "aa9675", "775653", "ceaa78"),
    ),
    "farmer": (
        ("a48761", "6f6c4e", "c3a168", "977848"),
        ("797858", "a89376", "a55945", "d5b483"),
        ("8a725e", "738077", "aa8e5f", "b5915e"),
        ("6b7d83", "9a714f", "c9a66a", "92704e"),
    ),
    "baker": (
        ("9b6b57", "e6d9bf", "eee2c7", "ad8d66"),
        ("806451", "d9c9a9", "e9dcbe", "aa7957"),
        ("7f7066", "e4d8bc", "ded4b9", "9f775c"),
        ("a0785c", "e7dbbc", "f0e5cc", "ac815a"),
    ),
    "weaver": (
        ("586880", "6e5471", "85657e", "d4ad77"),
        ("676080", "715676", "796382", "d7b980"),
        ("566e80", "5c6684", "77738b", "d0b17a"),
        ("685773", "765c79", "95798b", "c2ad79"),
    ),
    "shepherd": (
        ("72745b", "b9ac94", "8b8269", "877858"),
        ("657365", "b5b09a", "807e67", "87775a"),
        ("786d5c", "c3b9a1", "8e8269", "827055"),
        ("667367", "b5ac96", "908768", "827454"),
    ),
    "hunter": (
        ("74634c", "586447", "59684d", "a9a079"),
        ("69544b", "777751", "83705c", "b9a17d"),
        ("687168", "825f4c", "836550", "b6a280"),
        ("695946", "4c6060", "4e6261", "a4956f"),
    ),
}


@lru_cache(maxsize=None)
def dye(hexcolor, light=0):
    """Change value slightly toward warm light or cool, muted shadow."""
    base = bytes.fromhex(hexcolor)
    target = (253, 232, 191) if light >= 0 else (35, 30, 36)
    return tuple(round(v + (end - v) * abs(light) / 100) for v, end in zip(base, target)) + (255,)


# Standard player cuboid unfold. Face lettering follows the visible face, so straps
# and sleeve borders can be painted straight across adjoining UV faces.
SIDES = ("right", "front", "left", "back", "top", "bottom")
SHADE = {"front": 0, "right": -9, "left": -4, "back": -8, "top": 7, "bottom": -20}


def cuboid(atlas, origin, size, face_art):
    u, v = origin
    w, h, d = size
    placements = ((u, v+d, d, h), (u+d, v+d, w, h), (u+d+w, v+d, d, h),
                  (u+2*d+w, v+d, w, h), (u+d, v, w, d), (u+d+w, v, w, d))
    for side, (x, y, width, height) in zip(SIDES, placements):
        tile = Image.new("RGBA", (width, height))
        face_art(ImageDraw.Draw(tile), side, width, height)
        atlas.paste(tile, (x, y))


def fabric(draw, side, width, height, color):
    """A broad light fold and a restrained broken seam, legible at game scale."""
    s = SHADE[side]
    draw.rectangle((0, 0, width-1, height-1), fill=dye(color, s))
    draw.line((0, 1, 0, height-1), fill=dye(color, s-10))
    draw.line((width-2, 1, width-2, min(4, height-1)), fill=dye(color, s+8))
    for x, y in ((2, 2), (1, 5), (4, 3), (3, 8), (6, 10), (1, 11)):
        if x < width and y < height:
            draw.point((x, y), fill=dye(color, s + (7 if (x+y) % 2 else -6)))


def make_skin(role, variant):
    person = PEOPLE[variant]
    shirt, outer, cap, trim = WARDROBES[role][variant]
    skin, hair, eye = person.skin, person.hair, person.eyes
    linen, pants, hide = person.linen, person.breeches, person.hide
    buckle = dye("c1a46b")
    atlas = Image.new("RGBA", (64, 64))

    def head(draw, side, w, h):
        fabric(draw, side, w, h, skin)
        if side == "front":
            draw.line((0, 0, 7, 0), fill=dye(hair, -14))
            draw.line((0, 1, 7, 1), fill=dye(hair, 5))
            draw.point((0, 4), fill=dye(skin, -22))
            draw.point((7, 4), fill=dye(skin, -16))
            draw.line((1, 3, 2, 3), fill=dye(hair, 1))
            draw.line((5, 3, 6, 3), fill=dye(hair, 10))
            for x in (1, 6):
                draw.point((x, 4), fill=dye("ded4bc"))
            for x in (2, 5):
                draw.point((x, 4), fill=dye(eye, -8))
            draw.point((3, 5), fill=dye(skin, 13))
            draw.point((4, 5), fill=dye(skin, -23))
            draw.line((3, 6, 4, 6), fill=dye(skin, -37))
            if variant in (0, 2):
                for x, y in ((0, 5), (7, 5), (1, 6), (6, 6), (2, 7), (5, 7)):
                    draw.point((x, y), fill=dye(hair, 13 if variant == 2 else 20))
                draw.line((2, 6, 5, 6), fill=dye(hair, -4))
                draw.point((3, 6), fill=dye(skin, -35))
                draw.line((2, 7, 5, 7), fill=dye(hair, 6))
            elif variant == 3:
                draw.point((1, 5), fill=dye(skin, -17))
                draw.point((6, 5), fill=dye(skin, -13))
        elif side in ("left", "right"):
            draw.rectangle((0, 0, 7, 2), fill=dye(hair, SHADE[side]))
            at = 0 if side == "right" else 4
            draw.rectangle((at, 2, at+3, 6), fill=dye(hair, -6))
            draw.point((4 if side == "right" else 3, 4), fill=dye(skin, 12))
            draw.point((4 if side == "right" else 3, 5), fill=dye(skin, -24))
        elif side in ("back", "top"):
            fabric(draw, side, w, h, hair)
            if side == "back":
                draw.line((0, 7, 1, 7), fill=dye(skin, -10))
                draw.line((5, 7, 7, 7), fill=dye(skin, -8))

    def headwear(draw, side, w, h):
        s = SHADE[side]
        hood = role == "hunter" and variant != 1
        straw = role == "farmer" and variant != 1
        loose_hair = role == "worker" and variant == 2
        kerchief = variant in (1, 3) and not (hood or straw)
        if side == "bottom":
            return
        if side == "top":
            fabric(draw, side, w, h, hair if loose_hair else cap)
            if not loose_hair:
                draw.line((1, 1, 5, 1), fill=dye(cap, 18))
                draw.line((5, 6, 7, 6), fill=dye(cap, -22))
            return
        if loose_hair:
            depth = {"front": 1, "left": 3, "right": 3, "back": 4}[side]
            draw.rectangle((0, 0, 7, depth), fill=dye(hair, s))
            for x in (0, 1, 4, 6):
                draw.point((x, depth+1), fill=dye(hair, s+5))
            return
        if hood:
            depth = 1 if side == "front" else 7
            draw.rectangle((0, 0, 7, depth), fill=dye(cap, s))
            if side == "front":
                draw.line((0, 1, 0, 6), fill=dye(cap, -14))
                draw.line((7, 1, 7, 6), fill=dye(cap, -22))
                draw.point((1, 2), fill=dye(cap, 10))
                draw.point((6, 2), fill=dye(cap, -16))
            else:
                ridge = 2 if side == "right" else 5
                draw.line((ridge-1, 2, ridge, 5), fill=dye(cap, s+13))
                draw.line((ridge, 5, ridge+1, 7), fill=dye(cap, s-16))
                draw.line((0, 7, 7, 7), fill=dye(cap, s-10))
            return
        depth = 2 if straw or side == "front" else (5 if kerchief else 3)
        draw.rectangle((0, 0, 7, depth), fill=dye(cap, s))
        if straw:
            draw.line((0, 1, 7, 1), fill=dye(trim, s-20))
            draw.line((0, 2, 7, 2), fill=dye(cap, s+14))
            for x in (1, 4, 7):
                draw.point((x, 0), fill=dye(cap, s+10))
        elif kerchief:
            draw.line((0, depth, 7, depth-1), fill=dye(cap, s+17))
            if side == "back":
                draw.rectangle((3, 5, 4, 7), fill=dye(cap, -14))
                draw.point((5, 6), fill=dye(cap, 14))
        else:
            draw.line((0, depth, 7, depth), fill=dye(trim if role == "hunter" else cap, s-22))
            draw.line((1, 0, 4, 0), fill=dye(cap, s+16))

    def torso(draw, side, w, h):
        s = SHADE[side]
        fabric(draw, side, w, h, shirt)
        if side == "top":
            draw.rectangle((2, 1, 5, 2), fill=dye(skin, -23))
        if side == "front":
            draw.line((2, 0, 3, 2), fill=dye(linen, s+6))
            draw.line((5, 0, 4, 2), fill=dye(linen, s-6))
            draw.point((3, 0), fill=dye(skin, -16))
            draw.point((4, 0), fill=dye(skin, -25))
            draw.line((3, 3, 3, 5), fill=dye(shirt, -28))
            for y in (3, 5):
                draw.point((4, y), fill=dye(trim))
        if side not in ("top", "bottom"):
            draw.line((0, 11, w-1, 11), fill=dye(shirt, s-24))

    def coat(draw, side, w, h):
        if side in ("top", "bottom"):
            return
        s = SHADE[side]
        if role == "hunter":
            # The mantle hangs longer at the back and parts at the throat.
            hem = {"front": 2, "right": 3, "left": 3, "back": 5}[side]
            draw.rectangle((0, 0, w-1, hem), fill=dye(outer, s))
            draw.line((0, hem, w-1, hem), fill=dye(outer, s-24))
            if side == "front":
                draw.line((3, 0, 4, 2), fill=(0, 0, 0, 0))
                draw.line((5, 0, 4, 1), fill=dye(outer, s+13))
                draw.point((4, 2), fill=buckle)
            if side in ("front", "back"):
                a, b = (0, 7) if side == "front" else (7, 0)
                draw.line((a, 1, b, 9), fill=dye(hide, -25), width=2)
                draw.line((a, 1, b, 9), fill=dye(hide, 12))
                if side == "front":
                    draw.point((3, 4), fill=buckle)
                else:
                    draw.rectangle((1, 6, 4, 9), fill=dye(hide, -22))
                    draw.line((1, 6, 4, 7), fill=dye(hide, 16))
        elif side == "front":
            # Tied apron bib, with a soft linen (field) or tanned leather (workshop) panel.
            draw.line((1, 0, 2, 3), fill=dye(outer, -18))
            draw.line((6, 0, 5, 3), fill=dye(outer, -10))
            draw.rectangle((2, 3, 5, 7), fill=dye(outer, s))
            draw.line((2, 3, 5, 3), fill=dye(outer, 17))
            draw.rectangle((1, 7, 6, 11), fill=dye(outer, s))
            draw.line((1, 8, 1, 11), fill=dye(outer, -15))
            draw.line((5, 9, 5, 11), fill=dye(outer, 10))
            if role == "weaver":
                for row in (4, 6, 10):
                    draw.line((2, row, 5, row), fill=dye(trim, s))
            elif role == "baker":
                for point in ((3, 5), (5, 7), (4, 10)):
                    draw.point(point, fill=dye("f4eedc", s))
        elif side == "back" and role == "worker":
            draw.line((1, 0, 5, 7), fill=dye(outer, -16))
            draw.line((6, 0, 2, 7), fill=dye(outer, 7))
        if role == "shepherd":
            draw.rectangle((0, 0, w-1, 2), fill=dye(outer, s+12))
            for x in range(0, w, 2):
                draw.point((x, 3), fill=dye(outer, s-5))
        draw.line((0, 8, w-1, 8), fill=dye(hide, s-20))
        if side == "front":
            draw.point((3, 8), fill=buckle)
            if role == "hunter":
                draw.rectangle((6, 8, 7, 10), fill=dye(hide, -20))
                draw.line((6, 8, 7, 8), fill=dye(hide, 16))
        if side == "left":
            draw.rectangle((1, 8, 3, 10), fill=dye(hide, s))
            draw.line((1, 8, 3, 8), fill=dye(hide, 18))
            draw.point((2, 9), fill=dye(trim, -14))

    def arm(draw, side, w, h):
        s = SHADE[side]
        fabric(draw, side, w, h, linen if role != "hunter" else shirt)
        if side == "bottom":
            fabric(draw, side, w, h, skin)
        elif side != "top":
            cuff = 9 if role == "hunter" else 6
            draw.rectangle((0, cuff+1, 3, 11), fill=dye(skin, s))
            draw.point((3, 10), fill=dye(skin, s-12))
            draw.line((1, 11, 3, 11), fill=dye(skin, s-12))

    def sleeve(draw, side, w, h):
        s = SHADE[side]
        if side == "bottom":
            return
        if side == "top":
            fabric(draw, side, w, h, outer if role == "hunter" else shirt)
            return
        draw.rectangle((0, 0, 3, 3), fill=dye(outer if role == "hunter" else shirt, s))
        draw.line((0, 3, 3, 3), fill=dye(outer if role == "hunter" else shirt, s-19))
        if role == "hunter":
            draw.rectangle((0, 6, 3, 9), fill=dye(hide, s))
            draw.line((0, 6, 3, 6), fill=dye(hide, s+18))
            draw.line((0, 9, 3, 9), fill=dye(hide, s-24))
        else:
            draw.line((0, 5, 3, 5), fill=dye(linen, s+17))
            draw.line((0, 6, 3, 6), fill=dye(linen, s-18))

    def leg(draw, side, w, h):
        fabric(draw, side, w, h, hide if side == "bottom" else pants)
        s = SHADE[side]
        if side not in ("top", "bottom"):
            draw.rectangle((0, 7, 3, 11), fill=dye(hide, s-7))
            draw.line((0, 7, 3, 7), fill=dye(hide, s+13))
            draw.line((0, 11, 3, 11), fill=dye(hide, s-38))
            if side == "front":
                draw.line((1, 10, 3, 10), fill=dye(hide, s+11))

    def skirt(left):
        def paint(draw, side, w, h):
            if side in ("top", "bottom"):
                return
            s = SHADE[side]
            if side == "front" and role != "hunter":
                x = 0 if left else 1
                draw.rectangle((x, 0, x+2, 4), fill=dye(outer, s))
                draw.line((x, 4, x+2, 4), fill=dye(outer, s-15))
                draw.point((x+1, 2), fill=dye(outer, s+9))
            else:
                draw.rectangle((0, 0, w-1, 1), fill=dye(shirt, s))
                draw.line((0, 1, w-1, 1), fill=dye(shirt, s-17))
            if role == "hunter":
                draw.line((0, 7, 3, 8), fill=dye(hide, s+24))
                draw.line((0, 9, 3, 8), fill=dye(hide, s+9))
        return paint

    cuboid(atlas, (0, 0), (8, 8, 8), head)
    cuboid(atlas, (32, 0), (8, 8, 8), headwear)
    cuboid(atlas, (16, 16), (8, 12, 4), torso)
    cuboid(atlas, (16, 32), (8, 12, 4), coat)
    for arm_uv, sleeve_uv, leg_uv, boot_uv, left in (
        ((40, 16), (40, 32), (0, 16), (0, 32), False),
        ((32, 48), (48, 48), (16, 48), (0, 48), True),
    ):
        cuboid(atlas, arm_uv, (4, 12, 4), arm)
        cuboid(atlas, sleeve_uv, (4, 12, 4), sleeve)
        cuboid(atlas, leg_uv, (4, 12, 4), leg)
        cuboid(atlas, boot_uv, (4, 12, 4), skirt(left))
    return atlas


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for wardrobe in WARDROBES:
        for face in range(len(PEOPLE)):
            make_skin(wardrobe, face).save(OUT / f"{wardrobe}_{face}.png", optimize=True)
