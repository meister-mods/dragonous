package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonBreath;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** The focus stores its own charge. Having another keeper's focus never grants their bond. */
public final class DragonFocus extends Item {
  private static final DragonBreath[] SCHOOLS = DragonBreath.values();
  private static final int SPELL_COST = 3;

  DragonFocus() {
    super(new Item.Properties().stacksTo(1));
  }

  static DragonBreath school(ItemStack stack) {
    int id = stack.hasTag() ? stack.getTag().getInt("School") : 0;
    return SCHOOLS[Math.floorMod(id, SCHOOLS.length)];
  }

  static boolean awakened(ItemStack stack) {
    return stack.hasTag() && stack.getTag().getBoolean("Awakened");
  }

  private static int capacity(ItemStack stack) {
    return awakened(stack) ? 48 : 24;
  }

  static int charge(ItemStack stack) {
    return stack.hasTag() ? Mth.clamp(stack.getTag().getInt("Charge"), 0, capacity(stack)) : 0;
  }

  private static void addCharge(ItemStack stack, int amount) {
    stack.getOrCreateTag().putInt("Charge", Mth.clamp(charge(stack) + amount, 0, capacity(stack)));
  }

  public static boolean ward(ItemStack stack, DragonBreath element, boolean drain) {
    if (!stack.is(ModItems.DRAGON_FOCUS.get()) || school(stack) != element || charge(stack) == 0)
      return false;
    if (drain) addCharge(stack, -1);
    return true;
  }

  public static int refill(ItemStack focus, int available) {
    if (!focus.is(ModItems.DRAGON_FOCUS.get()) || available <= 0) return 0;
    int amount = Math.min(available, capacity(focus) - charge(focus));
    if (amount > 0) addCharge(focus, amount);
    return amount;
  }

  public static boolean awaken(ItemStack focus) {
    if (!focus.is(ModItems.DRAGON_FOCUS.get()) || awakened(focus)) return false;
    focus.getOrCreateTag().putBoolean("Awakened", true);
    addCharge(focus, capacity(focus));
    return true;
  }

  @Override
  public boolean shouldCauseReequipAnimation(
      ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
    // Passive recharging should not lower the player's hand.
    return slotChanged || !oldStack.is(newStack.getItem());
  }

  @Override
  public boolean isFoil(ItemStack stack) {
    return awakened(stack) || super.isFoil(stack);
  }

  @Override
  public boolean isBarVisible(ItemStack stack) {
    return true;
  }

  @Override
  public int getBarWidth(ItemStack stack) {
    return Math.round(13F * charge(stack) / capacity(stack));
  }

  @Override
  public int getBarColor(ItemStack stack) {
    return switch (school(stack)) {
      case FIRE -> 0xff8b46;
      case ICE -> 0x81e6f2;
      case POISON -> 0xaada50;
      case CURSE -> 0xc795e5;
    };
  }

  private static boolean resonates(DragonAnimal dragon, ServerPlayer player) {
    return dragon.getGrowthStage() >= 4
        && dragon.getHunger() > 6
        && dragon.trustsForCare(player, dragon.getPersonality().ridingTrust());
  }

  @Override
  public InteractionResult interactLivingEntity(
      ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
    if (!(target instanceof DragonAnimal dragon)
        || !player.canReach(dragon, 0)
        || !player.hasLineOfSight(dragon)) return InteractionResult.PASS;
    if (player instanceof ServerPlayer keeper) {
      if (!resonates(dragon, keeper)) keeper.displayClientMessage(text("unready"), true);
      else {
        stack.getOrCreateTag().putUUID("Source", dragon.getUUID());
        DragonProgress.award(keeper, "resonance");
        keeper.displayClientMessage(text("linked", dragon.getDisplayName(), code(stack)), true);
        keeper
            .serverLevel()
            .sendParticles(
                ParticleTypes.ENCHANT,
                dragon.getX(),
                dragon.getEyeY(),
                dragon.getZ(),
                18,
                .4,
                .2,
                .4,
                .2);
      }
    }
    return InteractionResult.sidedSuccess(player.level().isClientSide);
  }

  @Override
  public void inventoryTick(
      ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
    if (!(holder instanceof ServerPlayer player)
        || (!selected && player.getOffhandItem() != stack)
        || player.tickCount % 40 != 0
        || !stack.hasTag()
        || !stack.getTag().hasUUID("Source")
        || charge(stack) >= capacity(stack)) return;
    if (player.serverLevel().getEntity(stack.getTag().getUUID("Source"))
            instanceof DragonAnimal dragon
        && player.distanceToSqr(dragon) <= 144
        && resonates(dragon, player)) {
      addCharge(stack, dragon.getGrowthStage() >= 6 ? 2 : 1);
      player
          .serverLevel()
          .sendParticles(
              ParticleTypes.ENCHANT,
              player.getX(),
              player.getY() + 1,
              player.getZ(),
              2,
              .2,
              .2,
              .2,
              .1);
    }
  }

  @Override
  public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
    var stack = player.getItemInHand(hand);
    if (player.isSpectator() || !player.isAlive() || player.getCooldowns().isOnCooldown(this))
      return InteractionResultHolder.fail(stack);
    if (player instanceof ServerPlayer caster) {
      var off = hand == InteractionHand.MAIN_HAND ? player.getOffhandItem() : ItemStack.EMPTY;
      if (player.isShiftKeyDown()) {
        int energy =
            off.is(ModItems.HEART.get()) ? 24 : off.is(ModItems.MANA_CRYSTAL.get()) ? 12 : 0;
        if (energy == 0) {
          stack.getOrCreateTag().putInt("School", (school(stack).ordinal() + 1) % SCHOOLS.length);
        } else if (charge(stack) < capacity(stack)) {
          addCharge(stack, energy);
          DragonProgress.award(caster, "extraction");
          if (!player.getAbilities().instabuild) off.shrink(1);
          level.playSound(
              null,
              player.blockPosition(),
              SoundEvents.AMETHYST_BLOCK_CHIME,
              SoundSource.PLAYERS,
              .9F,
              1);
        }
      } else {
        if (charge(stack) < SPELL_COST) {
          player.displayClientMessage(text("empty"), true);
          return InteractionResultHolder.fail(stack);
        }
        if (!DragonSpells.cast(caster, school(stack), off, awakened(stack))) {
          player.displayClientMessage(text("miss"), true);
          return InteractionResultHolder.fail(stack);
        }
        addCharge(stack, -SPELL_COST);
        DragonProgress.award(caster, "elements", school(stack).name().toLowerCase(Locale.ROOT));
        player.getCooldowns().addCooldown(this, awakened(stack) ? 14 : 20);
      }
      player.displayClientMessage(status(stack), true);
    }
    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
  }

  @Override
  public void appendHoverText(
      ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
    tooltip.add(status(stack));
    if (awakened(stack)) tooltip.add(text("awakened").withStyle(ChatFormatting.GOLD));
    if (stack.hasTag() && stack.getTag().hasUUID("Source"))
      tooltip.add(text("source", code(stack)));
    tooltip.add(text("use").withStyle(ChatFormatting.GRAY));
    tooltip.add(text("power").withStyle(ChatFormatting.GRAY));
  }

  private static String code(ItemStack stack) {
    return MenuNumbers.displayId(MenuNumbers.fieldId(stack.getTag().getUUID("Source")));
  }

  private static Component status(ItemStack stack) {
    return text(
        "status",
        text(school(stack).name().toLowerCase(Locale.ROOT)),
        charge(stack),
        capacity(stack));
  }

  private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
    return Component.translatable("focus.dragonous." + key, args);
  }
}
