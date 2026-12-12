package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import java.util.EnumSet;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/**
 * A guardian must reach an actual egg, then carry it home. The main-hand stack survives saves and
 * drops on death.
 */
public final class RecoverNestEggGoal extends Goal {
  private final DragonAnimal dragon;
  @Nullable private ItemEntity loose;
  @Nullable private BlockPos placed;
  @Nullable private UUID wanted;
  private int nextSearch;
  private int nextPath;

  public RecoverNestEggGoal(DragonAnimal dragon) {
    this.dragon = dragon;
    setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
  }

  private GlobalPos home() {
    return GlobalPos.of(dragon.level().dimension(), dragon.getNest());
  }

  @Override
  public boolean canUse() {
    if (!(dragon.level() instanceof ServerLevel level) || dragon.isLeashed()) return false;
    var carried = NestEgg.fromItem(dragon.getMainHandItem());
    if (carried != null && carried.home().equals(home())) return true;
    if (!dragon.getMainHandItem().isEmpty() || dragon.tickCount < nextSearch) return false;
    nextSearch = dragon.tickCount + 20;
    var history = NestHistory.get(level.getServer());
    var cases = history.cases(home());
    if (cases.isEmpty()) return false;
    double closest = 32 * 32;
    for (var item :
        level.getEntitiesOfClass(ItemEntity.class, dragon.getBoundingBox().inflate(32))) {
      var egg = NestEgg.fromItem(item.getItem());
      double distance = dragon.distanceToSqr(item);
      if (egg != null && egg.home().equals(home()) && history.missing(egg) && distance < closest) {
        closest = distance;
        loose = item;
        wanted = egg.id();
      }
    }
    for (var entry : cases.entrySet()) {
      var at = entry.getValue().placed;
      if (at == null || !at.dimension().equals(level.dimension()) || !level.hasChunkAt(at.pos()))
        continue;
      double distance = dragon.distanceToSqr(Vec3.atCenterOf(at.pos()));
      if (distance < closest && placedEgg(level, at.pos(), entry.getKey()) != null) {
        closest = distance;
        placed = at.pos();
        wanted = entry.getKey();
        loose = null;
      }
    }
    return wanted != null;
  }

  @Override
  public boolean canContinueToUse() {
    return !dragon.isLeashed()
        && (NestEgg.fromItem(dragon.getMainHandItem()) != null
            || (loose != null && loose.isAlive())
            || placed != null);
  }

  @Override
  public void start() {
    nextPath = 0;
  }

  @Override
  public void stop() {
    loose = null;
    placed = null;
    wanted = null;
    dragon.getNavigation().stop();
  }

  @Override
  public void tick() {
    var level = (ServerLevel) dragon.level();
    var history = NestHistory.get(level.getServer());
    var carried = NestEgg.fromItem(dragon.getMainHandItem());
    if (carried != null) {
      if (!carried.home().equals(home())) {
        stop();
        return;
      }
      if (!approach(Vec3.atBottomCenterOf(dragon.getNest()))) return;
      if (!deposit(level, carried)) return;
      dragon.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
      NestRecovery.confirm(level, carried);
      stop();
      return;
    }
    if (loose != null) {
      var egg = NestEgg.fromItem(loose.getItem());
      if (!loose.isAlive() || egg == null || !egg.id().equals(wanted) || !history.missing(egg)) {
        stop();
        return;
      }
      if (!approach(loose.position())) return;
      loose.discard();
      carry(egg);
    } else if (placed != null) {
      var egg = placedEgg(level, placed, wanted);
      if (egg == null || !history.missing(egg)) {
        stop();
        return;
      }
      if (!approach(Vec3.atBottomCenterOf(placed))) return;
      if (placed.equals(dragon.getNest())) {
        NestRecovery.confirm(level, egg);
        stop();
      } else {
        NestEggs.remove(level, placed, (NestClutch) level.getBlockEntity(placed), egg);
        history.displaced(egg, null);
        carry(egg);
      }
    }
  }

  @Nullable
  private NestEgg placedEgg(ServerLevel level, BlockPos pos, @Nullable UUID id) {
    if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof NestClutch clutch) {
      for (var egg : clutch.eggs) if (egg.id().equals(id) && egg.home().equals(home())) return egg;
    }
    return null;
  }

  private void carry(NestEgg egg) {
    dragon.setItemSlot(EquipmentSlot.MAINHAND, egg.item());
    dragon.setDropChance(EquipmentSlot.MAINHAND, 2.0F);
    loose = null;
    placed = null;
    wanted = null;
    nextPath = 0;
  }

  private boolean approach(Vec3 destination) {
    if (dragon.distanceToSqr(destination) <= 6.25) return true;
    if (dragon.tickCount >= nextPath) {
      nextPath = dragon.tickCount + 10;
      dragon.getNavigation().moveTo(destination.x, destination.y, destination.z, 1.15);
    }
    return false;
  }

  private boolean deposit(ServerLevel level, NestEgg egg) {
    var center = dragon.getNest();
    // A copied stack with the same identity cannot evict an egg already in its home slot.
    if (placedEgg(level, center, egg.id()) != null) return true;
    if (level.getBlockEntity(center) instanceof NestClutch clutch && clutch.eggs.size() == 3) {
      // A new clutch may have been laid during a long absence. Make room for the returning egg.
      var spare = clutch.eggs.get(clutch.eggs.size() - 1);
      if (!spare.home().equals(egg.home())
          || spare.species() != egg.species()
          || spare.shell() != egg.shell()
          || spare.bands() != egg.bands()
          || !spare.wild()) return false;
      NestEggs.remove(level, center, clutch, spare);
      Block.popResource(level, center, spare.item());
    }
    return NestEggs.place(level, center, egg);
  }
}
