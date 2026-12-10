package io.github.meistermods.dragonous.world;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.world.hamlet.HamletWorldgen;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/** Populates a generated chunk once with the residents of a single terrestrial nest. */
public final class DragonNests extends Feature<NoneFeatureConfiguration> {
  public static final ResourceKey<Level> DRAGON_WILDS =
      ResourceKey.create(
          Registries.DIMENSION,
          ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "dragon_wilds"));
  private static final DeferredRegister<Feature<?>> FEATURES =
      DeferredRegister.create(ForgeRegistries.FEATURES, Dragonous.MOD_ID);

  public static void register(IEventBus bus) {
    FEATURES.register("dragon_nest", DragonNests::new);
    FEATURES.register(bus);
  }

  private DragonNests() {
    super(NoneFeatureConfiguration.CODEC);
  }

  @Override
  public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
    WorldGenLevel level = context.level();
    if (!level.getLevel().dimension().equals(DRAGON_WILDS)
        || !level.getLevel().getServer().isSpawningAnimals()
        || !level.getLevel().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
      return false;
    }

    // Keep the entire family inside the chunk being decorated, including its collision boxes.
    ChunkPos chunk = new ChunkPos(context.origin());
    var hamlet =
        level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(HamletWorldgen.HAMLET_KEY);
    if (hamlet != null
        && !level.getChunk(chunk.x, chunk.z).getReferencesForStructure(hamlet).isEmpty())
      return false;
    RandomSource random = context.random();
    int x = chunk.getMinBlockX() + 6 + random.nextInt(4);
    int z = chunk.getMinBlockZ() + 6 + random.nextInt(4);
    BlockPos nest = surface(level, x, z);
    var species = DragonSpecies.values();
    var type = ModAnimals.type(species[random.nextInt(species.length)]);
    if (!canStandAt(level, type, nest)) return false;

    int familySize = 2 + random.nextInt(3);
    var residents = new ArrayList<BlockPos>(familySize);
    residents.add(nest);
    int firstDirection = random.nextInt(4);
    for (int i = 0; i < 4 && residents.size() < familySize; i++) {
      Direction direction = Direction.from2DDataValue(firstDirection + i);
      BlockPos nearby = nest.relative(direction, 3 + random.nextInt(2));
      BlockPos feet = surface(level, nearby.getX(), nearby.getZ());
      if (Math.abs(feet.getY() - nest.getY()) <= 3 && canStandAt(level, type, feet)) {
        residents.add(feet);
      }
    }
    if (residents.size() < 2) return false;

    boolean placed = false;
    for (BlockPos feet : residents) {
      DragonAnimal animal = type.create(level.getLevel());
      if (animal == null) continue;
      animal.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, random.nextFloat() * 360, 0);
      animal.setNest(nest);
      animal.setAppearance(DragonAppearance.forNest(level.getSeed(), nest, random));
      ForgeEventFactory.onFinalizeSpawn(
          animal,
          level,
          level.getCurrentDifficultyAt(feet),
          MobSpawnType.CHUNK_GENERATION,
          null,
          null);
      placed |= level.addFreshEntity(animal);
    }
    return placed;
  }

  private static BlockPos surface(WorldGenLevel level, int x, int z) {
    return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
  }

  private static boolean canStandAt(
      WorldGenLevel level, EntityType<DragonAnimal> type, BlockPos feet) {
    var floor = feet.below();
    var ground = level.getBlockState(floor);
    if (!ground.isValidSpawn(level, floor, type)
        || ground.is(BlockTags.LOGS)
        || !ground.getFluidState().isEmpty()) return false;
    var bounds = type.getAABB(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
    return level.noCollision(bounds) && !level.containsAnyLiquid(bounds);
  }
}
