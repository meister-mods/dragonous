package io.github.meistermods.dragonous.entity;

import java.util.Locale;
import net.minecraft.network.chat.Component;

public enum DragonOrder {
  FOLLOW,
  STAY,
  RETURN,
  GUARD;

  public String id() {
    return name().toLowerCase(Locale.ROOT);
  }

  public Component label() {
    return Component.translatable("order.dragonous." + id());
  }

  public DragonOrder next() {
    return values()[(ordinal() + 1) % values().length];
  }

  public static DragonOrder read(String value, DragonOrder fallback) {
    for (var order : values()) if (order.id().equals(value)) return order;
    return fallback;
  }
}
