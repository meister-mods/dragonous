package io.github.meistermods.dragonous.nest;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class NestClutch extends BlockEntity {
  final List<NestEgg> eggs = new ArrayList<>(3);

  public NestClutch(BlockPos pos, BlockState state) {
    super(NestEggs.CLUTCH.get(), pos, state);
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
    eggs.clear();
    for (var raw : tag.getList("Eggs", Tag.TAG_COMPOUND)) {
      var egg = NestEgg.read((CompoundTag) raw);
      if (egg != null && eggs.size() < 3) eggs.add(egg);
    }
  }
}
