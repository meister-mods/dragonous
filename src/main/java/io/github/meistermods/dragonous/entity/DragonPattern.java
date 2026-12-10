package io.github.meistermods.dragonous.entity;

import java.util.Locale;

public enum DragonPattern {
  MACKEREL,
  JAGUAR,
  FISSURES,
  FERN,
  DIAMONDS,
  MOSAIC;

  private final String id = name().toLowerCase(Locale.ROOT);

  public String id() {
    return id;
  }

  static DragonPattern fromId(String id, DragonPattern fallback) {
    for (var value : values()) {
      if (value.id.equals(id)) return value;
    }
    return fallback;
  }
}
