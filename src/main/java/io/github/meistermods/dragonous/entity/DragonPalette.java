package io.github.meistermods.dragonous.entity;

import java.util.Locale;

public enum DragonPalette {
  TIDE,
  AMBER,
  JADE;

  private final String id = name().toLowerCase(Locale.ROOT);

  public String id() {
    return id;
  }

  static DragonPalette fromId(String id, DragonPalette fallback) {
    return switch (id) {
      case "tide", "amethyst" -> TIDE;
      case "amber", "ember" -> AMBER;
      case "jade" -> JADE;
      default -> fallback;
    };
  }
}
