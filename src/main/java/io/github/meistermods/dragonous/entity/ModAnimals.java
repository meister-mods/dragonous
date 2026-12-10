package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import java.util.EnumMap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModAnimals {
  private static final DeferredRegister<EntityType<?>> ENTITIES =
      DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Dragonous.MOD_ID);
  private static final EnumMap<DragonSpecies, RegistryObject<EntityType<DragonAnimal>>> TYPES =
      new EnumMap<>(DragonSpecies.class);

  public static void register(IEventBus bus) {
    DragonCombatStats.register(bus);
    for (var species : DragonSpecies.values()) {
      EntityType.EntityFactory<DragonAnimal> factory =
          switch (species) {
            case SKY_DRAGON -> SkyDragon::new;
            case DRAKE -> Drake::new;
            case DRAGON, WYVERN -> (type, level) -> new WingedDragon(type, level, species);
          };
      var size = species.dimensions(DragonAnimal.ADULT_STAGE);
      TYPES.put(
          species,
          ENTITIES.register(
              species.id,
              () ->
                  EntityType.Builder.of(factory, MobCategory.CREATURE)
                      .sized(size.width, size.height)
                      .clientTrackingRange(10)
                      .build(Dragonous.MOD_ID + ":" + species.id)));
    }
    ENTITIES.register(bus);
    bus.addListener(ModAnimals::registerAttributes);
  }

  public static EntityType<DragonAnimal> type(DragonSpecies species) {
    return TYPES.get(species).get();
  }

  private static void registerAttributes(EntityAttributeCreationEvent event) {
    for (var species : DragonSpecies.values()) {
      event.put(type(species), DragonCombatStats.attributes(species));
    }
  }

  private ModAnimals() {}
}
