package io.github.meistermods.dragonous.entity;

import net.minecraft.world.entity.EntityDimensions;

public enum DragonSpecies {
  // Body width excludes wings and tail. Heights are measured from the five posed source models.
  DRAGON("dragon", "dragon", 1.25F, 0.820F, 1.137F, 1.529F, 1.976F, 2.444F),
  DRAKE("drake", "drake", 1.35F, 0.436F, 0.584F, 0.770F, 1.004F, 1.266F),
  SKY_DRAGON("sky_dragon", "sky", 0.85F, 0.501F, 0.694F, 0.912F, 1.131F, 1.377F),
  WYVERN("wyvern", "wyvern", 1.12F, 0.657F, 0.945F, 1.273F, 1.702F, 2.221F);

  public final String id;
  public final String frameName;
  private final EntityDimensions[] dimensions;

  DragonSpecies(String id, String frameName, float adultWidth, float... heights) {
    this.id = id;
    this.frameName = frameName;
    dimensions = new EntityDimensions[heights.length];
    float adultHeight = heights[heights.length - 1];
    for (int i = 0; i < heights.length; i++) {
      dimensions[i] = EntityDimensions.scalable(adultWidth * heights[i] / adultHeight, heights[i]);
    }
  }

  EntityDimensions dimensions(int stage) {
    return dimensions[stage - 1];
  }

  boolean canCarryRider() {
    return this == DRAGON || this == DRAKE;
  }
}
