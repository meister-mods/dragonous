package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.sanctuary.Sanctuary;
import io.github.meistermods.dragonous.world.PlacementCommit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class NestClutch extends BlockEntity {
  final List<NestEgg> eggs = new ArrayList<>(3);
  final PlacementCommit placement = new PlacementCommit();

  public NestClutch(BlockPos pos, BlockState state) {
    super(NestEggs.CLUTCH.get(), pos, state);
  }

  static void tick(Level level, BlockPos pos, BlockState state, NestClutch clutch) {
    // Spread incubation across the second. A chunk accrues time only while it is ticking.
    if (Math.floorMod(level.getGameTime() + pos.asLong(), 20) != 0) return;
    NestEgg ready = null;
    boolean advanced = false;
    for (int i = 0; i < clutch.eggs.size(); i++) {
      var egg = clutch.eggs.get(i);
      if (egg.incubationSeconds() < NestEgg.HATCH_SECONDS) {
        egg = egg.incubate();
        if (egg.keeper() != null
            && !egg.wild()
            && egg.incubationSeconds() < NestEgg.HATCH_SECONDS
            && Sanctuary.hatchery((ServerLevel) level, pos, egg.keeper())) egg = egg.incubate();
        clutch.eggs.set(i, egg);
        advanced = true;
      }
      if (ready == null
          && egg.incubationSeconds() == NestEgg.HATCH_SECONDS
          && !NestRecovery.awaitingFamily((ServerLevel) level, egg)) ready = egg;
    }
    if (advanced) clutch.setChanged();
    if (ready != null) NestEggs.hatch((ServerLevel) level, pos, clutch, ready);
  }

  @Override
  protected void saveAdditional(CompoundTag tag) {
    super.saveAdditional(tag);
    var list = new ListTag();
    for (var egg : eggs) list.add(egg.save());
    tag.put("Eggs", list);
  }

  @Override
  public void load(CompoundTag tag) {
    super.load(tag);
    placement.clear();
    eggs.clear();
    for (var raw : tag.getList("Eggs", Tag.TAG_COMPOUND)) {
      var egg = NestEgg.read((CompoundTag) raw);
      if (egg != null && eggs.size() < 3) eggs.add(egg);
    }
  }
}
