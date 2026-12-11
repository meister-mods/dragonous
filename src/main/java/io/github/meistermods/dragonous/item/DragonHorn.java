package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonOrder;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

final class DragonHorn extends Item {
  DragonHorn(Properties props) {
    super(props);
  }

  private DragonOrder selection(ItemStack stack) {
    return DragonOrder.read(
        stack.hasTag() ? stack.getTag().getString("Order") : "", DragonOrder.FOLLOW);
  }

  @Override
  public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
    var stack = player.getItemInHand(hand);
    if (!level.isClientSide) {
      var order = selection(stack).next();
      stack.getOrCreateTag().putString("Order", order.id());
      player.displayClientMessage(
          Component.translatable("order.dragonous.selected", order.label()), true);
    }
    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
  }

  @Override
  public InteractionResult interactLivingEntity(
      ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
    if (!(target instanceof DragonAnimal dragon)) return InteractionResult.PASS;
    if (player instanceof ServerPlayer server && dragon.giveOrder(server, selection(stack))) {
      server
          .serverLevel()
          .playSound(
              null,
              dragon.blockPosition(),
              SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(),
              SoundSource.PLAYERS,
              0.6F,
              1);
    }
    return InteractionResult.sidedSuccess(player.level().isClientSide);
  }

  @Override
  public InteractionResult useOn(UseOnContext context) {
    var player = context.getPlayer();
    var level = context.getLevel();
    var hay = context.getClickedPos();
    if (player == null
        || !player.isShiftKeyDown()
        || !level.getBlockState(hay).is(Blocks.HAY_BLOCK)) return InteractionResult.PASS;
    if (player instanceof ServerPlayer server) {
      var center = hay.above();
      if (!player.isSpectator()
          && level.mayInteract(player, hay)
          && level.isInWorldBounds(center)
          && level.getWorldBorder().isWithinBounds(center)
          && level.isEmptyBlock(center)) {
        var partners =
            level.getEntitiesOfClass(
                DragonAnimal.class,
                new AABB(center).inflate(6),
                d ->
                    d.isAlive()
                        && center.closerToCenterThan(d.position(), 6)
                        && d.canSettleWith(server));
        if (partners.size() == 1) {
          var dragon = partners.get(0);
          dragon.settleAt(server, center);
          player.displayClientMessage(
              Component.translatable("order.dragonous.settled", dragon.getDisplayName()), true);
          return InteractionResult.CONSUME;
        }
      }
      player.displayClientMessage(Component.translatable("order.dragonous.settle_unready"), true);
    }
    return InteractionResult.sidedSuccess(level.isClientSide);
  }

  @Override
  public void appendHoverText(
      ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
    tooltip.add(Component.translatable("order.dragonous.selected", selection(stack).label()));
    tooltip.add(Component.translatable("order.dragonous.usage"));
  }
}
