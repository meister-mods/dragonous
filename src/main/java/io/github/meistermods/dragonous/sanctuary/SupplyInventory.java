package io.github.meistermods.dragonous.sanctuary;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** Keep the owner's chosen layout, including deliberately split stacks and empty slots. */
public abstract class SupplyInventory extends SimpleContainer {
  protected SupplyInventory() {
    super(9);
  }

  @Override
  public ListTag createTag() {
    var items = new ListTag();
    for (int slot = 0; slot < getContainerSize(); slot++) {
      var stack = getItem(slot);
      if (stack.isEmpty()) continue;
      var entry = stack.save(new CompoundTag());
      entry.putByte("Slot", (byte) slot);
      items.add(entry);
    }
    return items;
  }

  @Override
  public void fromTag(ListTag items) {
    clearContent();
    for (var raw : items) {
      var entry = (CompoundTag) raw;
      int slot = entry.getByte("Slot");
      if (slot >= 0 && slot < getContainerSize()) setItem(slot, ItemStack.of(entry));
    }
  }
}
