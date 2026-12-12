package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

public final class NestEggItem extends Item {
  public NestEggItem(Properties properties) {
    super(properties);
  }

  @Override
  public void appendHoverText(
      ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
    var egg = NestEgg.fromItem(stack);
    if (egg == null) return;
    tooltip.add(Component.literal(MenuNumbers.displayId(MenuNumbers.fieldId(egg.id()))));
    tooltip.add(
        Component.translatable(
            "egg.dragonous.details",
            Component.translatable("entity.dragonous." + egg.species().id),
            egg.incubationSeconds() * 100 / NestEgg.HATCH_SECONDS));
    if (egg.keeper() != null) tooltip.add(Component.translatable("egg.dragonous.keeper"));
    if (egg.parents() != null) {
      tooltip.add(
          Component.translatable(
              "egg.dragonous.lineage",
              MenuNumbers.displayId(MenuNumbers.fieldId(egg.parents().mother().id())),
              MenuNumbers.displayId(MenuNumbers.fieldId(egg.parents().father().id()))));
    }
  }

  @Override
  public int getEntityLifespan(ItemStack stack, Level level) {
    return Integer.MAX_VALUE;
  }

  @Override
  public void inventoryTick(
      ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
    // Covers transfers from a chest or another inventory as well as ordinary ground pickups.
    if (holder instanceof ServerPlayer player && (player.tickCount + slot) % 20 == 0) {
      var egg = NestEgg.fromItem(stack);
      if (egg != null) NestEggs.take(player, egg);
    }
  }

  @Override
  public InteractionResult useOn(UseOnContext context) {
    var level = context.getLevel();
    var pos = context.getClickedPos();
    if (!level.getBlockState(pos).is(NestEggs.BLOCK.get())) {
      var placement = new BlockPlaceContext(context);
      if (!placement.canPlace()) return InteractionResult.FAIL;
      pos = placement.getClickedPos();
    }
    var player = context.getPlayer();
    if (!level.isInWorldBounds(pos)
        || !level.getWorldBorder().isWithinBounds(pos)
        || (player != null
            && !player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand())))
      return InteractionResult.FAIL;
    if (level instanceof ServerLevel server) {
      var at = GlobalPos.of(level.dimension(), pos.immutable());
      var egg = NestEgg.fromItem(context.getItemInHand());
      if (egg == null)
        egg =
            NestEgg.create(at, DragonSpecies.DRAGON, DragonAppearance.DEFAULT, level.random, false);
      if (player instanceof ServerPlayer user && !NestRecovery.mayPlace(user, egg, at))
        return InteractionResult.FAIL;
      if (!NestEggs.place(server, pos, egg)
          || !(server.getBlockEntity(pos) instanceof NestClutch clutch))
        return InteractionResult.FAIL;
      var placed = egg;
      clutch.placement.submit(
          server,
          () -> {
            if (player instanceof ServerPlayer user) NestEggs.take(user, placed);
            NestHistory.get(server.getServer()).displaced(placed, at);
            if (player instanceof ServerPlayer user) NestRecovery.placed(user, placed, at);
            server.playSound(null, at.pos(), SoundEvents.TURTLE_LAY_EGG, SoundSource.BLOCKS, 1, 1);
            server.gameEvent(player, GameEvent.BLOCK_PLACE, at.pos());
          });
      if (egg.wild() || egg.keeper() != null || player == null || !player.getAbilities().instabuild)
        context.getItemInHand().shrink(1);
    }
    return InteractionResult.sidedSuccess(level.isClientSide);
  }
}
