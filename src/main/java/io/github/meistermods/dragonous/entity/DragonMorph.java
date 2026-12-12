package io.github.meistermods.dragonous.entity;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;

/** A rare color trait overlays, but never replaces, the three inherited pigment choices. */
public enum DragonMorph {
  COMMON,
  ALBINO,
  MELANISTIC,
  STAR_EYED;

  public String id() {
    return name().toLowerCase(Locale.ROOT);
  }

  public Component label() {
    return Component.translatable("morph.dragonous." + id());
  }

  static DragonMorph read(String id) {
    for (var morph : values()) if (morph.id().equals(id)) return morph;
    return COMMON;
  }

  static DragonMorph spontaneous(RandomSource random) {
    return switch (random.nextInt(256)) {
      case 0 -> ALBINO;
      case 1 -> MELANISTIC;
      case 2 -> STAR_EYED;
      default -> COMMON;
    };
  }

  public static DragonMorph inherit(DragonMorph mother, DragonMorph father, RandomSource random) {
    var candidate = random.nextBoolean() ? mother : father;
    if (candidate != COMMON && random.nextBoolean()) return candidate;
    return spontaneous(random);
  }
}
