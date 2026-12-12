package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.server.packs.resources.ResourceManager;

final class DragonModel extends HierarchicalModel<DragonAnimal> {
  private final DragonFrame[] frames = new DragonFrame[DragonAnimal.ADULT_STAGE];
  private DragonFrame current;

  DragonModel(ResourceManager resources, DragonSpecies species) {
    for (int i = 0; i < frames.length; i++) {
      frames[i] = DragonFrame.load(resources, species.frameName, i + 1);
    }
    current = frames[frames.length - 1];
  }

  @Override
  public ModelPart root() {
    return current.root();
  }

  ModelPart body() {
    return current.bones().get("body");
  }

  @Override
  public void setupAnim(
      DragonAnimal animal,
      float limbSwing,
      float limbSwingAmount,
      float ageInTicks,
      float netHeadYaw,
      float headPitch) {
    current = frames[Math.min(animal.getGrowthStage(), frames.length) - 1];
    DragonAnimation.pose(
        current, animal, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
  }
}
