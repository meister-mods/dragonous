package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.nest.NestEggItem;
import java.util.Collection;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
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
  public static final RegistryObject<Item> DRAGON_BOOK =
      ITEMS.register("dragon_book", () -> new DragonBook(new Item.Properties().stacksTo(1)));
  public static final RegistryObject<Item> NEST_EGG =
      ITEMS.register(
          "nest_egg", () -> new NestEggItem(new Item.Properties().stacksTo(1).fireResistant()));

  public static Collection<RegistryObject<Item>> entries() {
    return ITEMS.getEntries();
  }

  private static void registerEgg(String name, Supplier<? extends EntityType<? extends Mob>> type) {
    // The species colors are painted into the sprite. White preserves them under Forge's item tint.
    ITEMS.register(
        name + "_spawn_egg",
        () -> new ForgeSpawnEggItem(type, 0xFFFFFF, 0xFFFFFF, new Item.Properties()));
  }

  private static RegistryObject<Item> registerMaterial(String name) {
    return ITEMS.register(name, () -> new Item(new Item.Properties()));
  }

  public static void register(IEventBus bus) {
    for (var species : DragonSpecies.values()) {
      registerEgg(species.id, () -> ModAnimals.type(species));
    }
    registerEgg("hamlet_resident", ModResidents.RESIDENT);
    registerEgg("hamlet_hunter", ModResidents.HUNTER);
    for (var palette : DragonPalette.values()) {
      registerMaterial(palette.id() + "_dragon_hide");
    }
    registerMaterial("dragon_horn");
    var bone = registerMaterial("dragon_bone");
    var plate = registerMaterial("drake_bone_plate");
    registerMaterial("dragon_heart");
    registerMaterial("wyvern_venom_gland");
    var membrane = registerMaterial("sky_dragon_membrane");
    SurvivalEquipment.register(ITEMS, bone, plate, membrane);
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
