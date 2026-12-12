package io.github.meistermods.dragonous;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Called at the server action that actually earned each player's advancement. */
public final class DragonProgress {
  public static void award(ServerPlayer player, String path) {
    award(player, path, "earned");
  }

  public static void award(ServerPlayer player, String path, String criterion) {
    var id = ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "wilds/" + path);
    var advancement = player.server.getAdvancements().getAdvancement(id);
    if (advancement != null) player.getAdvancements().award(advancement, criterion);
  }

  private DragonProgress() {}
}
