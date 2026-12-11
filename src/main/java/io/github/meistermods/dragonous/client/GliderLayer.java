package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(
    modid = Dragonous.MOD_ID,
    bus = Mod.EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class GliderLayer<T extends LivingEntity, M extends EntityModel<T>>
    extends ElytraLayer<T, M> {
  private static final ResourceLocation GLIDER =
      ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "membrane_glider");
  private static final ResourceLocation TEXTURE =
      ResourceLocation.fromNamespaceAndPath(
          Dragonous.MOD_ID, "textures/entity/membrane_glider.png");

  private GliderLayer(RenderLayerParent<T, M> parent, EntityModelSet models) {
    super(parent, models);
  }

  @Override
  public boolean shouldRender(ItemStack stack, T entity) {
    return GLIDER.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
  }

  @Override
  public ResourceLocation getElytraTexture(ItemStack stack, T entity) {
    return TEXTURE;
  }

  @SubscribeEvent
  public static void register(EntityRenderersEvent.AddLayers event) {
    for (var skin : event.getSkins()) {
      if (event.getPlayerSkin(skin) instanceof PlayerRenderer player)
        player.addLayer(new GliderLayer<>(player, event.getEntityModels()));
    }
    ArmorStandRenderer stand = event.getEntityRenderer(EntityType.ARMOR_STAND);
    if (stand != null) stand.addLayer(new GliderLayer<>(stand, event.getEntityModels()));
  }
}
