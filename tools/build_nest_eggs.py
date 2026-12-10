"""Bake the clutch models and their two tintable pixel-art layers."""

import json
from pathlib import Path

from PIL import Image


ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/dragonous"
# Each row records height and half-width of a shell layer from the bedding up.
SHELLS = {
    "dragon": [(1, 2), (3, 3), (1, 3), (2, 2.5), (1, 2), (1, 1)],
    "drake": [(1, 2.5), (2, 3.5), (1, 3.5), (1, 2.5), (1, 1.5)],
    "sky_dragon": [(1, 1.5), (3, 2.5), (1, 2.5), (2, 2), (2, 1.5), (1, 1)],
    "wyvern": [(1, 2), (2, 3), (1, 3), (1, 2.5), (1, 2), (1, 1)],
}


def write_model(path, data):
    file = ASSETS / (path + ".json")
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(data, separators=(",", ":")) + "\n")


def save_texture(path, image):
    file = ASSETS / "textures" / (path + ".png")
    file.parent.mkdir(parents=True, exist_ok=True)
    image.save(file)


def model(name, side):
    x, z = (4, 4) if side else (8, 10)
    scale = 0.85 if side else 1.0
    elements = []
    y = 0
    for row, (rise, width) in enumerate(SHELLS[name]):
        radius = round(width * scale, 2)
        top = round(y + rise * scale, 2)
        faces = {
            direction: {"texture": "#shell", "tintindex": int(row == 2)}
            for direction in ("north", "south", "east", "west", "up", "down")
        }
        elements.append({
            "from": [x - radius, y, z - radius],
            "to": [x + radius, top, z + radius],
            "faces": faces,
        })
        y = top
    texture = "dragonous:block/nest_shell"
    return {"textures": {"particle": texture, "shell": texture}, "elements": elements}


def item_textures(form, filename):
    # Silhouette widths from tip to base, in inventory pixels. Bands follow the shell curvature.
    widths = [
        [2, 4, 6, 6, 8, 8, 10, 10, 12, 12, 10, 10, 6],
        [3, 5, 7, 9, 11, 11, 13, 13, 13, 11, 9, 5],
        [2, 2, 4, 4, 6, 6, 8, 8, 10, 10, 10, 8, 6, 4],
        [2, 4, 4, 6, 8, 8, 10, 10, 12, 12, 10, 8, 4],
    ][form]
    shell = Image.new("RGBA", (16, 16))
    bands = Image.new("RGBA", (16, 16))
    y0 = 15 - len(widths)
    for row, width in enumerate(widths):
        left = (16 - width) // 2
        for x in range(left, left + width):
            y = row + y0
            edge = min(x - left, left + width - 1 - x)
            value = 226 if x < 8 else 194
            if edge == 0:
                value = 148 if x < 8 else 109
            if row == len(widths) - 1:
                value = 115
            if row < len(widths) // 2 and x == left + 1:
                value = 252
            color = (value, value, value, 255)
            shell.putpixel((x, y), color)
            arc = abs(x - 7) // 3 if form % 2 == 0 else (12 - x) // 3
            band = row + arc in (len(widths) // 2, len(widths) // 2 + 3)
            speckle = form == 1 and (x + row) % 7 == 0 and edge >= 2
            if band or speckle:
                bands.putpixel((x, y), color)
    save_texture("item/" + filename, shell)
    save_texture("item/" + filename + "_bands", bands)


def bake():
    texture = Image.new("RGB", (16, 16))
    for y in range(16):
        for x in range(16):
            shade = 247 if (x + 7 * y) % 11 else 221
            texture.putpixel((x, y), (shade, shade, shade))
    save_texture("block/nest_shell", texture)

    parts = []
    for form, name in enumerate(SHELLS):
        path = "block/nest_egg/" + name
        write_model("models/" + path, model(name, False))
        write_model("models/" + path + "_side", model(name, True))
        main = "dragonous:" + path
        corner = main + "_side"
        parts.extend([
            {"when": {"form": str(form)}, "apply": {"model": main}},
            {"when": {"form": str(form), "eggs": "2|3"}, "apply": {"model": corner}},
            {"when": {"form": str(form), "eggs": "3"}, "apply": {"model": corner, "y": 90}},
        ])
        filename = "nest_egg" if form == 0 else "nest_egg_" + name
        item_textures(form, filename)
        base = "dragonous:item/" + filename
        item = {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": base, "layer1": base + "_bands"},
        }
        if form == 0:
            item["overrides"] = [
                {
                    "predicate": {"dragonous:egg_species": i / 4},
                    "model": "dragonous:item/nest_egg_" + species,
                }
                for i, species in enumerate(SHELLS) if i
            ]
        write_model("models/item/" + filename, item)
    write_model("blockstates/nest_egg", {"multipart": parts})


if __name__ == "__main__":
    bake()
