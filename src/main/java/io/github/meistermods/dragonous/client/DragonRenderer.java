package io.github.meistermods.dragonous.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
    modid = Dragonous.MOD_ID,
    bus = Mod.EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class DragonRenderer extends MobRenderer<DragonAnimal, DragonModel> {
  private DragonRenderer(EntityRendererProvider.Context context, DragonSpecies species) {
    super(context, new DragonModel(context.getResourceManager(), species), 0.5F);
    addLayer(new PannierLayer(this, context.getItemRenderer()));
  }

  @SubscribeEvent
  public static void register(EntityRenderersEvent.RegisterRenderers event) {
    for (var species : DragonSpecies.values()) {
      event.registerEntityRenderer(
          ModAnimals.type(species), context -> new DragonRenderer(context, species));
    }
  }

  @Override
  public void render(
      DragonAnimal animal,
      float yaw,
      float partialTick,
      PoseStack poseStack,
      MultiBufferSource buffers,
      int light) {
    shadowRadius = animal.getBbWidth() * 0.4F;
    super.render(animal, yaw, partialTick, poseStack, buffers, light);
  }

  @Override
  protected void scale(DragonAnimal dragon, PoseStack poses, float partialTick) {
    float scale = dragon.elderScale();
    poses.scale(scale, scale, scale);
  }

  @Override
  public ResourceLocation getTextureLocation(DragonAnimal animal) {
    return DragonPaintTextures.texture(animal.getSpecies(), animal.getAppearance());
  }
}
