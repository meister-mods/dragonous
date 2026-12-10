package io.github.meistermods.dragonous.world.hamlet;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.entity.ModResidents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraftforge.event.ForgeEventFactory;

final class HamletPiece extends TemplateStructurePiece {
  static final int RADIUS = 24;
  static final int FOUNDATION = 4;

  HamletPiece(StructureTemplateManager templates, String plan, Rotation rotation, BlockPos origin) {
    this(
        templates,
        ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "hamlet/" + plan),
        rotation,
        origin);
  }

  private HamletPiece(
      StructureTemplateManager templates, ResourceLocation id, Rotation rotation, BlockPos origin) {
    super(
        HamletWorldgen.HAMLET_PIECE.get(),
        0,
        templates,
        id,
        id.toString(),
        settings(rotation),
        origin);
  }

  HamletPiece(StructureTemplateManager templates, CompoundTag tag) {
    super(
        HamletWorldgen.HAMLET_PIECE.get(),
        tag,
        templates,
        id -> settings(Rotation.valueOf(tag.getString("Rotation"))));
  }

  private static StructurePlaceSettings settings(Rotation rotation) {
    return new StructurePlaceSettings()
        .setRotation(rotation)
        .setRotationPivot(new BlockPos(RADIUS, 0, RADIUS))
        .setKeepLiquids(false)
        .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
  }

  @Override
  protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
    super.addAdditionalSaveData(ctx, tag);
    tag.putString("Rotation", getRotation().name());
  }

  @Override
  public void postProcess(
      WorldGenLevel level,
      StructureManager structures,
      ChunkGenerator generator,
      RandomSource random,
      BoundingBox chunkBounds,
      ChunkPos chunk,
      BlockPos pivot) {
    // The streets and thresholds share a floor. Grade the open yards towards it and taper
    // the earthworks into the original terrain over the outer few blocks of the site.
    BoundingBox site = getBoundingBox();
    int ground = templatePosition().getY() + FOUNDATION;
    var cursor = new BlockPos.MutableBlockPos();
    for (int x = Math.max(site.minX(), chunkBounds.minX());
        x <= Math.min(site.maxX(), chunkBounds.maxX());
        x++) {
      for (int z = Math.max(site.minZ(), chunkBounds.minZ());
          z <= Math.min(site.maxZ(), chunkBounds.maxZ());
          z++) {
        int edge =
            Math.min(
                Math.min(x - site.minX(), site.maxX() - x),
                Math.min(z - site.minZ(), site.maxZ() - z));
        int surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
        if (Math.abs(ground - surface) > 8) continue;
        int graded = Mth.clamp(ground, surface - edge / 2, surface + edge / 2);
        if (graded == surface) continue;
        var top = level.getBlockState(cursor.set(x, surface, z));
        if (graded > surface) {
          for (int y = surface; y < graded; y++)
            level.setBlock(cursor.set(x, y, z), Blocks.DIRT.defaultBlockState(), 2);
        } else {
          for (int y = surface; y > graded; y--)
            level.setBlock(cursor.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(cursor.set(x, graded, z), top, 2);
      }
    }
    // Continue the lane down the graded surface at both ends, including in a rotated settlement.
    for (int step = 0; step < 7; step++) {
      for (int side = -1; side <= 1; side++) {
        layApproach(level, chunkBounds, 25 + side, step);
        layApproach(level, chunkBounds, 23 + side, RADIUS * 2 - step);
      }
    }
    super.postProcess(level, structures, generator, random, chunkBounds, chunk, pivot);
  }

  private void layApproach(WorldGenLevel level, BoundingBox chunkBounds, int x, int z) {
    BlockPos column =
        StructureTemplate.calculateRelativePosition(placeSettings(), new BlockPos(x, FOUNDATION, z))
            .offset(templatePosition());
    if (!chunkBounds.isInside(column)) return;
    BlockPos surface = level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR_WG, column).below();
    if (Math.abs(surface.getY() - column.getY()) <= 8
        && level.getFluidState(surface.above()).isEmpty()) {
      level.setBlock(surface, Blocks.DIRT_PATH.defaultBlockState(), 2);
    }
  }

  @Override
  protected void handleDataMarker(
      String role,
      BlockPos pos,
      ServerLevelAccessor level,
      RandomSource random,
      BoundingBox bounds) {
    if (!bounds.isInside(pos) || !(role.equals("resident") || role.equals("hunter"))) return;
    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    HamletResident resident = ModResidents.RESIDENT.get().create(level.getLevel());
    if (resident == null) return;
    resident.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360, 0);
    ForgeEventFactory.onFinalizeSpawn(
        resident, level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
    resident.setHunter(role.equals("hunter"));
    resident.setHome(pos);
    resident.setPersistenceRequired();
    level.addFreshEntity(resident);
  }
}
