package io.github.meistermods.dragonous.world.hamlet;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Lifecycle;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;

final class WildsChunkGenerator extends NoiseBasedChunkGenerator {
  static final Codec<WildsChunkGenerator> CODEC =
      RecordCodecBuilder.create(
          instance ->
              instance
                  .group(
                      BiomeSource.CODEC
                          .fieldOf("biome_source")
                          .forGetter(WildsChunkGenerator::getBiomeSource),
                      NoiseGeneratorSettings.CODEC
                          .fieldOf("settings")
                          .forGetter(WildsChunkGenerator::generatorSettings),
                      StructureSet.CODEC
                          .fieldOf("hamlets")
                          .forGetter(generator -> generator.hamlets))
                  .apply(instance, WildsChunkGenerator::new));

  private final Holder<StructureSet> hamlets;

  private WildsChunkGenerator(
      BiomeSource biomes, Holder<NoiseGeneratorSettings> settings, Holder<StructureSet> hamlets) {
    super(biomes, settings);
    this.hamlets = hamlets;
  }

  @Override
  protected Codec<? extends ChunkGenerator> codec() {
    return CODEC;
  }

  @Override
  public ChunkGeneratorStructureState createState(
      HolderLookup<StructureSet> sets, RandomState random, long seed) {
    // Keep the normal noise generator's seed-dependent stronghold rings and other structure sets.
    // This registry is local to generation in the Wilds and never published to other dimensions.
    var local = new MappedRegistry<StructureSet>(Registries.STRUCTURE_SET, Lifecycle.stable());
    sets.listElements()
        .filter(set -> !set.is(BuiltinStructureSets.VILLAGES))
        .forEach(set -> local.register(set.key(), set.value(), Lifecycle.stable()));
    local.register(BuiltinStructureSets.VILLAGES, hamlets.value(), Lifecycle.stable());
    return ChunkGeneratorStructureState.createForNormal(
        random, seed, getBiomeSource(), local.freeze().asLookup());
  }
}
