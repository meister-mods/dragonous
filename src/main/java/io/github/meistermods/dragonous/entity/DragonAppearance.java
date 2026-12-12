package io.github.meistermods.dragonous.entity;

import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;

public record DragonAppearance(
    DragonPalette base,
    DragonPalette back,
    DragonPalette markings,
    DragonPattern pattern,
    DragonMorph morph) {
  public DragonAppearance(
      DragonPalette base, DragonPalette back, DragonPalette markings, DragonPattern pattern) {
    this(base, back, markings, pattern, DragonMorph.COMMON);
  }

  public static final DragonAppearance DEFAULT =
      new DragonAppearance(
          DragonPalette.TIDE, DragonPalette.JADE, DragonPalette.TIDE, DragonPattern.MACKEREL);

  /** Nestmates share their base and back colors, with occasional individual markings. */
  public static DragonAppearance forNest(long worldSeed, BlockPos nest, RandomSource individual) {
    RandomSource family = RandomSource.create(worldSeed).forkPositional().at(nest);
    DragonPalette[] colors = DragonPalette.values();
    DragonPattern[] patterns = DragonPattern.values();
    DragonPalette base = Util.getRandom(colors, family);
    DragonPalette back = Util.getRandom(colors, family);
    DragonPalette markings = family.nextBoolean() ? base : back;
    DragonPattern pattern = Util.getRandom(patterns, family);
    if (individual.nextInt(4) == 0) markings = Util.getRandom(colors, individual);
    if (individual.nextInt(5) == 0) pattern = Util.getRandom(patterns, individual);
    return new DragonAppearance(base, back, markings, pattern, DragonMorph.spontaneous(individual));
  }

  public DragonPalette palette(DragonPart part) {
    return switch (part) {
      case BASE -> base;
      case BACK -> back;
      case MARKINGS -> markings;
    };
  }

  public void writeTo(CompoundTag tag) {
    var palettes = new CompoundTag();
    for (var part : DragonPart.values()) {
      palettes.putString(part.id(), palette(part).id());
    }
    tag.put("Palettes", palettes);
    tag.putString("Pattern", pattern.id());
    tag.putString("Morph", morph.id());
  }

  CompoundTag toTag() {
    var tag = new CompoundTag();
    writeTo(tag);
    return tag;
  }

  public static DragonAppearance fromTag(CompoundTag tag) {
    var palettes = tag.getCompound("Palettes");
    return new DragonAppearance(
        readPalette(palettes, DragonPart.BASE, "body"),
        readPalette(palettes, DragonPart.BACK, "back_primary"),
        readPalette(palettes, DragonPart.MARKINGS, "back_secondary"),
        DragonPattern.fromId(tag.getString("Pattern"), DEFAULT.pattern),
        DragonMorph.read(tag.getString("Morph")));
  }

  private static DragonPalette readPalette(CompoundTag palettes, DragonPart part, String oldKey) {
    String key = palettes.contains(part.id(), Tag.TAG_STRING) ? part.id() : oldKey;
    return DragonPalette.fromId(palettes.getString(key), DEFAULT.palette(part));
  }
}
