package io.github.meistermods.dragonous.entity;

import java.util.Locale;

/** The order matches the five anatomical slots in the paint masks. */
public enum DragonPart {
  BODY, WING, BACK_PRIMARY, BACK_SECONDARY, HORN;

  private final String id = name().toLowerCase(Locale.ROOT);

  public String id() {
    return id;
  }
}
