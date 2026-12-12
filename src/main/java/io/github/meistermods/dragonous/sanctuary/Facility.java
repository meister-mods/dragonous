package io.github.meistermods.dragonous.sanctuary;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public enum Facility {
  TROUGH(Blocks.HAY_BLOCK),
  HATCHERY(Blocks.HONEYCOMB_BLOCK),
  INFIRMARY(Blocks.BREWING_STAND),
  OBSERVATORY(Blocks.LECTERN),
  RUNWAY(Blocks.SMOOTH_STONE),
  RESERVOIR(Blocks.AMETHYST_BLOCK),
  WATCH(Blocks.BELL),
  WORKSHOP(Blocks.SMITHING_TABLE);

  public final Block block;

  Facility(Block block) {
    this.block = block;
  }

  public Component title() {
    return Component.translatable("sanctuary.dragonous." + name().toLowerCase(Locale.ROOT));
  }
}
