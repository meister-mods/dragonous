package io.github.meistermods.dragonous.entity;

import net.minecraft.nbt.CompoundTag;

public record DragonAppearance(DragonPalette body, DragonPalette wing, DragonPalette backPrimary,
    DragonPalette backSecondary, DragonPalette horn, DragonPattern pattern) {
  public static final DragonAppearance DEFAULT = new DragonAppearance(DragonPalette.TIDE,
      DragonPalette.AMETHYST, DragonPalette.JADE, DragonPalette.EMBER, DragonPalette.AMBER,
      DragonPattern.MACKEREL);

  public DragonPalette palette(DragonPart part) {
    return switch (part) {
      case BODY -> body;
      case WING -> wing;
      case BACK_PRIMARY -> backPrimary;
      case BACK_SECONDARY -> backSecondary;
      case HORN -> horn;
    };
  }

  public DragonAppearance withPalette(DragonPart part, DragonPalette color) {
    return new DragonAppearance(part == DragonPart.BODY ? color : body,
        part == DragonPart.WING ? color : wing, part == DragonPart.BACK_PRIMARY ? color : backPrimary,
        part == DragonPart.BACK_SECONDARY ? color : backSecondary, part == DragonPart.HORN ? color : horn,
        pattern);
  }

  public DragonAppearance withPattern(DragonPattern next) {
    return new DragonAppearance(body, wing, backPrimary, backSecondary, horn, next);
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
    var appearance = DEFAULT.withPattern(DragonPattern.fromId(tag.getString("Pattern"), DEFAULT.pattern));
    for (var part : DragonPart.values()) {
      appearance = appearance.withPalette(part,
          DragonPalette.fromId(palettes.getString(part.id()), DEFAULT.palette(part)));
    }
    return appearance;
  }
}
