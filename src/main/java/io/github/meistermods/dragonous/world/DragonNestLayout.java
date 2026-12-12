package io.github.meistermods.dragonous.world;

import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Plans the entire footprint before touching terrain. The egg clutch occupies the center. */
record DragonNestLayout(BlockPos center, Direction facing, Map<BlockPos, BlockState> blocks) {
  // Rows run from the rear of the nest to its entrance. Each mark dresses the ground.
  // '+' adds a low rim, 'o' a raised rock or log, and 'I' a pillar with a distinctive top.
  private enum Bed {
    CINDERS(
        Blocks.BLACKSTONE,
        Blocks.COAL_BLOCK,
        Blocks.BLACKSTONE_SLAB,
        Blocks.BASALT,
        Blocks.SMOOTH_BASALT,
        "  o++  ",
        " ++..I ",
        "o.....+",
        "+.....o",
        "+..... ",
        " I...+ ",
        "  + +  "),
    FROST(
        Blocks.SNOW_BLOCK,
        Blocks.CALCITE,
        Blocks.SNOW,
        Blocks.PACKED_ICE,
        Blocks.BLUE_ICE,
        "   I   ",
        " I.+.I ",
        "  ...  ",
        "I+...+I",
        "  ...  ",
        " o.+.o ",
        "   +   "),
    BOG(
        Blocks.MOSS_BLOCK,
        Blocks.ROOTED_DIRT,
        Blocks.MOSS_CARPET,
        Blocks.MOSS_BLOCK,
        Blocks.FLOWERING_AZALEA,
        "  II+  ",
        " I...+ ",
        "o..... ",
        "I....  ",
        "o..... ",
        " +....+",
        "   +I+ "),
    CAIRN(
        Blocks.SOUL_SOIL,
        Blocks.COBBLED_DEEPSLATE,
        Blocks.POLISHED_BLACKSTONE_BRICK_SLAB,
        Blocks.POLISHED_BLACKSTONE,
        Blocks.CRYING_OBSIDIAN,
        "   I   ",
        "  +.+  ",
        " o...I ",
        "+.....+",
        " I...o ",
        "  +.+  ",
        "   +   "),
    BURROW(
        Blocks.COARSE_DIRT,
        Blocks.TUFF,
        Blocks.COBBLESTONE_SLAB,
        Blocks.ANDESITE,
        Blocks.MOSSY_COBBLESTONE,
        " +oIo+ ",
        " o...I ",
        "I.....o",
        "o.....o",
        "+.....+",
        " +...+ ",
        "       "),
    BRUSH(
        Blocks.PODZOL,
        Blocks.ROOTED_DIRT,
        Blocks.SPRUCE_SLAB,
        Blocks.DARK_OAK_LOG,
        Blocks.OAK_LEAVES,
        "o  +  I",
        " o.+.o ",
        " +...+ ",
        "  ...  ",
        " +...+ ",
        " o...o ",
        "I     +");

    final Block bed;
    final Block edge;
    final Block low;
    final Block pillar;
    final Block crown;
    final String[] rows;

    Bed(Block bed, Block edge, Block low, Block pillar, Block crown, String... rows) {
      this.bed = bed;
      this.edge = edge;
      this.low = low;
      this.pillar = pillar;
      this.crown = crown;
      this.rows = rows;
    }
  }

  @Nullable
  static DragonNestLayout plan(
      WorldGenLevel level, ChunkPos chunk, DragonSpecies species, RandomSource random) {
    if (species == DragonSpecies.SKY_DRAGON) return cliff(level, chunk, random);
    int x = chunk.getMinBlockX() + 6 + random.nextInt(4);
    int z = chunk.getMinBlockZ() + 6 + random.nextInt(4);
    var center = surface(level, x, z);
    return ground(
        level,
        center,
        species,
        DragonBreath.forNest(level.getLevel(), center),
        Direction.from2DDataValue(random.nextInt(4)));
  }

  @Nullable
  static DragonNestLayout ground(
      WorldGenLevel level,
      BlockPos center,
      DragonSpecies species,
      DragonBreath breath,
      Direction facing) {
    Bed style =
        switch (species) {
          case DRAKE -> Bed.BURROW;
          case WYVERN -> Bed.BRUSH;
          case DRAGON ->
              switch (breath) {
                case FIRE -> Bed.CINDERS;
                case ICE -> Bed.FROST;
                case POISON -> Bed.BOG;
                case CURSE -> Bed.CAIRN;
              };
          case SKY_DRAGON -> throw new IllegalArgumentException("Sky dragons require a cliff");
        };
    var layout = new DragonNestLayout(center, facing, new LinkedHashMap<>());
    for (int row = 0; row < style.rows.length; row++) {
      String pattern = style.rows[row];
      for (int column = 0; column < pattern.length(); column++) {
        char mark = pattern.charAt(column);
        if (mark == ' ') continue;
        BlockPos point = layout.at(column - 3, row - 3);
        BlockPos feet = surface(level, point.getX(), point.getZ());
        var floor = feet.below();
        if (Math.abs(feet.getY() - center.getY()) > 1
            || !naturalSupport(level, floor)
            || !clear(level, feet)) return null;
        layout.blocks.put(floor, (mark == '.' ? style.bed : style.edge).defaultBlockState());
        if (mark == '+') {
          layout.blocks.put(feet, style.low.defaultBlockState());
        } else if (mark == 'o' || mark == 'I') {
          BlockState pillar = style.pillar.defaultBlockState();
          if (style == Bed.BRUSH && mark == 'o')
            pillar = pillar.setValue(RotatedPillarBlock.AXIS, facing.getAxis());
          layout.blocks.put(feet, pillar);
          if (mark == 'I') {
            if (!clear(level, feet.above())) return null;
            var cap = style.crown.defaultBlockState();
            if (cap.hasProperty(LeavesBlock.PERSISTENT))
              cap = cap.setValue(LeavesBlock.PERSISTENT, true);
            layout.blocks.put(feet.above(), cap);
          }
        }
      }
    }
    // Remove replaceable vegetation from the clutch cell when necessary.
    if (!level.isEmptyBlock(center)) layout.blocks.put(center, Blocks.AIR.defaultBlockState());
    return layout;
  }

  @Nullable
  private static DragonNestLayout cliff(WorldGenLevel level, ChunkPos chunk, RandomSource random) {
    int first = random.nextInt(64);
    int firstFacing = random.nextInt(4);
    for (int offset = 0; offset < 64; offset++) {
      int index = (first + offset) % 64;
      int x = chunk.getMinBlockX() + 4 + index % 8;
      int z = chunk.getMinBlockZ() + 4 + index / 8;
      BlockPos low = surface(level, x, z);
      for (int turn = 0; turn < 4; turn++) {
        Direction facing = Direction.from2DDataValue(firstFacing + turn);
        BlockPos wall = low.relative(facing.getOpposite(), 2);
        int top = surface(level, wall.getX(), wall.getZ()).getY();
        if (top - low.getY() < 5) continue;
        var layout = shelf(level, new BlockPos(x, top - 2, z), facing);
        if (layout != null) return layout;
      }
    }
    return null;
  }

  @Nullable
  static DragonNestLayout shelf(WorldGenLevel level, BlockPos center, Direction facing) {
    var layout = new DragonNestLayout(center, facing, new LinkedHashMap<>());
    // The three rear beams must meet the solid face. The front and the clutch hang over open air.
    for (int side = -1; side <= 1; side++) {
      BlockPos anchor = layout.at(side, -2);
      if (!naturalSupport(level, anchor.below()) || !naturalSupport(level, anchor)) return null;
    }
    for (int forward = -1; forward <= 2; forward++) {
      int width = forward == 2 ? 1 : 2;
      for (int side = -width; side <= width; side++) {
        var top = layout.at(side, forward);
        var deck = top.below();
        if (!clear(level, top) || !clear(level, top.above())) return null;
        if (!clear(level, deck)) {
          if (forward == -1 && naturalSupport(level, deck)) continue;
          return null;
        }
        boolean rim = Math.abs(side) == width;
        BlockState plank =
            Blocks.STRIPPED_SPRUCE_LOG
                .defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, facing.getAxis());
        layout.blocks.put(deck, top.equals(center) ? Blocks.HAY_BLOCK.defaultBlockState() : plank);
        if (rim) layout.blocks.put(top, Blocks.SPRUCE_SLAB.defaultBlockState());
        if (forward >= 0) {
          if (!clear(level, deck.below()) || !clear(level, deck.below(2))) return null;
          if (rim) layout.blocks.put(deck.below(), Blocks.HANGING_ROOTS.defaultBlockState());
        }
      }
    }
    if (!level.isEmptyBlock(center)) layout.blocks.put(center, Blocks.AIR.defaultBlockState());
    return layout;
  }

  BlockPos at(int right, int forward) {
    return center.relative(facing, forward).relative(facing.getClockWise(), right);
  }

  boolean canWrite(WorldGenLevel level, ChunkPos chunk) {
    return blocks.keySet().stream()
        .allMatch(
            pos ->
                new ChunkPos(pos).equals(chunk)
                    && !level.isOutsideBuildHeight(pos)
                    && level.ensureCanWrite(pos));
  }

  void place(WorldGenLevel level) {
    blocks.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS));
  }

  static BlockPos surface(WorldGenLevel level, int x, int z) {
    return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
  }

  private static boolean naturalSupport(WorldGenLevel level, BlockPos pos) {
    var block = level.getBlockState(pos);
    return block.isFaceSturdy(level, pos, Direction.UP)
        && block.getFluidState().isEmpty()
        && (block.is(BlockTags.DIRT)
            || block.is(BlockTags.BASE_STONE_OVERWORLD)
            || block.is(BlockTags.SAND)
            || block.is(BlockTags.TERRACOTTA)
            || block.is(Blocks.GRAVEL)
            || block.is(Blocks.CLAY)
            || block.is(Blocks.SNOW_BLOCK)
            || block.is(Blocks.PACKED_ICE)
            || block.is(Blocks.BASALT)
            || block.is(Blocks.SMOOTH_BASALT)
            || block.is(Blocks.BLACKSTONE)
            || block.is(Blocks.TUFF)
            || block.is(Blocks.CALCITE));
  }

  private static boolean clear(WorldGenLevel level, BlockPos pos) {
    var state = level.getBlockState(pos);
    return state.canBeReplaced() && state.getFluidState().isEmpty() && !state.hasBlockEntity();
  }
}
