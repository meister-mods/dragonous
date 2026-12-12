package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class FieldJournal extends Item {
  private final boolean atlas;

  public FieldJournal(boolean atlas) {
    super(new Properties().stacksTo(1));
    this.atlas = atlas;
  }

  @Override
  public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
    var stack = user.getItemInHand(hand);
    if (user instanceof ServerPlayer player && !user.isSpectator()) {
      var origin = player.blockPosition();
      if (atlas) {
        var survey = Survey.get(player.serverLevel());
        if (player.isShiftKeyDown() && survey.stopGuiding(player))
          return InteractionResultHolder.consume(stack);
        survey.observe(player);
        survey.tick(player);
        JournalMenu.open(
            player, JournalMenu.View.ATLAS, origin, getDescription(), survey.entries(player));
      } else if (player.isShiftKeyDown() && level.dimension().equals(DragonNests.DRAGON_WILDS)) {
        JournalMenu.open(
            player,
            JournalMenu.View.ECOLOGY,
            origin,
            RegionalEcology.text("title"),
            Survey.get(player.serverLevel()).localReport(player));
      } else
        JournalMenu.open(
            player,
            JournalMenu.View.CHRONICLE,
            origin,
            getDescription(),
            Chronicle.get(player.serverLevel()).entries());
    }
    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
  }

  @Override
  public InteractionResult useOn(UseOnContext context) {
    var player = context.getPlayer();
    var pos = context.getClickedPos();
    var level = context.getLevel();
    if (!atlas || player == null || player.isSpectator() || !player.canReach(pos, 0))
      return InteractionResult.PASS;
    var state = level.getBlockState(pos);
    var site =
        state.is(ModItems.ELDER_RUNESTONE.get())
            ? Survey.Site.RUIN
            : state.is(ModItems.SANCTUARY_MARKER.get()) ? Survey.Site.SANCTUARY : Survey.Site.CAMP;
    if (site == Survey.Site.CAMP && !player.isShiftKeyDown()) return InteractionResult.PASS;
    if (level instanceof ServerLevel world) {
      boolean saved = Survey.get(world).pin(player.getUUID(), site, pos);
      player.displayClientMessage(
          Component.translatable("atlas.dragonous." + (saved ? "saved" : "already")), true);
    }
    return InteractionResult.sidedSuccess(level.isClientSide);
  }

  @Override
  public void inventoryTick(
      ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
    if (!atlas
        || !(entity instanceof ServerPlayer player)
        || player.isSpectator()
        || player.tickCount % 5 != 0
        || (!selected && player.getOffhandItem() != stack)) return;
    var survey = Survey.get(player.serverLevel());
    if (player.tickCount % 20 == 0) survey.tick(player);
    if (player.isShiftKeyDown()) survey.study(player);
  }

  @Override
  public void appendHoverText(
      ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
    tooltip.add(Component.translatable(atlas ? "atlas.dragonous.tip" : "chronicle.dragonous.tip"));
  }
}
