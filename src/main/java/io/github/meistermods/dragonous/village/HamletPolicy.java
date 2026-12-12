package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.entity.DragonPersonality.Trait;
import io.github.meistermods.dragonous.item.ModItems;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The local market shares its stock with all residents of the hamlet. */
public enum HamletPolicy {
  HUNTERS(-1, 5, () -> new ItemStack(ModItems.BONE.get(), 2)),
  FARMERS(0, 2, () -> new ItemStack(Items.COOKED_BEEF, 6)),
  HAVEN(1, 4, () -> new ItemStack(Items.GOLDEN_APPLE)),
  SCHOLARS(0, 6, () -> new ItemStack(ModItems.MANA_CRYSTAL.get())),
  MERCHANTS(0, 3, () -> new ItemStack(ModItems.HORN.get())),
  SHRINE(1, 4, () -> new ItemStack(Items.AMETHYST_SHARD, 8));

  final int outlook;
  final int basePrice;
  private final Supplier<ItemStack> goods;

  HamletPolicy(int outlook, int basePrice, Supplier<ItemStack> goods) {
    this.outlook = outlook;
    this.basePrice = basePrice;
    this.goods = goods;
  }

  public Component label() {
    return Component.translatable("hamlet.dragonous.policy." + name().toLowerCase(Locale.ROOT));
  }

  public ItemStack goods() {
    return goods.get();
  }

  public Trait preferredTrait() {
    return switch (this) {
      case HUNTERS -> Trait.COURAGE;
      case FARMERS -> Trait.LOYALTY;
      case HAVEN -> Trait.SOCIABILITY;
      case SCHOLARS -> Trait.CURIOSITY;
      case MERCHANTS -> Trait.GREED;
      case SHRINE -> Trait.AGGRESSION;
    };
  }

  public boolean acceptsScore(int value) {
    return this == SHRINE ? value <= 30 : value >= 70;
  }
}
