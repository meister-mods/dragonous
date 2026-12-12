package io.github.meistermods.dragonous.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.item.ModItems;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Attach a pair of satchels to the animated rib cage of each supplied model. */
final class PannierLayer extends RenderLayer<DragonAnimal, DragonModel> {
  private final ItemRenderer renderer;
  private final ItemStack pack = new ItemStack(ModItems.PANNIERS.get());

  PannierLayer(DragonRenderer parent, ItemRenderer renderer) {
    super(parent);
    this.renderer = renderer;
  }

  @Override
  public void render(
      PoseStack poses,
      MultiBufferSource buffers,
      int light,
      DragonAnimal dragon,
      float swing,
      float amount,
      float partial,
      float age,
      float yaw,
      float pitch) {
    if (!dragon.hasPanniers() || dragon.isInvisible()) return;
    poses.pushPose();
    getParentModel().root().translateAndRotate(poses);
    getParentModel().body().translateAndRotate(poses);
    float scale = dragon.getGrowthStage() == 4 ? .81F : 1;
    poses.scale(scale, scale, scale);
    switch (dragon.getSpecies()) {
      case DRAGON -> pair(poses, buffers, light, dragon, 0, .40F, 0, .15F, .63F);
      case DRAKE -> pair(poses, buffers, light, dragon, 0, .48F, -.13F, .02F, .62F);
      case WYVERN -> pair(poses, buffers, light, dragon, 0, .33F, -.10F, -.14F, .47F);
      case SKY_DRAGON -> pair(poses, buffers, light, dragon, -.08F, .15F, 0, .125F, .32F);
    }
    poses.popPose();
  }

  private void pair(
      PoseStack poses,
      MultiBufferSource buffers,
      int light,
      DragonAnimal dragon,
      float center,
      float width,
      float y,
      float z,
      float size) {
    for (int side = -1; side <= 1; side += 2) {
      poses.pushPose();
      poses.translate(center + side * width, y, z);
      poses.mulPose(Axis.YP.rotationDegrees(side * 90));
      poses.mulPose(Axis.ZP.rotationDegrees(180));
      poses.scale(size, size, 4.5F * size);
      renderer.renderStatic(
          pack,
          ItemDisplayContext.NONE,
          light,
          OverlayTexture.NO_OVERLAY,
          poses,
          buffers,
          dragon.level(),
          dragon.getId());
      poses.popPose();
    }
  }
}
