package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class DragonBook extends Item {
  private static final String MATE = "SelectedMate";
  private static final String SIGHTING = "Sighting";
  private static final long SEARCH_AFTER = 24000;

  DragonBook(Properties properties) {
    super(properties);
  }

  @Override
  public boolean shouldCauseReequipAnimation(
      ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
    // Passive sighting updates should not lower the player's hand.
    return slotChanged || !oldStack.is(newStack.getItem());
  }

  @Override
  public InteractionResult interactLivingEntity(
      ItemStack stack, Player viewer, LivingEntity target, InteractionHand hand) {
    if (!(target instanceof DragonAnimal dragon)
        || !dragon.isAlive()
        || viewer.isSpectator()
        || !viewer.canReach(dragon, 0)
        || !viewer.hasLineOfSight(dragon)) return InteractionResult.PASS;
    if (viewer instanceof ServerPlayer serverPlayer) {
      if (dragon.getUUID().equals(selectedMate(stack)) && observer(stack, serverPlayer)) {
        var note = stack.getTag().getCompound(SIGHTING);
        if (note.getBoolean("Searching")
            && levelTime(serverPlayer) - note.getLong("Time") >= SEARCH_AFTER) {
          DragonProgress.award(serverPlayer, "search");
          serverPlayer.displayClientMessage(
              Component.translatable("book.dragonous.found", dragon.getDisplayName()), false);
        }
        record(stack, serverPlayer, dragon);
      }
      serverPlayer.openMenu(
          new SimpleMenuProvider(
              (id, inventory, player) -> new DragonBookMenu(id, inventory, dragon, hand),
              dragon.getDisplayName()));
    }
    return InteractionResult.sidedSuccess(viewer.level().isClientSide);
  }

  @Nullable
  public static UUID selectedMate(ItemStack book) {
    return book.is(ModItems.DRAGON_BOOK.get()) && book.hasTag() && book.getTag().hasUUID(MATE)
        ? book.getTag().getUUID(MATE)
        : null;
  }

  static void select(ItemStack book, ServerPlayer player, @Nullable DragonAnimal dragon) {
    if (dragon == null) {
      book.removeTagKey(MATE);
      book.removeTagKey(SIGHTING);
      return;
    }
    book.getOrCreateTag().putUUID(MATE, dragon.getUUID());
    record(book, player, dragon);
  }

  private static long levelTime(ServerPlayer player) {
    return player.server.overworld().getGameTime();
  }

  private static boolean observer(ItemStack book, ServerPlayer player) {
    if (!book.hasTag()) return false;
    var note = book.getTag().getCompound(SIGHTING);
    return note.hasUUID("Observer") && player.getUUID().equals(note.getUUID("Observer"));
  }

  private static void record(ItemStack book, ServerPlayer player, DragonAnimal dragon) {
    var note = new CompoundTag();
    note.putUUID("Observer", player.getUUID());
    note.putLong("Time", levelTime(player));
    note.putLong("Place", dragon.blockPosition().asLong());
    note.putLong("Nest", dragon.getNest().asLong());
    note.putString("Dimension", dragon.level().dimension().location().toString());
    book.getOrCreateTag().put(SIGHTING, note);
  }

  @Override
  public void inventoryTick(
      ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
    if (!(holder instanceof ServerPlayer player)
        || (player.tickCount + slot) % 200 != 0
        || !observer(stack, player)) return;
    var id = selectedMate(stack);
    var note = stack.getTag().getCompound(SIGHTING);
    if (id == null
        || note.getBoolean("Searching")
        || levelTime(player) - note.getLong("Time") >= SEARCH_AFTER) return;
    if (player.serverLevel().getEntity(id) instanceof DragonAnimal dragon
        && dragon.isAlive()
        && player.distanceToSqr(dragon) <= 24 * 24
        && player.hasLineOfSight(dragon)) record(stack, player, dragon);
  }

  @Override
  public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
    var stack = player.getItemInHand(hand);
    var id = selectedMate(stack);
    if (id == null || player.isSpectator()) return InteractionResultHolder.pass(stack);
    if (player instanceof ServerPlayer reader) {
      if (!observer(stack, reader)) {
        reader.displayClientMessage(Component.translatable("book.dragonous.other_reader"), true);
        return InteractionResultHolder.fail(stack);
      }
      var note = stack.getTag().getCompound(SIGHTING);
      if (levelTime(reader) - note.getLong("Time") >= SEARCH_AFTER)
        note.putBoolean("Searching", true);
      String code = MenuNumbers.displayId(MenuNumbers.fieldId(id));
      reader.displayClientMessage(
          Component.translatable(
              "book.dragonous.last",
              code,
              note.getString("Dimension"),
              BlockPos.of(note.getLong("Place")).toShortString(),
              BlockPos.of(note.getLong("Nest")).toShortString()),
          false);
      if (note.getBoolean("Searching"))
        reader.displayClientMessage(Component.translatable("book.dragonous.search", code), false);
      if (reader.serverLevel().getEntity(id) instanceof DragonAnimal dragon
          && dragon.isAlive()
          && dragon.trust(reader.getUUID()) >= 50
          && reader.distanceToSqr(dragon) <= 128 * 128) {
        reader.displayClientMessage(
            Component.translatable(
                "book.dragonous.near", code, dragon.blockPosition().toShortString()),
            true);
      }
      reader.getCooldowns().addCooldown(this, 20);
    }
    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
  }

  @Override
  public void appendHoverText(
      ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
    var mate = selectedMate(stack);
    if (mate != null) {
      tooltip.add(
          Component.translatable(
              "book.dragonous.selected", MenuNumbers.displayId(MenuNumbers.fieldId(mate))));
      tooltip.add(Component.translatable("book.dragonous.breeding"));
      tooltip.add(Component.translatable("book.dragonous.trail"));
    }
  }
}
