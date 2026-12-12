package io.github.meistermods.dragonous.world.hamlet;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.village.HamletOccupation;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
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
        gradeColumn(level, cursor, graded, top);
      }
    }
    // Continue the lane down the graded surface at both ends, including in a rotated settlement.
    layApproach(level, chunkBounds, generator, 25, 0, 1);
    layApproach(level, chunkBounds, generator, 23, RADIUS * 2, -1);
    super.postProcess(level, structures, generator, random, chunkBounds, chunk, pivot);
  }

  private void layApproach(
      WorldGenLevel level,
      BoundingBox chunkBounds,
      ChunkGenerator generator,
      int x,
      int z,
      int inward) {
    int length = 7;
    BlockPos end = lanePosition(x, z);
    if (!BoundingBox.fromCorners(
            lanePosition(x - 1, z), lanePosition(x + 1, z + inward * (length - 1)))
        .intersects(chunkBounds)) return;
    // Sample unmodified terrain so both halves of a lane crossing a chunk edge use the same slope.
    int outside =
        generator.getFirstOccupiedHeight(
            end.getX(),
            end.getZ(),
            Heightmap.Types.OCEAN_FLOOR_WG,
            level,
            level.getLevel().getChunkSource().randomState());
    int rise = Mth.clamp(outside - end.getY(), -length, length);
    for (int step = 0; step < length; step++) {
      int y = end.getY() + Math.round(rise * (length - step) / (float) length);
      for (int side = -1; side <= 1; side++) {
        BlockPos column = lanePosition(x + side, z + inward * step);
        if (!chunkBounds.isInside(column)) continue;
        BlockPos surface = level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR_WG, column).below();
        if (Math.abs(surface.getY() - y) > 8 || !level.getFluidState(surface.above()).isEmpty())
          continue;
        gradeColumn(level, surface.mutable(), y, Blocks.DIRT_PATH.defaultBlockState());
      }
    }
  }

  private static void gradeColumn(
      WorldGenLevel level, BlockPos.MutableBlockPos surface, int targetY, BlockState top) {
    int height = surface.getY();
    for (int y = height; y < targetY; y++)
      level.setBlock(surface.setY(y), Blocks.DIRT.defaultBlockState(), 2);
    for (int y = height; y > targetY; y--)
      level.setBlock(surface.setY(y), Blocks.AIR.defaultBlockState(), 2);
    level.setBlock(surface.setY(targetY), top, 2);
  }

  private BlockPos lanePosition(int x, int z) {
    return StructureTemplate.calculateRelativePosition(
            placeSettings(), new BlockPos(x, FOUNDATION, z))
        .offset(templatePosition());
  }

  @Override
  protected void handleDataMarker(
      String role,
      BlockPos pos,
      ServerLevelAccessor level,
      RandomSource random,
      BoundingBox bounds) {
    if (!bounds.isInside(pos)) return;
    if (role.equals("sheep")) {
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
      if (!level.getLevel().getServer().isSpawningAnimals()
          || !level.getLevel().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
      var sheep = EntityType.SHEEP.create(level.getLevel());
      if (sheep == null) return;
      sheep.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, random.nextFloat() * 360, 0);
      ForgeEventFactory.onFinalizeSpawn(
          sheep, level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
      sheep.setPersistenceRequired();
      level.addFreshEntity(sheep);
      return;
    }
    var marker = role.split("@", 2);
    var occupation = HamletOccupation.byId(marker[0]);
    if (occupation == null && !role.equals("resident")) return;
    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    HamletResident resident = ModResidents.RESIDENT.get().create(level.getLevel());
    if (resident == null) return;
    resident.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360, 0);
    ForgeEventFactory.onFinalizeSpawn(
        resident, level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
    if (occupation != null) resident.setOccupation(occupation);
    resident.setHome(pos);
    resident.setHamlet(templatePosition().offset(RADIUS, FOUNDATION, RADIUS));
    if (marker.length == 2) resident.setHousehold(marker[1]);
    resident.setPersistenceRequired();
    level.addFreshEntity(resident);
  }
}
