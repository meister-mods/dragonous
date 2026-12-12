package io.github.meistermods.dragonous.frontier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** Wraps the overworld sampler only inside the Wilds. No global biome replacement. */
public final class FrontierSource extends BiomeSource {
  public static final Codec<FrontierSource> CODEC =
      RecordCodecBuilder.create(
          instance ->
              instance
                  .group(
                      BiomeSource.CODEC.fieldOf("delegate").forGetter(s -> s.delegate),
                      Biome.CODEC
                          .listOf()
                          .comapFlatMap(FrontierSource::validate, list -> list)
                          .fieldOf("regions")
                          .forGetter(s -> s.regions))
                  .apply(instance, FrontierSource::new));

  private static DataResult<List<Holder<Biome>>> validate(List<Holder<Biome>> list) {
    var types = Frontier.values();
    if (list.size() != types.length)
      return DataResult.error(() -> "Expected all Dragon Wilds regions");
    for (var type : types)
      if (!list.get(type.ordinal()).is(type.key()))
        return DataResult.error(() -> "Expected " + type.id() + " at region " + type.ordinal());
    return DataResult.success(list);
  }

  private final BiomeSource delegate;
  private final List<Holder<Biome>> regions;
  private volatile long seed;

  private FrontierSource(BiomeSource delegate, List<Holder<Biome>> regions) {
    this.delegate = delegate;
    this.regions = List.copyOf(regions);
  }

  /** Set by the dimension's generator when it binds the world seed, before any worker samples. */
  public void bind(long seed) {
    this.seed = seed;
  }

  @Override
  protected Codec<? extends BiomeSource> codec() {
    return CODEC;
  }

  @Override
  protected Stream<Holder<Biome>> collectPossibleBiomes() {
    return Stream.concat(delegate.possibleBiomes().stream(), regions.stream());
  }

  @Override
  public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
    if (y >= 4) {
      int bx = x << 2, bz = z << 2;
      var cell = Frontier.at(seed, bx, bz);
      if (cell.contains(bx, bz)) return regions.get(cell.region().ordinal());
    }
    return delegate.getNoiseBiome(x, y, z, sampler);
  }
}
