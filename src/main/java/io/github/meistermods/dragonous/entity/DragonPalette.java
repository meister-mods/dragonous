package io.github.meistermods.dragonous.entity;

import java.util.Locale;

public enum DragonPalette {
  TIDE, AMBER, EMBER, JADE, AMETHYST;

  private final String id = name().toLowerCase(Locale.ROOT);

  public String id() {
    return id;
  }

  static DragonPalette fromId(String id, DragonPalette fallback) {
    for (var value : values()) {
      if (value.id.equals(id)) return value;
    }
    return fallback;
  }
}
