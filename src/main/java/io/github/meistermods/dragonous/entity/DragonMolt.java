package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.item.ModRewards;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;

/** A loose coat stays on its animal, so it cannot despawn while the keeper is away. */
final class DragonMolt {
  private static final int PERIOD = 24000;
  private int nourishedTicks;
  private int coats;
  private boolean horn;
  private boolean venom;

  void grow(DragonAnimal dragon) {
    coats = Math.min(coats + 1, 4);
    if (dragon.getSpecies() == DragonSpecies.WYVERN) venom = true;
  }

  void tick(DragonAnimal dragon) {
    if (dragon.getGrowthStage() < DragonAnimal.ADULT_STAGE
        || dragon.hungryForHunt()
        || dragon.getHealth() < dragon.getMaxHealth() * .5F) return;
    if (++nourishedTicks >= PERIOD) {
      nourishedTicks = 0;
      if (coats == 0) grow(dragon);
      horn = true;
      if (dragon.getSpecies() == DragonSpecies.WYVERN) venom = true;
    }
  }

  boolean ready() {
    return coats > 0 || horn || venom;
  }

  InteractionResult collect(DragonAnimal dragon, ServerPlayer player, InteractionHand hand) {
    var held = player.getItemInHand(hand);
    boolean bottle = held.is(Items.GLASS_BOTTLE);
    if (!dragon.trustsForCare(player, 50)
        || dragon.hungryForHunt()
        || dragon.getHealth() < dragon.getMaxHealth() * .5F
        || !player.serverLevel().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT))
      return reply(player, "wary");
    if (bottle) {
      if (!venom) return reply(player, "wait");
      venom = false;
      player.setItemInHand(
          hand, ItemUtils.createFilledResult(held, player, new ItemStack(ModItems.VENOM.get())));
    } else {
      if (coats == 0 && !horn) return reply(player, "wait");
      if (horn) {
        horn = false;
        ModRewards.give(player, new ItemStack(ModItems.HORN.get()));
        if (dragon.getNest().closerToCenterThan(dragon.position(), 12))
          ModRewards.give(player, new ItemStack(ModItems.BONE.get()));
      }
      if (coats > 0) {
        coats--;
        ModRewards.give(player, ModItems.hide(dragon.getAppearance().back()));
        var material =
            switch (dragon.getSpecies()) {
              case DRAGON -> new ItemStack(ModItems.MANA_CRYSTAL.get());
              case DRAKE -> new ItemStack(ModItems.PLATE.get());
              case SKY_DRAGON -> new ItemStack(ModItems.MEMBRANE.get());
              case WYVERN -> ItemStack.EMPTY;
            };
        if (!material.isEmpty()) ModRewards.give(player, material);
      }
      held.hurtAndBreak(1, player, wielder -> wielder.broadcastBreakEvent(hand));
      DragonProgress.award(player, "shed");
    }
    dragon.playSound(bottle ? SoundEvents.BOTTLE_FILL : SoundEvents.SHEEP_SHEAR, .65F, 1.15F);
    player
        .serverLevel()
        .sendParticles(
            ParticleTypes.HAPPY_VILLAGER,
            dragon.getX(),
            dragon.getEyeY(),
            dragon.getZ(),
            5,
            .3,
            .3,
            .3,
            0);
    return reply(player, bottle ? "venom" : "brushed");
  }

  private static InteractionResult reply(ServerPlayer player, String message) {
    player.displayClientMessage(Component.translatable("molt.dragonous." + message), true);
    return InteractionResult.CONSUME;
  }

  void save(CompoundTag tag) {
    tag.putInt("MoltTicks", nourishedTicks);
    tag.putInt("LooseCoats", coats);
    tag.putBoolean("ShedHorn", horn);
    tag.putBoolean("VenomReady", venom);
  }

  void load(CompoundTag tag) {
    nourishedTicks = Mth.clamp(tag.getInt("MoltTicks"), 0, PERIOD - 1);
    coats = Mth.clamp(tag.getInt("LooseCoats"), 0, 4);
    horn = tag.getBoolean("ShedHorn");
    venom = tag.getBoolean("VenomReady");
  }
}
