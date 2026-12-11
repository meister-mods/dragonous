package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(
    modid = Dragonous.MOD_ID,
    bus = Mod.EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class ShieldModel {
  @SubscribeEvent
  public static void setup(FMLClientSetupEvent event) {
    event.enqueueWork(
        () ->
            ItemProperties.register(
                ForgeRegistries.ITEMS.getValue(
                    ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "drake_plate_shield")),
                ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "blocking"),
                (stack, level, entity, seed) ->
                    entity != null && entity.isUsingItem() && entity.getUseItem() == stack
                        ? 1
                        : 0));
  }

  private ShieldModel() {}
}
