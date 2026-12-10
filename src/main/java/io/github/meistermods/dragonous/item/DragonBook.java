package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class DragonBook extends Item {
  DragonBook(Properties properties) {
    super(properties);
  }

  @Override
  public InteractionResult interactLivingEntity(
      ItemStack stack, Player viewer, LivingEntity target, InteractionHand hand) {
    if (!(target instanceof DragonAnimal dragon)
        || !dragon.isAlive()
        || viewer.isSpectator()
        || !viewer.canReach(dragon, 0)) return InteractionResult.PASS;
    if (viewer instanceof ServerPlayer serverPlayer) {
      serverPlayer.openMenu(
          new SimpleMenuProvider(
              (id, inventory, player) -> new DragonBookMenu(id, inventory, dragon),
              dragon.getDisplayName()));
    }
    return InteractionResult.sidedSuccess(viewer.level().isClientSide);
  }
}
