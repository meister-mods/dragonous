package io.github.meistermods.dragonous.world.hamlet;

import com.mojang.serialization.Codec;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

final class ElderRuin extends Structure {
  static final Codec<ElderRuin> CODEC = simpleCodec(ElderRuin::new);

  private ElderRuin(StructureSettings settings) {
    super(settings);
  }

  @Override
  protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
    if (!(ctx.chunkGenerator() instanceof WildsChunkGenerator wilds)
        || wilds.nearHamletSite(ctx.seed(), ctx.chunkPos())) return Optional.empty();
    int x = ctx.chunkPos().getMiddleBlockX();
    int z = ctx.chunkPos().getMiddleBlockZ();
    int[] surface = new int[9];
    int i = 0;
    for (int dx = -7; dx <= 7; dx += 7) {
      for (int dz = -7; dz <= 7; dz += 7) {
        surface[i++] =
            wilds.getFirstOccupiedHeight(
                x + dx,
                z + dz,
                Heightmap.Types.OCEAN_FLOOR_WG,
                ctx.heightAccessor(),
                ctx.randomState());
      }
    }
    Arrays.sort(surface);
    int floor = surface[4];
    if (surface[0] < wilds.getSeaLevel() - 1 || floor - surface[0] > 3 || surface[8] - floor > 3)
      return Optional.empty();
    var center = new BlockPos(x, floor, z);
    return Optional.of(
        new GenerationStub(center, pieces -> pieces.addPiece(new ElderRuinPiece(center))));
  }

  @Override
  public StructureType<?> type() {
    return HamletWorldgen.ELDER_RUIN.get();
  }
}
