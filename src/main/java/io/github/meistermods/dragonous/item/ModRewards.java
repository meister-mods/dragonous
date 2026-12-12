package io.github.meistermods.dragonous.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Insert what fits and reserve any remainder for the player who earned it. */
public final class ModRewards {
  public static void give(ServerPlayer player, ItemStack reward) {
    player.getInventory().add(reward);
    if (!reward.isEmpty()) {
      var dropped = player.drop(reward, false);
      if (dropped != null) dropped.setTarget(player.getUUID());
    }
  }

  private ModRewards() {}
}
