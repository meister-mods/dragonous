package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

public final class NestEggItem extends Item {
  public NestEggItem(Properties properties) {
    super(properties);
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
      if (!NestEggs.place(server, pos, egg)) return InteractionResult.FAIL;
      if (player instanceof ServerPlayer user) NestEggs.take(user, egg);
      NestHistory.get(server.getServer()).displaced(egg, at);
      if (egg.wild() || player == null || !player.getAbilities().instabuild)
        context.getItemInHand().shrink(1);
      level.playSound(null, pos, SoundEvents.TURTLE_LAY_EGG, SoundSource.BLOCKS, 1, 1);
      level.gameEvent(player, GameEvent.BLOCK_PLACE, pos);
    }
    return InteractionResult.sidedSuccess(level.isClientSide);
  }
}
