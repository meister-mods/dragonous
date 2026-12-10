package io.github.meistermods.dragonous.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.ForgeEventFactory;

/** A one-block-deep wall face. The lateral direction runs along the wall. */
record DrakeImpactFace(BlockPos bottomCenter, Direction lateral) {
  enum Result {
    BROKEN,
    RESISTED,
    BLOCKED
  }

  private record Member(BlockPos pos, BlockState state, ItemStack tool, double chance) {}

  boolean contains(BlockPos pos) {
    int height = pos.getY() - bottomCenter.getY();
    if (height < 0 || height > 2) return false;
    int dx = pos.getX() - bottomCenter.getX();
    int dz = pos.getZ() - bottomCenter.getZ();
    return lateral.getAxis() == Direction.Axis.X
        ? dz == 0 && Math.abs(dx) <= 1
        : dx == 0 && Math.abs(dz) <= 1;
  }

  Result strike(ServerLevel level, Drake drake, BlockPos hit) {
    var face = new LinkedHashMap<BlockPos, BlockState>();
    // Top first so an item attached to a support below can be harvested before the support.
    for (int row = 2; row >= 0; row--) {
      for (int offset = -1; offset <= 1; offset++) {
        BlockPos pos = bottomCenter.above(row).relative(lateral, offset);
        if (!level.isLoaded(pos)) return Result.BLOCKED;
        face.put(pos, level.getBlockState(pos));
      }
    }
    var connected = new HashSet<BlockPos>();
    collectConnected(drake, hit, face, connected);
    if (connected.isEmpty()) return Result.BLOCKED;

    var members = new ArrayList<Member>(connected.size());
    for (var entry : face.entrySet()) {
      BlockPos pos = entry.getKey();
      if (!connected.contains(pos)) continue;
      BlockState state = entry.getValue();
      var tool = Drake.harvestTool(state);
      double chance = Drake.breakChance(state, level, pos, tool);
      if (tool == null
          || chance <= 0
          || !level.getWorldBorder().isWithinBounds(pos)
          || !state.canEntityDestroy(level, pos, drake)) return Result.BLOCKED;
      members.add(new Member(pos, state, tool, chance));
    }

    for (var member : members) {
      if (!ForgeEventFactory.onEntityDestroyBlock(drake, member.pos, member.state))
        return Result.BLOCKED;
    }
    // Protection hooks can change other cells in the face, including a previously empty gap.
    if (!ForgeEventFactory.getMobGriefingEvent(level, drake)) return Result.BLOCKED;
    for (var entry : face.entrySet()) {
      if (level.getBlockState(entry.getKey()) != entry.getValue()) return Result.BLOCKED;
    }

    if (drake.getRandom().nextDouble() >= groupChance(members)) return Result.RESISTED;
    for (var member : members) {
      BlockState current = level.getBlockState(member.pos);
      // Neighbor updates can change a fence's connections or already remove the other half of a
      // door.
      if (!current.is(member.state.getBlock())) continue;
      var blockEntity = level.getBlockEntity(member.pos);
      if (level.destroyBlock(member.pos, false, drake)) {
        Block.dropResources(current, level, member.pos, blockEntity, drake, member.tool.copy());
      }
    }
    return Result.BROKEN;
  }

  private void collectConnected(
      Drake drake, BlockPos pos, Map<BlockPos, BlockState> face, Set<BlockPos> connected) {
    var state = face.get(pos);
    if (state == null || connected.contains(pos)) return;
    var shape = drake.impactShape(state, pos);
    if (shape.isEmpty()
        || pos.getY() + shape.max(Direction.Axis.Y) <= drake.getBoundingBox().minY + 0.0001) return;
    connected.add(pos);
    collectConnected(drake, pos.above(), face, connected);
    collectConnected(drake, pos.below(), face, connected);
    collectConnected(drake, pos.relative(lateral), face, connected);
    collectConnected(drake, pos.relative(lateral.getOpposite()), face, connected);
  }

  private static double groupChance(List<Member> members) {
    // Average expected attempts (1 / p). Normalizing to the first member gives exactly its
    // probability for a homogeneous face, regardless of the number of blocks in the group.
    double reference = members.get(0).chance;
    double relativeAttempts = 0;
    for (var member : members) relativeAttempts += reference / member.chance;
    return reference / (relativeAttempts / members.size());
  }
}
