package io.github.meistermods.dragonous;

import java.util.UUID;
import net.minecraft.world.inventory.SimpleContainerData;

/** Vanilla menu packets carry signed shorts. Split coordinates and field IDs without truncation. */
public final class MenuNumbers extends SimpleContainerData {
  public MenuNumbers(int size) {
    super(size);
  }

  public void setInt(int slot, int value) {
    set(slot, (short) value);
    set(slot + 1, (short) (value >>> 16));
  }

  public int getInt(int slot) {
    return (get(slot) & 0xffff) | get(slot + 1) << 16;
  }

  public static int fieldId(UUID id) {
    return (int) (id.getMostSignificantBits() >>> 32);
  }

  public static String displayId(int code) {
    return "#" + java.util.HexFormat.of().toHexDigits(code);
  }
}
