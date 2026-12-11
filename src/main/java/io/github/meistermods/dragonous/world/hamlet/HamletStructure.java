package io.github.meistermods.dragonous.world.hamlet;

import com.mojang.serialization.Codec;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

final class HamletStructure extends Structure {
  static final Codec<HamletStructure> CODEC = simpleCodec(HamletStructure::new);
  private static final int MAX_GRADE = 6;

  private HamletStructure(StructureSettings settings) {
    super(settings);
  }

  @Override
  protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
    int x = ctx.chunkPos().getMiddleBlockX();
    int z = ctx.chunkPos().getMiddleBlockZ();
    int[] ground = new int[9];
    int i = 0;
    for (int dx = -18; dx <= 18; dx += 18) {
      for (int dz = -18; dz <= 18; dz += 18) {
        ground[i++] =
            ctx.chunkGenerator()
                .getFirstOccupiedHeight(
                    x + dx,
                    z + dz,
                    Heightmap.Types.OCEAN_FLOOR_WG,
                    ctx.heightAccessor(),
                    ctx.randomState());
      }
    }
    Arrays.sort(ground);
    if (ground[0] < ctx.chunkGenerator().getSeaLevel() - 1
        || ground[4] - ground[0] > MAX_GRADE
        || ground[8] - ground[4] > MAX_GRADE) {
      return Optional.empty();
    }
    BlockPos center = new BlockPos(x, ground[4], z);
    String plan = ctx.random().nextBoolean() ? "flaxfield" : "barleyfold";
    Rotation rotation = Rotation.getRandom(ctx.random());
    return Optional.of(
        new GenerationStub(
            center,
            pieces ->
                pieces.addPiece(
                    new HamletPiece(
                        ctx.structureTemplateManager(),
                        plan,
                        rotation,
                        center.offset(
                            -HamletPiece.RADIUS, -HamletPiece.FOUNDATION, -HamletPiece.RADIUS)))));
  }

  @Override
  public StructureType<?> type() {
    return HamletWorldgen.HAMLET.get();
  }
}
