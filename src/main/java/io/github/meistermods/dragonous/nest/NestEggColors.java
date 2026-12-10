package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.item.ModItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(
    modid = Dragonous.MOD_ID,
    bus = Mod.EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class NestEggColors {
  private NestEggColors() {}

  private static int pigment(DragonPalette palette, int layer) {
    return switch (palette) {
      case TIDE -> layer == 0 ? 0x83a5ad : 0x526e7b;
      case AMBER -> layer == 0 ? 0xd9b48c : 0x956a47;
      case JADE -> layer == 0 ? 0xa5b79b : 0x627c61;
    };
  }

  @SubscribeEvent
  public static void blocks(RegisterColorHandlersEvent.Block event) {
    var colors = DragonPalette.values();
    event.register(
        (state, level, pos, tint) -> {
          var mix = state.getValue(NestEggBlock.COLORS);
          return pigment(colors[tint == 0 ? mix / colors.length : mix % colors.length], tint);
        },
        NestEggs.BLOCK.get());
  }

  @SubscribeEvent
  public static void items(RegisterColorHandlersEvent.Item event) {
    event.register(
        (stack, tint) -> {
          var egg = NestEgg.fromItem(stack);
          return pigment(
              egg == null
                  ? (tint == 0 ? DragonPalette.TIDE : DragonPalette.JADE)
                  : (tint == 0 ? egg.shell() : egg.bands()),
              tint);
        },
        ModItems.NEST_EGG.get());
  }

  @SubscribeEvent
  public static void setup(FMLClientSetupEvent event) {
    event.enqueueWork(
        () ->
            ItemProperties.register(
                ModItems.NEST_EGG.get(),
                ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "egg_species"),
                (stack, level, entity, seed) -> {
                  var egg = NestEgg.fromItem(stack);
                  return egg == null ? 0 : egg.species().ordinal() / 4F;
                }));
  }
}
