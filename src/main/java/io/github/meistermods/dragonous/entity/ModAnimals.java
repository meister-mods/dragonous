package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import java.util.EnumMap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
    for (var species : DragonSpecies.values()) {
      EntityType.EntityFactory<DragonAnimal> factory =
          species == DragonSpecies.SKY_DRAGON
              ? SkyDragon::new
              : (type, level) -> new DragonAnimal(type, level, species);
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
      var attributes =
          DragonAnimal.createMobAttributes()
              .add(Attributes.MAX_HEALTH, 20.0)
              .add(Attributes.ATTACK_DAMAGE, 4.0)
              .add(Attributes.FOLLOW_RANGE, DragonAnimal.TERRITORY_RADIUS)
              .add(Attributes.MOVEMENT_SPEED, 0.23);
      if (species == DragonSpecies.SKY_DRAGON) {
        attributes.add(Attributes.FLYING_SPEED, 0.26);
      }
      event.put(type(species), attributes.build());
    }
  }

  private ModAnimals() {}
}
