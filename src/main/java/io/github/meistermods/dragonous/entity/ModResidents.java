package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.village.HamletOccupation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.npc.Villager;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModResidents {
  private static final DeferredRegister<EntityType<?>> ENTITIES =
      DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Dragonous.MOD_ID);
  public static final RegistryObject<EntityType<HamletResident>> RESIDENT =
      residentType("hamlet_resident", false);
  public static final RegistryObject<EntityType<HamletResident>> HUNTER =
      residentType("hamlet_hunter", true);

  private static RegistryObject<EntityType<HamletResident>> residentType(
      String id, boolean hunter) {
    return ENTITIES.register(
        id,
        () ->
            EntityType.Builder.<HamletResident>of(
                    (type, level) -> {
                      var resident = new HamletResident(type, level);
                      resident.setOccupation(
                          hunter
                              ? HamletOccupation.HUNTER
                              : HamletOccupation.civilian(resident.getUUID()));
                      return resident;
                    },
                    MobCategory.MISC)
                .sized(0.6F, 1.8F)
                .clientTrackingRange(10)
                .build(Dragonous.MOD_ID + ":" + id));
  }

  public static void register(IEventBus bus) {
    ENTITIES.register(bus);
    bus.addListener(ModResidents::registerAttributes);
  }

  private static void registerAttributes(EntityAttributeCreationEvent event) {
    event.put(RESIDENT.get(), Villager.createAttributes().build());
    event.put(HUNTER.get(), Villager.createAttributes().build());
  }

  private ModResidents() {}
}
