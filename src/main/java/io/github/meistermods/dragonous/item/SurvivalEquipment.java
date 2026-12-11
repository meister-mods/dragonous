package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.ForgeTier;
import net.minecraftforge.common.TierSortingRegistry;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

final class SurvivalEquipment {
  private static ResourceLocation id(String path) {
    return ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, path);
  }

  static void register(
      DeferredRegister<Item> items,
      RegistryObject<Item> bone,
      RegistryObject<Item> plate,
      RegistryObject<Item> membrane) {
    var boneTier =
        TierSortingRegistry.registerTier(
            new ForgeTier(
                2,
                420,
                7,
                2.5F,
                14,
                TagKey.create(Registries.BLOCK, id("needs_dragon_bone_tool")),
                () -> Ingredient.of(bone.get())),
            id("dragon_bone"),
            List.of(Tiers.IRON),
            List.of(Tiers.DIAMOND));
    for (var type : ArmorItem.Type.values())
      items.register(
          "dragon_hide_" + type.getName(),
          () -> new ArmorItem(Hide.INSTANCE, type, new Item.Properties()));
    items.register(
        "dragon_bone_sword", () -> new SwordItem(boneTier, 3, -2.4F, new Item.Properties()));
    items.register(
        "dragon_bone_pickaxe", () -> new PickaxeItem(boneTier, 1, -2.8F, new Item.Properties()));
    items.register("dragon_bone_axe", () -> new AxeItem(boneTier, 6, -3.1F, new Item.Properties()));
    items.register(
        "dragon_bone_shovel", () -> new ShovelItem(boneTier, 1.5F, -3, new Item.Properties()));
    items.register("dragon_bone_hoe", () -> new HoeItem(boneTier, -2, -1, new Item.Properties()));
    items.register(
        "venom_fang",
        () ->
            new SwordItem(boneTier, 2, -2.2F, new Item.Properties()) {
              @Override
              public boolean hurtEnemy(
                  ItemStack stack, LivingEntity target, LivingEntity attacker) {
                if (!target.level().isClientSide)
                  target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0), attacker);
                return super.hurtEnemy(stack, target, attacker);
              }
            });
    items.register(
        "drake_plate_shield",
        () ->
            new ShieldItem(new Item.Properties().durability(520)) {
              @Override
              public boolean isValidRepairItem(ItemStack item, ItemStack reagent) {
                return reagent.is(plate.get());
              }
            });
    items.register(
        "membrane_glider",
        () ->
            new ElytraItem(new Item.Properties().durability(300)) {
              @Override
              public boolean isValidRepairItem(ItemStack item, ItemStack reagent) {
                return reagent.is(membrane.get());
              }
            });
    items.register("command_horn", () -> new DragonHorn(new Item.Properties().stacksTo(1)));
  }

  private enum Hide implements ArmorMaterial {
    INSTANCE;

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
      return ArmorMaterials.LEATHER.getDurabilityForType(type) * 3;
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
      return switch (type) {
        case HELMET, BOOTS -> 2;
        case CHESTPLATE -> 5;
        case LEGGINGS -> 4;
      };
    }

    @Override
    public int getEnchantmentValue() {
      return 15;
    }

    @Override
    public SoundEvent getEquipSound() {
      return SoundEvents.ARMOR_EQUIP_LEATHER;
    }

    @Override
    public Ingredient getRepairIngredient() {
      return Ingredient.of(TagKey.create(Registries.ITEM, id("dragon_hides")));
    }

    @Override
    public String getName() {
      return "dragonous:dragon_hide";
    }

    @Override
    public float getToughness() {
      return 0;
    }

    @Override
    public float getKnockbackResistance() {
      return 0;
    }
  }

  private SurvivalEquipment() {}
}
