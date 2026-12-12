package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonCombatTraits.Trait;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class DragonCombatStats {
  private static final DeferredRegister<Attribute> ATTRIBUTES =
      DeferredRegister.create(ForgeRegistries.ATTRIBUTES, Dragonous.MOD_ID);
  public static final RegistryObject<Attribute> MAGIC_DAMAGE = attribute("magic_damage", 0, 2048);
  public static final RegistryObject<Attribute> PHYSICAL_RESISTANCE =
      attribute("physical_resistance", -1, 1);
  public static final RegistryObject<Attribute> MAGIC_RESISTANCE =
      attribute("magic_resistance", -1, 1);
  public static final RegistryObject<Attribute> FIRE_RESISTANCE =
      attribute("fire_resistance", -1, 1);
  public static final RegistryObject<Attribute> FROST_RESISTANCE =
      attribute("frost_resistance", -1, 1);

  private static final TagKey<DamageType> IS_MAGIC =
      TagKey.create(
          Registries.DAMAGE_TYPE,
          ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "is_magic"));

  // Attribute modifiers are scoped to their attribute instance. One stable ID per growth source
  // lets us remove only our own modifier without disturbing equipment, effects, or /attribute.
  private static final UUID GROWTH_ID = UUID.fromString("6b71ab54-1287-4176-a49f-527d92e809e9");

  private record Baseline(
      double health,
      double attack,
      double magic,
      double armor,
      double knockback,
      double resistance) {}

  private static final Baseline DRAGON = new Baseline(20, 4, 3, 0, 0, 0);
  private static final Baseline DRAKE = new Baseline(36, 4, 3, 10, 0.30, 0.15);
  private static final Baseline WYVERN = new Baseline(18, 3.6, 2.7, 0, 0, -0.025);
  private static final Baseline SKY = new Baseline(16, 3.2, 2.4, 0, 0, -0.05);

  private record Growth(
      double healthFactor,
      double damageFactor,
      double armor,
      double knockback,
      double resistance) {}

  private static final Growth[] STAGES = {
    new Growth(0.55, 0.60, -4, -0.10, -0.15),
    new Growth(0.78, 0.80, -2, -0.05, -0.075),
    new Growth(1, 1, 0, 0, 0),
    new Growth(1.35, 1.25, 2, 0.08, 0.10),
    new Growth(1.75, 1.50, 4, 0.16, 0.20),
    new Growth(2.35, 1.80, 6, 0.24, 0.26),
    new Growth(3.10, 2.15, 8, 0.32, 0.32)
  };

  public static void register(IEventBus bus) {
    ATTRIBUTES.register(bus);
  }

  private static RegistryObject<Attribute> attribute(String name, double min, double max) {
    return ATTRIBUTES.register(
        name,
        () ->
            new RangedAttribute("attribute.name.dragonous." + name, 0, min, max).setSyncable(true));
  }

  static AttributeSupplier attributes(DragonSpecies species) {
    var base =
        switch (species) {
          case DRAGON -> DRAGON;
          case DRAKE -> DRAKE;
          case WYVERN -> WYVERN;
          case SKY_DRAGON -> SKY;
        };
    var builder =
        DragonAnimal.createMobAttributes()
            .add(Attributes.MAX_HEALTH, base.health)
            .add(Attributes.ATTACK_DAMAGE, base.attack)
            .add(MAGIC_DAMAGE.get(), base.magic)
            .add(Attributes.ARMOR, base.armor)
            .add(Attributes.KNOCKBACK_RESISTANCE, base.knockback)
            .add(PHYSICAL_RESISTANCE.get(), base.resistance)
            .add(MAGIC_RESISTANCE.get(), base.resistance)
            .add(FIRE_RESISTANCE.get(), base.resistance)
            .add(FROST_RESISTANCE.get(), base.resistance)
            .add(Attributes.FOLLOW_RANGE, DragonAnimal.TERRITORY_RADIUS)
            .add(Attributes.MOVEMENT_SPEED, 0.23);
    if (species != DragonSpecies.DRAKE)
      builder.add(Attributes.FLYING_SPEED, species == DragonSpecies.SKY_DRAGON ? 0.26 : 0.24);
    return builder.build();
  }

  static void applyStage(DragonAnimal dragon) {
    var growth = STAGES[dragon.getGrowthStage() - 1];
    var traits = dragon.getCombatTraits();
    float oldMax = dragon.getMaxHealth();
    float oldHealth = dragon.getHealth();
    modify(
        dragon,
        Attributes.MAX_HEALTH,
        growth.healthFactor * (1 + traits.adjustment(Trait.HEALTH, 0.10)) - 1,
        AttributeModifier.Operation.MULTIPLY_BASE);
    modify(
        dragon,
        Attributes.ATTACK_DAMAGE,
        growth.damageFactor * (1 + traits.adjustment(Trait.MELEE, 0.10)) - 1,
        AttributeModifier.Operation.MULTIPLY_BASE);
    modify(
        dragon,
        MAGIC_DAMAGE.get(),
        growth.damageFactor * (1 + traits.adjustment(Trait.MAGIC, 0.10)) - 1,
        AttributeModifier.Operation.MULTIPLY_BASE);
    modify(
        dragon,
        Attributes.ARMOR,
        growth.armor + traits.adjustment(Trait.ARMOR, 1),
        AttributeModifier.Operation.ADDITION);
    modify(
        dragon,
        Attributes.KNOCKBACK_RESISTANCE,
        growth.knockback + traits.adjustment(Trait.KNOCKBACK, 0.02),
        AttributeModifier.Operation.ADDITION);
    modify(
        dragon,
        PHYSICAL_RESISTANCE.get(),
        growth.resistance + traits.adjustment(Trait.PHYSICAL_RESISTANCE, 0.02),
        AttributeModifier.Operation.ADDITION);
    modify(
        dragon,
        MAGIC_RESISTANCE.get(),
        growth.resistance + traits.adjustment(Trait.MAGIC_RESISTANCE, 0.02),
        AttributeModifier.Operation.ADDITION);
    modify(
        dragon,
        FIRE_RESISTANCE.get(),
        growth.resistance + traits.adjustment(Trait.FIRE_RESISTANCE, 0.02),
        AttributeModifier.Operation.ADDITION);
    modify(
        dragon,
        FROST_RESISTANCE.get(),
        growth.resistance + traits.adjustment(Trait.FROST_RESISTANCE, 0.02),
        AttributeModifier.Operation.ADDITION);
    if (oldMax != dragon.getMaxHealth())
      dragon.setHealth(oldHealth / oldMax * dragon.getMaxHealth());
  }

  private static void modify(
      DragonAnimal dragon,
      Attribute attribute,
      double amount,
      AttributeModifier.Operation operation) {
    var instance = dragon.getAttribute(attribute);
    instance.removeModifier(GROWTH_ID);
    if (amount != 0) {
      instance.addTransientModifier(
          new AttributeModifier(GROWTH_ID, "Dragon growth", amount, operation));
    }
  }

  static float adjustIncoming(DragonAnimal dragon, DamageSource source, float amount) {
    if (source.is(DamageTypeTags.BYPASSES_RESISTANCE)) return amount;
    Attribute resistance;
    if (source.is(DamageTypeTags.IS_FIRE)) resistance = FIRE_RESISTANCE.get();
    else if (source.is(DamageTypeTags.IS_FREEZING)) resistance = FROST_RESISTANCE.get();
    else if (source.is(IS_MAGIC)) resistance = MAGIC_RESISTANCE.get();
    else if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) resistance = PHYSICAL_RESISTANCE.get();
    else return amount;
    return (float) (amount * (1 - dragon.getAttributeValue(resistance)));
  }

  private DragonCombatStats() {}
}
