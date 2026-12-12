package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.village.HamletLedger.Hamlet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;

/** A construction project centred on the builder's crafting table. Entrances face south. */
final class TownPlan {
  private final BlockPos origin;
  private final int tier;
  private final Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
  private final Map<Item, Integer> materials;
  private final Block cloth;
  private final Block industry;

  TownPlan(BlockPos origin, Hamlet home) {
    this.origin = origin.immutable();
    tier = home.tier;
    cloth =
        switch (home.policy()) {
          case FARMERS -> Blocks.YELLOW_WOOL;
          case HUNTERS -> Blocks.RED_WOOL;
          case SHRINE -> Blocks.PURPLE_WOOL;
          case HAVEN -> Blocks.LIME_WOOL;
          case MERCHANTS -> Blocks.CYAN_WOOL;
          case SCHOLARS -> Blocks.BLUE_WOOL;
        };
    industry =
        switch (home.policy()) {
          case FARMERS -> Blocks.COMPOSTER;
          case HUNTERS -> Blocks.FLETCHING_TABLE;
          case SHRINE -> Blocks.LECTERN;
          case HAVEN -> Blocks.HAY_BLOCK;
          case MERCHANTS -> Blocks.BARREL;
          case SCHOLARS -> Blocks.BREWING_STAND;
        };
    materials =
        switch (tier) {
          case 1 -> Map.of(Items.OAK_PLANKS, 16, Items.WHITE_WOOL, 4);
          case 2 -> Map.of(Items.STONE_BRICKS, 32, Items.GLASS, 4);
          case 3 -> Map.of(Items.STONE_BRICKS, 64, Items.COPPER_BLOCK, 4);
          default -> throw new IllegalArgumentException("No project at tier " + tier);
        };
    switch (tier) {
      case 1 -> stall();
      case 2 -> hall();
      case 3 -> tower();
      default -> throw new IllegalStateException();
    }
  }

  int width() {
    return tier == 1 ? 5 : 7;
  }

  int height() {
    return switch (tier) {
      case 1 -> 5;
      case 2 -> 8;
      default -> 9;
    };
  }

  private void put(int x, int y, int z, Block b) {
    put(x, y, z, b.defaultBlockState());
  }

  private void put(int x, int y, int z, BlockState b) {
    plan.put(origin.offset(x, y, z), b);
  }

  private void stall() {
    for (int x : new int[] {-2, 2})
      for (int z : new int[] {-1, 1}) {
        for (int y = 0; y <= 2; y++) put(x, y, z, Blocks.SPRUCE_LOG);
        put(x, 3, z, Blocks.STRIPPED_SPRUCE_LOG);
      }
    for (int x = -2; x <= 2; x++)
      for (int z = -2; z <= 2; z++) {
        put(x, Math.abs(z) == 2 ? 3 : 4, z, (x & 1) == 0 ? cloth : Blocks.WHITE_WOOL);
      }
    for (int x : new int[] {-1, 1}) {
      put(x, 0, 1, Blocks.SPRUCE_PLANKS);
      put(x, 2, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }
    put(-1, 0, -1, Blocks.STONECUTTER);
    put(1, 0, -1, industry);
    put(-2, 0, 0, Blocks.BARREL);
    put(2, 0, 0, Blocks.HAY_BLOCK);
    put(-1, 1, 1, Blocks.POTTED_OXEYE_DAISY);
    put(1, 1, 1, Blocks.WHITE_CARPET);
    for (int x : new int[] {-2, 2}) {
      put(x, 0, 2, Blocks.BARREL);
      put(x, 1, 2, x < 0 ? Blocks.POTTED_FERN : Blocks.POTTED_POPPY);
      put(
          x,
          0,
          -2,
          Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
    }
  }

  private void hall() {
    for (int x = -2; x <= 2; x++)
      for (int z = -2; z <= 2; z++) {
        if (Math.abs(x) < 2 && Math.abs(z) < 2) continue;
        boolean beam = Math.abs(x) == 2 && Math.abs(z) == 2;
        for (int y = 0; y <= 3; y++) {
          if (x == 0 && z == 2 && y <= 2) continue;
          put(
              x,
              y,
              z,
              beam || y == 3
                  ? Blocks.STRIPPED_SPRUCE_LOG
                  : y == 0
                      ? Blocks.STONE_BRICKS
                      : (x == 0 || z == 0) ? Blocks.GLASS : Blocks.WHITE_TERRACOTTA);
        }
      }
    for (int x = -3; x <= 3; x++)
      for (int z = -3; z <= 3; z++) {
        int y = 7 - Math.abs(x);
        if (x == 0) put(x, y, z, Blocks.DARK_OAK_SLAB);
        else
          put(
              x,
              y,
              z,
              (Math.abs(z) == 3 ? Blocks.WARPED_STAIRS : Blocks.DARK_OAK_STAIRS)
                  .defaultBlockState()
                  .setValue(StairBlock.FACING, x < 0 ? Direction.EAST : Direction.WEST));
        if (Math.abs(z) == 2)
          for (int i = 4; i < y; i++)
            put(x, i, z, x == 0 ? Blocks.SPRUCE_LOG : Blocks.WHITE_TERRACOTTA);
      }
    for (int x : new int[] {-1, 1}) {
      put(x, 0, 3, Blocks.STONE_BRICKS);
      put(x, 1, 3, Blocks.LANTERN);
      put(x, 0, -1, Blocks.BOOKSHELF);
    }
    put(0, 0, -1, Blocks.CARTOGRAPHY_TABLE);
    put(-1, 0, 0, industry);
    put(0, 4, 3, cloth);
    put(0, 5, 3, Blocks.CHISELED_STONE_BRICKS);
    for (int x : new int[] {-2, 2}) {
      put(x, 0, 3, Blocks.BARREL);
      put(x, 1, 3, x < 0 ? Blocks.POTTED_AZURE_BLUET : Blocks.POTTED_RED_TULIP);
      put(
          x,
          3,
          3,
          Blocks.SPRUCE_STAIRS
              .defaultBlockState()
              .setValue(StairBlock.FACING, Direction.NORTH)
              .setValue(StairBlock.HALF, Half.TOP));
      for (int z : new int[] {-2, 2}) put(x, 0, z, Blocks.STONE_BRICKS);
      for (int z : new int[] {-1, 1}) {
        put(x < 0 ? -3 : 3, 0, z, Blocks.MOSS_BLOCK);
        put(x < 0 ? -3 : 3, 1, z, Blocks.AZALEA);
      }
      put(x / 2, 3, 3, Blocks.SPRUCE_SLAB);
      put(x / 2, 4, 3, Blocks.SPRUCE_PLANKS);
    }
    put(0, 3, 3, Blocks.SPRUCE_SLAB);
    for (int y = 4; y <= 6; y++) put(2, y, -1, Blocks.BRICKS);
    put(2, 7, -1, Blocks.BRICK_SLAB);
    put(0, 3, 0, Blocks.SEA_LANTERN);
  }

  private void tower() {
    for (int x = -3; x <= 3; x++)
      for (int z = -3; z <= 3; z++) {
        int edge = Math.max(Math.abs(x), Math.abs(z));
        if (edge == 3) {
          boolean corner = Math.abs(x) == 3 && Math.abs(z) == 3;
          for (int y = 0; y < 5; y++) {
            if (Math.abs(x) <= 1 && Math.abs(z) == 3 && y < 3) continue;
            if (!corner && y == 2 && Math.abs(x) == 3 && z == 0) put(x, y, z, Blocks.IRON_BARS);
            else
              put(
                  x,
                  y,
                  z,
                  y == 3
                      ? Blocks.POLISHED_ANDESITE
                      : Math.floorMod(x + y + z, 7) == 0
                          ? Blocks.MOSSY_STONE_BRICKS
                          : Blocks.STONE_BRICKS);
          }
          if ((x + z) % 2 == 0) put(x, 5, z, Blocks.STONE_BRICK_WALL);
          if (corner) put(x, 6, z, Blocks.LANTERN);
        } else if (!(x == -2 && z == -1)) put(x, 4, z, Blocks.SPRUCE_PLANKS);
      }
    for (int y = 0; y <= 4; y++)
      put(
          -2,
          y,
          -1,
          Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
    for (int x : new int[] {-2, 2})
      for (int z : new int[] {-2, 2}) {
        put(x, 0, z, Blocks.CUT_COPPER);
        put(x, 1, z, Blocks.LANTERN);
      }
    for (int x : new int[] {-1, 1})
      for (int z : new int[] {-1, 1}) {
        put(x, 5, z, Blocks.STRIPPED_SPRUCE_LOG);
        put(x, 6, z, Blocks.SPRUCE_FENCE);
      }
    for (int x = -2; x <= 2; x++)
      for (int z = -2; z <= 2; z++)
        put(
            x,
            7,
            z,
            Math.max(Math.abs(x), Math.abs(z)) == 2 ? Blocks.WEATHERED_CUT_COPPER_SLAB : cloth);
    put(0, 8, 0, Blocks.LIGHTNING_ROD);
    for (int z : new int[] {-3, 3}) {
      put(0, 4, z, cloth);
      put(0, 3, z, Blocks.CHISELED_STONE_BRICKS);
      for (int x : new int[] {-2, 2}) {
        put(x, 1, z, Blocks.CHISELED_STONE_BRICKS);
        put(x, 4, z, Blocks.WAXED_CUT_COPPER);
        put(
            x / 2,
            2,
            z,
            Blocks.STONE_BRICK_STAIRS
                .defaultBlockState()
                .setValue(StairBlock.FACING, x < 0 ? Direction.WEST : Direction.EAST)
                .setValue(StairBlock.HALF, Half.TOP));
      }
    }
    for (int x : new int[] {-3, 3}) {
      for (int z : new int[] {-2, 2}) {
        put(x, 1, z, Blocks.MOSSY_STONE_BRICKS);
        put(x, 4, z, Blocks.WAXED_CUT_COPPER);
      }
    }
    put(1, 0, 0, Blocks.BREWING_STAND);
    put(-1, 0, 0, industry);
    put(0, 5, 0, Blocks.BELL);
  }

  boolean affordable(ServerPlayer player) {
    return materials.entrySet().stream()
        .allMatch(e -> TownWorks.canPay(player, e.getKey(), e.getValue()));
  }

  boolean clear(ServerPlayer player) {
    var world = player.serverLevel();
    int r = width() / 2;
    if (!world.hasChunksAt(origin.offset(-r, 0, -r), origin.offset(r, 0, r))
        || !player.mayBuild()
        || !world.getBlockState(origin).is(Blocks.CRAFTING_TABLE)) return false;
    for (int x = -r; x <= r; x++)
      for (int z = -r; z <= r; z++) {
        var floor = origin.offset(x, -1, z);
        if (!world.getBlockState(floor).isFaceSturdy(world, floor, Direction.UP)) return false;
      }
    for (var pos : plan.keySet()) {
      if (!world.isInWorldBounds(pos)
          || !world.getWorldBorder().isWithinBounds(pos)
          || !world.isEmptyBlock(pos)
          || !world.mayInteract(player, pos)
          || !player.mayUseItemAt(pos, Direction.UP, player.getMainHandItem())
          || !world
              .getEntitiesOfClass(
                  LivingEntity.class, new AABB(pos), e -> e.isAlive() && !e.isSpectator())
              .isEmpty()) return false;
    }
    return true;
  }

  boolean raise(ServerPlayer player, BooleanSupplier settle) {
    if (!affordable(player) || !clear(player)) return false;
    var world = player.serverLevel();
    var before = new ArrayList<BlockSnapshot>();
    boolean success = false;
    try {
      for (var entry : plan.entrySet()) {
        var pos = entry.getKey();
        if (!world.isEmptyBlock(pos)) return false;
        before.add(BlockSnapshot.create(world.dimension(), world, pos));
        if (!world.setBlock(pos, entry.getValue(), Block.UPDATE_CLIENTS)) return false;
      }
      if (ForgeEventFactory.onMultiBlockPlace(player, before, Direction.UP)
          || !affordable(player)
          || !settle.getAsBoolean()) return false;
      success = true;
    } finally {
      if (!success) for (int i = before.size() - 1; i >= 0; i--) before.get(i).restore(true, false);
    }
    materials.forEach((item, n) -> TownWorks.take(player, item, n));
    plan.forEach((pos, state) -> world.updateNeighborsAt(pos, state.getBlock()));
    return true;
  }
}
