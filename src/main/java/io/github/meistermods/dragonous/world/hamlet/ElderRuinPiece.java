package io.github.meistermods.dragonous.world.hamlet;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.item.ModItems;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraftforge.event.ForgeEventFactory;

/** The entire octagonal court, including its guardian, belongs to a single chunk. */
final class ElderRuinPiece extends StructurePiece {
  private static final ResourceLocation LOOT =
      ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "chests/elder_ruin");

  ElderRuinPiece(BlockPos center) {
    super(
        HamletWorldgen.RUIN_PIECE.get(),
        0,
        BoundingBox.fromCorners(center.offset(-7, -4, -7), center.offset(7, 8, 7)));
  }

  ElderRuinPiece(CompoundTag tag) {
    super(HamletWorldgen.RUIN_PIECE.get(), tag);
  }

  @Override
  protected void addAdditionalSaveData(
      StructurePieceSerializationContext context, CompoundTag tag) {}

  private static void put(WorldGenLevel level, BlockPos pos, Block block) {
    level.setBlock(pos, block.defaultBlockState(), 2);
  }

  private static Block paving(int x, int z, RandomSource random) {
    int ring = Math.max(x, z);
    if (ring == 1 || (x + z == 6 && ring < 6)) return Blocks.WAXED_OXIDIZED_CUT_COPPER;
    if (ring == 0 || ((x == 0 || z == 0) && ring == 3)) return Blocks.SEA_LANTERN;
    if (x == 0 || z == 0) return Blocks.POLISHED_DEEPSLATE;
    return switch (random.nextInt(12)) {
      case 0, 1 -> Blocks.MOSSY_STONE_BRICKS;
      case 2 -> Blocks.TUFF;
      case 3, 4 -> Blocks.CRACKED_DEEPSLATE_TILES;
      default -> Blocks.DEEPSLATE_TILES;
    };
  }

  @Override
  public void postProcess(
      WorldGenLevel level,
      StructureManager structures,
      ChunkGenerator generator,
      RandomSource random,
      BoundingBox bounds,
      ChunkPos chunk,
      BlockPos pivot) {
    BlockPos center = boundingBox.getCenter().below(2);
    if (!bounds.isInside(center)) return;

    for (int x = -7; x <= 7; x++) {
      for (int z = -7; z <= 7; z++) {
        int a = Math.abs(x), b = Math.abs(z);
        if (a + b > 10) continue;
        BlockPos floor = center.offset(x, 0, z);
        for (int y = -4; y < 0; y++) {
          if (y == -1 || !level.getBlockState(floor.above(y)).isSolid())
            put(level, floor.above(y), Blocks.COBBLED_DEEPSLATE);
        }
        put(level, floor, paving(a, b, random));
        for (int y = 1; y <= 8; y++) {
          if (!level.isEmptyBlock(floor.above(y))) put(level, floor.above(y), Blocks.AIR);
        }
        if ((a + b == 10 || a == 7 || b == 7) && a > 1 && b > 1 && random.nextInt(5) != 0) {
          put(
              level,
              floor.above(),
              random.nextBoolean() ? Blocks.MOSSY_STONE_BRICK_SLAB : Blocks.DEEPSLATE_BRICK_SLAB);
        }
      }
    }

    // Two surviving arches. The remaining piers have crumbled to different heights.
    for (var side : Direction.Plane.HORIZONTAL) {
      boolean intact = side == Direction.NORTH || side == Direction.WEST;
      var root = center.relative(side, 6);
      var across = side.getClockWise();
      for (int sign : new int[] {-1, 1}) {
        var foot = root.relative(across, sign * 2);
        int height = intact ? 5 : 1 + random.nextInt(4);
        for (int y = 1; y <= height; y++) {
          put(
              level,
              foot.above(y),
              y == 1 || y == height
                  ? Blocks.CHISELED_DEEPSLATE
                  : y == 4 ? Blocks.WAXED_WEATHERED_CUT_COPPER : Blocks.DEEPSLATE_BRICKS);
        }
        if (!intact) put(level, foot.above(height + 1), Blocks.DEEPSLATE_TILE_SLAB);
      }
      if (intact) {
        for (int d = -3; d <= 3; d++) {
          put(
              level,
              root.relative(across, d).above(6),
              d == 0 ? Blocks.SEA_LANTERN : Blocks.DEEPSLATE_TILES);
          put(
              level,
              root.relative(across, d).above(7),
              Math.abs(d) <= 1
                  ? Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB
                  : Blocks.DEEPSLATE_TILE_SLAB);
        }
        put(level, root.above(5), Blocks.CHAIN);
        level.setBlock(
            root.above(4),
            Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            2);
      }
      level.setBlock(
          center.relative(side).above(),
          Blocks.DEEPSLATE_TILE_STAIRS
              .defaultBlockState()
              .setValue(StairBlock.FACING, side.getOpposite()),
          2);
      var light = center.relative(side, 4).relative(across, 4);
      put(level, light.above(), Blocks.CHISELED_DEEPSLATE);
      put(level, light.above(2), Blocks.SOUL_LANTERN);
    }
    put(level, center.above(), Blocks.WAXED_OXIDIZED_CUT_COPPER);
    put(level, center.above(2), ModItems.ELDER_RUNESTONE.get());
    createChest(level, bounds, random, center.north(4).above(), LOOT, null);
    spawnGuardian(level, center.south(3).above(), random);
  }

  private static void spawnGuardian(WorldGenLevel level, BlockPos pos, RandomSource random) {
    if (!level.getLevel().getServer().isSpawningAnimals()
        || !level.getLevel().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
    var species = Util.getRandom(DragonSpecies.values(), random);
    var dragon = ModAnimals.type(species).create(level.getLevel());
    if (dragon == null) return;
    dragon.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, random.nextFloat() * 360, 0);
    dragon.setGrowthStage(
        random.nextInt(12) == 0 ? DragonAnimal.LEGENDARY_STAGE : DragonAnimal.ANCIENT_STAGE);
    dragon.setNest(pos);
    dragon.setAppearance(DragonAppearance.forNest(level.getSeed(), pos, random));
    ForgeEventFactory.onFinalizeSpawn(
        dragon, level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
    dragon.setPersistenceRequired();
    level.addFreshEntity(dragon);
  }
}
