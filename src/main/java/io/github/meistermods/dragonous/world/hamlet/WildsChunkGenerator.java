package io.github.meistermods.dragonous.world.hamlet;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Lifecycle;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.meistermods.dragonous.frontier.FrontierSource;
import io.github.meistermods.dragonous.frontier.FrontierTerrain;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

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
                          .forGetter(generator -> generator.hamlets),
                      StructureSet.CODEC
                          .optionalFieldOf("ruins")
                          .forGetter(generator -> generator.ruins))
                  .apply(instance, WildsChunkGenerator::new));

  private final Holder<StructureSet> hamlets;
  private final Optional<Holder<StructureSet>> ruins;

  private WildsChunkGenerator(
      BiomeSource biomes,
      Holder<NoiseGeneratorSettings> settings,
      Holder<StructureSet> hamlets,
      Optional<Holder<StructureSet>> ruins) {
    super(biomes, settings);
    this.hamlets = hamlets;
    this.ruins = ruins;
  }

  boolean nearHamletSite(long seed, ChunkPos pos) {
    if (!(hamlets.value().placement() instanceof RandomSpreadStructurePlacement grid)) return false;
    // Check the four corners of the buffer without loading any chunks or generating the village.
    for (int dx = -3; dx <= 3; dx += 6) {
      for (int dz = -3; dz <= 3; dz += 6) {
        if (grid.getPotentialStructureChunk(seed, pos.x + dx, pos.z + dz).getChessboardDistance(pos)
            <= 3) return true;
      }
    }
    return false;
  }

  @Override
  public void applyCarvers(
      WorldGenRegion region,
      long seed,
      RandomState random,
      BiomeManager biomes,
      StructureManager structures,
      ChunkAccess chunk,
      GenerationStep.Carving step) {
    super.applyCarvers(region, seed, random, biomes, structures, chunk, step);
    // Retain the cave system beneath the landmarks without opening sinkholes in a nesting bed.
    if (step == GenerationStep.Carving.AIR && getBiomeSource() instanceof FrontierSource)
      FrontierTerrain.build(region.getSeed(), chunk);
  }

  @Override
  protected Codec<? extends ChunkGenerator> codec() {
    return CODEC;
  }

  @Override
  public ChunkGeneratorStructureState createState(
      HolderLookup<StructureSet> sets, RandomState random, long seed) {
    if (getBiomeSource() instanceof FrontierSource source) source.bind(seed);
    // Keep the normal noise generator's seed-dependent stronghold rings and other structure sets.
    // This registry is local to generation in the Wilds and never published to other dimensions.
    var local = new MappedRegistry<StructureSet>(Registries.STRUCTURE_SET, Lifecycle.stable());
    sets.listElements()
        .filter(set -> !set.is(BuiltinStructureSets.VILLAGES))
        .forEach(set -> local.register(set.key(), set.value(), Lifecycle.stable()));
    local.register(BuiltinStructureSets.VILLAGES, hamlets.value(), Lifecycle.stable());
    ruins.ifPresent(
        set ->
            local.register(
                ResourceKey.create(
                    Registries.STRUCTURE_SET, HamletWorldgen.ELDER_RUIN_KEY.location()),
                set.value(),
                Lifecycle.stable()));
    return ChunkGeneratorStructureState.createForNormal(
        random, seed, getBiomeSource(), local.freeze().asLookup());
  }
}
