package io.github.meistermods.dragonous.village;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraftforge.registries.ForgeRegistries;

/** Each trade has a standing commission. A hunter asks for a confirmed kill instead of an item. */
public enum HamletOccupation {
  FARMER(VillagerProfession.FARMER, "dragonous:dragon_bone", 2, "dragonous:dragon_bone_hoe", 1, -3),
  WEAVER(
      VillagerProfession.SHEPHERD,
      "#dragonous:dragon_hides",
      3,
      "dragonous:dragon_hide_chestplate",
      1,
      -4),
  SHEPHERD(
      VillagerProfession.LEATHERWORKER,
      "dragonous:drake_bone_plate",
      1,
      "dragonous:drake_plate_shield",
      1,
      -4),
  BAKER(VillagerProfession.BUTCHER, "minecraft:wheat", 12, "minecraft:bread", 8, 0),
  HUNTER(VillagerProfession.FLETCHER, null, 1, "dragonous:venom_fang", 1, -6),
  MASON(VillagerProfession.MASON, "minecraft:stone_bricks", 16, "minecraft:emerald", 2, 0),
  CARTOGRAPHER(
      VillagerProfession.CARTOGRAPHER, "dragonous:dragon_horn", 2, "dragonous:wilds_atlas", 1, -3),
  APOTHECARY(VillagerProfession.CLERIC, "dragonous:sunbloom", 4, "minecraft:golden_carrot", 3, 0);

  private static final List<HamletOccupation> CIVILIANS = List.of(FARMER, WEAVER, SHEPHERD, BAKER);
  public final VillagerProfession trades;
  public final String id = name().toLowerCase(Locale.ROOT);
  public final int required;
  public final int affinity;
  private final ResourceLocation payment;
  private final TagKey<Item> paymentTag;
  private final ResourceLocation reward;
  private final int rewardCount;

  HamletOccupation(
      VillagerProfession trades,
      @Nullable String payment,
      int required,
      String reward,
      int rewardCount,
      int affinity) {
    this.trades = trades;
    this.paymentTag =
        payment != null && payment.startsWith("#")
            ? TagKey.create(Registries.ITEM, ResourceLocation.parse(payment.substring(1)))
            : null;
    this.payment = payment == null || paymentTag != null ? null : ResourceLocation.parse(payment);
    this.required = required;
    this.reward = ResourceLocation.parse(reward);
    this.rewardCount = rewardCount;
    this.affinity = affinity;
  }

  @Nullable
  public static HamletOccupation byId(String id) {
    for (var job : values()) if (job.id.equals(id)) return job;
    return null;
  }

  public static HamletOccupation civilian(UUID id) {
    return CIVILIANS.get(Math.floorMod(id.hashCode(), CIVILIANS.size()));
  }

  public static HamletOccupation forCivilian(VillagerProfession trades, UUID id) {
    for (var job : values()) if (job != HUNTER && job.trades == trades) return job;
    return civilian(id);
  }

  public Component nameText() {
    return Component.translatable("occupation.dragonous." + id);
  }

  public boolean accepts(ItemStack stack) {
    if (stack.isEmpty()) return false;
    return paymentTag != null
        ? stack.is(paymentTag)
        : payment != null && stack.is(ForgeRegistries.ITEMS.getValue(payment));
  }

  public MerchantOffer supplyTrade() {
    ItemStack supplies =
        switch (this) {
          case FARMER -> new ItemStack(Items.WHEAT, 6);
          case BAKER -> new ItemStack(Items.BREAD, 4);
          case WEAVER -> new ItemStack(Items.STRING, 5);
          case SHEPHERD -> new ItemStack(Items.WHITE_WOOL, 2);
          case HUNTER -> new ItemStack(Items.ARROW, 8);
          case MASON -> new ItemStack(Items.STONE_BRICKS, 8);
          case CARTOGRAPHER -> new ItemStack(Items.PAPER, 12);
          case APOTHECARY -> new ItemStack(Items.HONEY_BOTTLE, 1);
        };
    return new MerchantOffer(new ItemStack(Items.EMERALD), supplies, 12, 1, 0.05F);
  }

  public ItemStack reward() {
    return new ItemStack(ForgeRegistries.ITEMS.getValue(reward), rewardCount);
  }
}
