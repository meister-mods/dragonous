package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import java.util.List;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
  private static final DeferredRegister<Item> ITEMS =
      DeferredRegister.create(ForgeRegistries.ITEMS, Dragonous.MOD_ID);
  public static final RegistryObject<Item> WILDS_CHARM =
      ITEMS.register("wilds_charm", () -> new WildsCharm(new Item.Properties().stacksTo(1)));
  private static final List<RegistryObject<ForgeSpawnEggItem>> EGGS =
      List.of(
          egg(DragonSpecies.DRAGON, 0x577C84, 0xAFBA98),
          egg(DragonSpecies.DRAKE, 0xAC8257, 0x70533E),
          egg(DragonSpecies.SKY_DRAGON, 0xA7B6AD, 0x577C84),
          egg(DragonSpecies.WYVERN, 0x76876E, 0x4C6655));

  private static RegistryObject<ForgeSpawnEggItem> egg(
      DragonSpecies species, int shell, int spots) {
    return ITEMS.register(
        species.id + "_spawn_egg",
        () ->
            new ForgeSpawnEggItem(
                () -> ModAnimals.type(species), shell, spots, new Item.Properties()));
  }

  public static void register(IEventBus bus) {
    ITEMS.register(bus);
    bus.addListener(ModItems::fillCreativeTab);
  }

  private static void fillCreativeTab(BuildCreativeModeTabContentsEvent event) {
    if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
      EGGS.forEach(egg -> event.accept(egg.get()));
    } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
      event.accept(WILDS_CHARM.get());
    }
  }

  private ModItems() {}
}
