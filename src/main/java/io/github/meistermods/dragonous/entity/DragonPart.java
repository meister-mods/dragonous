package io.github.meistermods.dragonous.entity;

import java.util.Locale;

/** The order matches the editable color sources in the paint masks. */
public enum DragonPart {
  BASE,
  BACK,
  MARKINGS;

  private final String id = name().toLowerCase(Locale.ROOT);

  public String id() {
    return id;
  }
}
