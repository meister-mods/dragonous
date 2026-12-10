package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.entity.ModResidents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
  private static final DeferredRegister<Item> ITEMS =
      DeferredRegister.create(ForgeRegistries.ITEMS, Dragonous.MOD_ID);
  private static final DeferredRegister<CreativeModeTab> TABS =
      DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Dragonous.MOD_ID);
  public static final RegistryObject<Item> WILDS_CHARM =
      ITEMS.register("wilds_charm", () -> new WildsCharm(new Item.Properties().stacksTo(1)));

  private static void registerEgg(DragonSpecies species, int shell, int spots) {
    ITEMS.register(
        species.id + "_spawn_egg",
        () ->
            new ForgeSpawnEggItem(
                () -> ModAnimals.type(species), shell, spots, new Item.Properties()));
  }

  public static void register(IEventBus bus) {
    registerEgg(DragonSpecies.DRAGON, 0x577C84, 0xAFBA98);
    registerEgg(DragonSpecies.DRAKE, 0xAC8257, 0x70533E);
    registerEgg(DragonSpecies.SKY_DRAGON, 0xA7B6AD, 0x577C84);
    registerEgg(DragonSpecies.WYVERN, 0x76876E, 0x4C6655);
    ITEMS.register(
        "hamlet_resident_spawn_egg",
        () ->
            new ForgeSpawnEggItem(
                ModResidents.RESIDENT, 0x80684D, 0xB7A27B, new Item.Properties()));
    ITEMS.register(bus);
    TABS.register(
        "main",
        () ->
            CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.dragonous.main"))
                .icon(() -> WILDS_CHARM.get().getDefaultInstance())
                .displayItems(
                    (parameters, output) ->
                        ITEMS.getEntries().forEach(item -> output.accept(item.get())))
                .build());
    TABS.register(bus);
  }

  private ModItems() {}
}
