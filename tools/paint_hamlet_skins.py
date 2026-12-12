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
    "mason": (
        ("9e9186", "a94e32", "99442c", "edb568"),
        ("a99f92", "a24d37", "a55839", "ddaa5c"),
        ("ada091", "a6583b", "874335", "e7b974"),
        ("b2a394", "a64733", "994534", "dfa058"),
    ),
    "cartographer": (
        ("505477", "2b625c", "285355", "e1a448"),
        ("494c69", "29605e", "255158", "e6ac57"),
        ("555470", "366860", "2a5354", "e2b36c"),
        ("4f5373", "2c6053", "28514a", "d9a343"),
    ),
    "apothecary": (
        ("394639", "653660", "552950", "a5a746"),
        ("434d36", "673763", "5d2a52", "acaf55"),
        ("445241", "72446c", "5b335a", "a5ae5f"),
        ("424d32", "652f5d", "54294f", "a6a84a"),
    ),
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
        ("984b39", "dfc8a0", "efe1c5", "687589"),
        ("824234", "d4bd98", "e5d5b7", "687982"),
        ("a45c45", "deceaf", "e7ddc8", "6b7688"),
        ("914b40", "e2cda9", "f0e2cb", "667a89"),
    ),
    "weaver": (
        ("414d68", "954c50", "7f4b63", "ca9a58"),
        ("454864", "a34e4a", "81526e", "cc995b"),
        ("48576d", "925355", "765064", "d1a56b"),
        ("4c506c", "9c505d", "90566c", "c49761"),
    ),
    "shepherd": (
        ("727044", "d5be98", "634735", "a16044"),
        ("666e4a", "c6b498", "5d4337", "97583e"),
        ("797449", "decba8", "704c37", "9e6346"),
        ("636c48", "cbbca2", "604537", "955b42"),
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


# Torso panels translated from docs/images/hamlet-workwear-concept.jpg.
# Dots expose the tunic. The shoulders, sides and hems join these panels below.
# o/O/s = outer cloth/light/shadow, t = trim, h/H = leather/light,
# c/C = hood/shadow, l = pale linen. Coordinates read left to right on each face.
GARMENTS = {
    "mason": {
        "front": (".o....o.", ".O....o.", ".o....O.", ".toOOot.", ".Ooooos.", ".ooOoss.",
                  ".Ooooos.", "soooOooo", "hHhtthhh", "oOoosooo", "otohhlso", "oosOOOos"),
        "back":  (".O....o.", ".o....o.", "..O..o..", "..o..o..", "...Oo...", "...oO...",
                  "..o..O..", ".o....O.", "hhHHhhHh", ".o....o.", "........", "........"),
    },
    "cartographer": {
        "front": ("ooC..Coo", "ooOooOoo", "oOsotoOo", "os..t.so", "s.h..hos", ".h...h.l",
                  "ll...hl.", "lL...h..", "hHhttHhh", "ll..thHH", "lL...Hth", ".l...hhh"),
        "back":  ("cccccccc", "scCccCcs", "oOocccOo", "ooOccooO", "soOoosoo", "soOoosOo",
                  "osoOosoo", "oOsoOoso", "oOsoOoso", "oosoOoso", "oosoOoso", "oOsoOosO"),
    },
    "apothecary": {
        "front": ("ccC..Ccc", "oOoccoOo", "otttrRro", "ts..trst", "s...l..s", "....t...",
                  "........", "....t...", "hHhhHhHh", ".l.l.hhH", "rRrrRhHh", "rr.rrhhh"),
        "back":  ("ccCccCcc", "coCccCoc", "oOccccOo", "oOoCCooO", "ooottOoo", "ootsstoO",
                  "otOooOto", "toOsoOot", "ooOsoOos", "ooOsoOos", "ooOsoOos", "ooOsoOos"),
    },
    "baker": {
        "front": (".O....O.", ".o....o.", "..O..O..", "..OOOO..", "..oOoo..", "..oooo..",
                  ".Oooooo.", "oOOOOooo", "OOooooOO", "tsoooOos", "ttoooOos", "ttoooOos"),
        "back":  (".O....o.", ".o....O.", "..O..o..", "..o..O..", "...Oo...", "...oO...",
                  "..o..O..", ".o....O.", "ooOooOoo", "..oOOo..", "..O..o..", ".Oo..Oo."),
    },
    "weaver": {
        "front": (".....sto", "....stoO", "....stoO", "...stoOs", "..stoOs.", "..stoOs.",
                  ".stoOs..", "stoOs...", "hHHhhHhh", ".H.stoO.", "HlhstoO.", "HlhstoO."),
        "back":  ("ots.....", "Oots....", "Oots....", "sOots...", ".sOots..", ".sOots..",
                  "..sOots.", "...sOots", "hhHhhHhh", "........", "........", "........"),
    },
    "shepherd": {
        "front": ("ccc..ccc", "OcccccsO", "oOcccOoo", "OoohHooO", "ooOs.ooo", "oos..sOo",
                  "Os....os", "s......s", "hhHhHHhh", "....h...", "....h...", "........"),
        "back":  ("cccccccc", "ccCCCCcc", "Occcccco", "oOccccoO", "oosccOoo", "oOossoOo",
                  "ooooOOos", "soOooooo", "ooosooOo", "sOooooso", "ooOooOos", "s.osoos."),
    },
}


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
        if role == "shepherd":
            # A stray forelock and broken ends at the nape above the folded hood.
            if side == "front":
                draw.line((0, 1, 2, 0), fill=dye(hair, 13))
                draw.line((4, 0, 3, 2), fill=dye(hair, -9))
                draw.point((6, 1), fill=dye(hair, 9))
            elif side in ("right", "left", "back"):
                ends = {"right": (6, 6, 5, 4, 3, 2, 2, 1), "left": (1, 2, 2, 3, 4, 5, 6, 6),
                        "back": (6, 6, 7, 6, 5, 6, 6, 7)}[side]
                for x, end in enumerate(ends):
                    draw.line((x, end-1, x, end), fill=dye(hair, s-14))
                    draw.point((x, end-2), fill=dye(hair, s+9))
            return
        if role in ("baker", "weaver", "mason"):
            if side == "bottom":
                return
            if side == "top":
                fabric(draw, side, w, h, cap)
                draw.line((1, 6, 5, 2), fill=dye(cap, s-15))
                draw.line((2, 6, 6, 2), fill=dye(cap, s+9))
                return
            # A folded front edge and a low nape. Leave both brows unobstructed.
            depths = {"front": (2, 2, 1, 1, 1, 1, 2, 2), "right": (4, 4, 4, 3, 3, 2, 2, 2),
                      "left": (2, 2, 2, 3, 3, 4, 4, 4), "back": (4, 4, 5, 5, 5, 5, 4, 4)}
            for x, hem in enumerate(depths[side]):
                draw.line((x, 0, x, hem), fill=dye(cap, s))
                draw.point((x, hem), fill=dye(cap, s-20))
                draw.point((x, hem-1), fill=dye(cap, s+16))
            if role == "weaver":
                draw.line((0, 2, 4, 0), fill=dye(cap, s-22))
                if side == "back":
                    draw.rectangle((4, 4, 5, 6), fill=dye(cap, s-23))
                    draw.line((5, 5, 7, 7), fill=dye(cap, s+8))
                    draw.line((4, 5, 3, 7), fill=dye(cap, s))
            return
        hood = role == "apothecary" or (role == "hunter" and variant != 1)
        straw = role == "cartographer" or (role == "farmer" and variant != 1)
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
                if role == "apothecary":
                    draw.line((1, 1, 6, 1), fill=dye(trim, 4))
                    for x in (0, 7):
                        draw.line((x, 2, x, 6), fill=dye(trim, -8))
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
        s = SHADE[side]
        if role in GARMENTS:
            if side in ("front", "back"):
                inks = {"o": dye(outer, s), "O": dye(outer, s+16), "s": dye(outer, s-24),
                        "r": dye("bf475b", s), "R": dye("ffb896", s), "L": dye(linen, s-20),
                        "t": dye(trim, s), "h": dye(hide, s-19), "H": dye(hide, s+21),
                        "l": dye(linen, s+15), "c": dye(cap, s), "C": dye(cap, s-25)}
                for y, row in enumerate(GARMENTS[role][side]):
                    for x, mark in enumerate(row):
                        if mark != ".":
                            draw.point((x, y), fill=inks[mark])
            elif side == "top":
                if role in ("shepherd", "cartographer", "apothecary"):
                    fabric(draw, side, w, h, cap)
                else:
                    straps = (1, 6) if role in ("baker", "mason") else (5, 6, 7)
                    for x in straps:
                        draw.line((x, 0, x, h-1), fill=dye(trim if role == "weaver" and x == 6 else outer, s))
            elif side in ("left", "right"):
                draw.line((0, 8, w-1, 8), fill=dye(outer if role == "baker" else hide, s-12))
                if role == "baker" and side == "right":
                    draw.rectangle((1, 9, 3, 11), fill=dye(trim, s))
                    draw.line((1, 9, 1, 11), fill=dye(trim, s-22))
                if role == "weaver" and side == "right":
                    draw.line((0, 7, 3, 7), fill=dye(outer, s))
                    draw.rectangle((2, 9, 3, 11), fill=dye(hide, s+12))
                    draw.point((3, 10), fill=dye(linen, s+12))
                if role in ("shepherd", "cartographer", "apothecary"):
                    for x in range(w):
                        hem = (10, 9, 7, 6)[x if side == "right" else 3-x]
                        draw.line((x, 0, x, hem), fill=dye(outer, s))
                        draw.point((x, hem), fill=dye(outer, s-19))
                        draw.point((x, hem-2), fill=dye(outer, s+12))
                    draw.line((0, 0, 3, 0), fill=dye(cap, s))
            return
        if side in ("top", "bottom"):
            return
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
        elif side == "back" and role == "worker":
            draw.line((1, 0, 5, 7), fill=dye(outer, -16))
            draw.line((6, 0, 2, 7), fill=dye(outer, 7))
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
        color = shirt if role in ("hunter", "weaver", "shepherd", "cartographer", "mason") else linen
        fabric(draw, side, w, h, "a37590" if role == "apothecary" else color)
        if side == "bottom":
            fabric(draw, side, w, h, skin)
        elif side != "top":
            cuff = 9 if role in ("hunter", "cartographer", "apothecary") else 6
            draw.rectangle((0, cuff+1, 3, 11), fill=dye(skin, s))
            draw.point((3, 10), fill=dye(skin, s-12))
            draw.line((1, 11, 3, 11), fill=dye(skin, s-12))

    def sleeve(draw, side, w, h):
        s = SHADE[side]
        if side == "bottom":
            return
        if role in GARMENTS:
            if side == "top":
                fabric(draw, side, w, h, outer if role == "shepherd" else shirt)
                return
            if role == "mason":
                draw.line((0, 5, 3, 5), fill=dye(shirt, s+16))
                draw.line((0, 6, 3, 6), fill=dye(shirt, s-18))
                draw.rectangle((0, 8, 3, 11), fill=dye("504545", s))
                draw.line((0, 8, 3, 8), fill=dye("746361", s))
            elif role in ("cartographer", "apothecary"):
                for x, end in enumerate((4, 3, 3, 2) if side == "front" else (3, 4, 5, 5)):
                    draw.line((x, 0, x, end), fill=dye(outer, s))
                    edge = trim if role == "apothecary" else cap
                    draw.point((x, end), fill=dye(edge, s-10))
                draw.line((0, 8, 3, 8), fill=dye(linen, s-12))
            elif role == "shepherd":
                hem = {"front": (4, 5, 4, 5), "back": (6, 5, 6, 5),
                       "right": (6, 5, 5, 4), "left": (4, 5, 5, 6)}[side]
                for x, end in enumerate(hem):
                    draw.line((x, 0, x, end), fill=dye(outer, s))
                    draw.point((x, end), fill=dye(outer, s-18))
                    draw.point((x, end-2), fill=dye(outer, s+14))
                draw.line((0, 6, 3, 6), fill=dye(shirt, s-18))
            elif role == "baker":
                draw.rectangle((0, 0, 3, 4), fill=dye(shirt, s))
                draw.line((1, 1, 1, 3), fill=dye(shirt, s+12))
                draw.line((0, 5, 3, 5), fill=dye(linen, s+17))
                draw.line((0, 6, 3, 6), fill=dye(linen, s-18))
            else:
                draw.line((0, 6, 3, 6), fill=dye(shirt, s-24))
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
            if role == "shepherd":
                draw.rectangle((0, 1, 3, 7), fill=dye(trim, s-4))
                for y in (2, 5):
                    draw.line((0, y, 3, y+1), fill=dye(trim, s-29))
                    draw.line((0, y+1, 3, y+2), fill=dye(trim, s+12))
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
            if role in GARMENTS:
                hem = {"baker": 7, "weaver": 7, "shepherd": 2, "mason": 4,
                       "apothecary": 8, "cartographer": 5}[role]
                draw.rectangle((0, 0, 3, hem), fill=dye(shirt, s))
                draw.line((0, hem, 3, hem), fill=dye(shirt, s-18))
                fold = 2 if left else 1
                draw.line((fold, 1, fold, hem-1), fill=dye(shirt, s+8))
                if role == "mason" and side == "front":
                    start, end = (0, 2) if left else (1, 3)
                    draw.rectangle((start, 0, end, 5), fill=dye(outer, s))
                    draw.line((start, 4, end, 4), fill=dye(trim, s-6))
                    draw.line((start, 0, end, 0), fill=dye(outer, s-16))
                if role in ("cartographer", "apothecary"):
                    if side == "back":
                        draw.rectangle((0, 0, 3, 8), fill=dye(outer, s))
                        draw.line((fold, 0, fold, 7), fill=dye(outer, s-19))
                        draw.line((0, 7, 3, 7), fill=dye(trim, s-6))
                    elif side == "front":
                        stripe = trim if role == "apothecary" else linen
                        draw.line((0, hem-1, 3, hem-1), fill=dye(stripe, s-12))
                        draw.line((0 if left else 3, 0, 0 if left else 3, hem), fill=dye(stripe, s-28))
                if role == "baker" and side == "front":
                    start, end = (0, 2) if left else (1, 3)
                    draw.rectangle((start, 0, end, 6), fill=dye(outer, s))
                    draw.line((start, 6, end, 6), fill=dye(outer, s-14))
                    draw.line((1 if left else 3, 1, 1 if left else 3, 5), fill=dye(outer, s+10))
                if role == "baker" and not left and side in ("front", "right"):
                    start, end = (0, 1) if side == "front" else (1, 3)
                    draw.rectangle((start, 0, end, 3), fill=dye(trim, s))
                    draw.line((start, 2, end, 2), fill=dye(linen, s))
                    draw.point((start, 4), fill=dye(trim, s-18))
                if role == "weaver" and side == "front":
                    if left:
                        draw.rectangle((0, 0, 2, 3), fill=dye(outer, s))
                        draw.line((0, 0, 0, 4), fill=dye(trim, s))
                        draw.line((2, 0, 2, 2), fill=dye(outer, s+16))
                        draw.point((2, 4), fill=dye(outer, s-12))
                    else:
                        draw.point((1, 0), fill=dye(hide, s+18))
                        draw.line((3, 0, 3, 3), fill=dye(outer, s-18))
                if role == "shepherd" and side == "back":
                    for x, end in enumerate((0, 1, 2, 3) if left else (3, 2, 1, 0)):
                        draw.line((x, 0, x, end), fill=dye(outer, s))
                        draw.point((x, end), fill=dye(outer, s-20))
                return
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
