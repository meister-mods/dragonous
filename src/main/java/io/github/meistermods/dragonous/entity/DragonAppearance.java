package io.github.meistermods.dragonous.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public record DragonAppearance(
    DragonPalette base, DragonPalette back, DragonPalette markings, DragonPattern pattern) {
  public static final DragonAppearance DEFAULT =
      new DragonAppearance(
          DragonPalette.TIDE, DragonPalette.JADE, DragonPalette.TIDE, DragonPattern.MACKEREL);

  public DragonPalette palette(DragonPart part) {
    return switch (part) {
      case BASE -> base;
      case BACK -> back;
      case MARKINGS -> markings;
    };
  }

  public DragonAppearance withPalette(DragonPart part, DragonPalette color) {
    return switch (part) {
      case BASE -> new DragonAppearance(color, back, markings, pattern);
      case BACK -> new DragonAppearance(base, color, markings, pattern);
      case MARKINGS -> new DragonAppearance(base, back, color, pattern);
    };
  }

  public DragonAppearance withPattern(DragonPattern next) {
    return new DragonAppearance(base, back, markings, next);
  }

  public void writeTo(CompoundTag tag) {
    var palettes = new CompoundTag();
    for (var part : DragonPart.values()) {
      palettes.putString(part.id(), palette(part).id());
    }
    tag.put("Palettes", palettes);
    tag.putString("Pattern", pattern.id());
  }

  CompoundTag toTag() {
    var tag = new CompoundTag();
    writeTo(tag);
    return tag;
  }

  static DragonAppearance fromTag(CompoundTag tag) {
    var palettes = tag.getCompound("Palettes");
    return new DragonAppearance(
        readPalette(palettes, DragonPart.BASE, "body"),
        readPalette(palettes, DragonPart.BACK, "back_primary"),
        readPalette(palettes, DragonPart.MARKINGS, "back_secondary"),
        DragonPattern.fromId(tag.getString("Pattern"), DEFAULT.pattern));
  }

  private static DragonPalette readPalette(CompoundTag palettes, DragonPart part, String oldKey) {
    String key = palettes.contains(part.id(), Tag.TAG_STRING) ? part.id() : oldKey;
    return DragonPalette.fromId(palettes.getString(key), DEFAULT.palette(part));
  }
}
