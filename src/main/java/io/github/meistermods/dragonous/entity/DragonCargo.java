package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.sanctuary.Sanctuary;
import io.github.meistermods.dragonous.sanctuary.SupplyInventory;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Only the harness is owned. A dragon retains its normal trust, hunger and combat behaviour. */
final class DragonCargo extends SupplyInventory {
  private final DragonAnimal dragon;
  @Nullable private UUID keeper;

  DragonCargo(DragonAnimal dragon) {
    this.dragon = dragon;
  }

  boolean canTravelWith(ServerPlayer player) {
    return keeper == null || keeper.equals(player.getUUID());
  }

  @Override
  public boolean stillValid(Player player) {
    return player.getUUID().equals(keeper)
        && player.isAlive()
        && !player.isSpectator()
        && dragon.isAlive()
        && !dragon.isRemoved()
        && dragon.level() == player.level()
        && dragon.hasPanniers()
        && player.canReach(dragon, 0)
        && player.hasLineOfSight(dragon);
  }

  void use(ServerPlayer player, ItemStack held) {
    if (keeper == null) {
      if (!held.is(ModItems.PANNIERS.get())
          || dragon.getGrowthStage() < 4
          || !dragon.trustsForCare(player, 70)) {
        player.displayClientMessage(Sanctuary.text("cargo_trust"), true);
        return;
      }
      keeper = player.getUUID();
      dragon.setPanniers(true);
      if (!player.getAbilities().instabuild) held.shrink(1);
      player.displayClientMessage(Sanctuary.text("cargo_keys"), false);
    }
    if (!stillValid(player)) {
      player.displayClientMessage(Sanctuary.text("private"), true);
      return;
    }
    if (player.isShiftKeyDown() && held.is(Items.STRING)) {
      if (!isEmpty()) {
        player.displayClientMessage(Sanctuary.text("unload"), true);
        return;
      }
      keeper = null;
      dragon.setPanniers(false);
      ModRewards.give(player, new ItemStack(ModItems.PANNIERS.get()));
      return;
    }
    player.openMenu(
        new SimpleMenuProvider(
            (id, inventory, p) -> new ChestMenu(MenuType.GENERIC_9x1, id, inventory, this, 1),
            ModItems.PANNIERS.get().getDescription()));
  }

  void drop() {
    if (keeper == null || dragon.level().isClientSide) return;
    keeper = null;
    dragon.setPanniers(false);
    dragon.spawnAtLocation(ModItems.PANNIERS.get());
    for (int i = 0; i < getContainerSize(); i++) {
      var stack = removeItemNoUpdate(i);
      if (!stack.isEmpty()) dragon.spawnAtLocation(stack);
    }
  }

  void save(CompoundTag tag) {
    if (keeper == null) return;
    tag.putUUID("Harness", keeper);
    tag.put("Panniers", createTag());
  }

  void load(CompoundTag tag) {
    keeper = tag.hasUUID("Harness") ? tag.getUUID("Harness") : null;
    dragon.setPanniers(keeper != null);
    if (keeper != null) fromTag(tag.getList("Panniers", Tag.TAG_COMPOUND));
    else clearContent();
  }
}
