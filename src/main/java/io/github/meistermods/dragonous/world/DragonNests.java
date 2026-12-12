package io.github.meistermods.dragonous.world;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.frontier.Frontier;
import io.github.meistermods.dragonous.nest.NestEggs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/** Populates a generated chunk once with a decorated nest and its family. */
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
    DragonNestPlacement.register(bus);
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

    ChunkPos chunk = new ChunkPos(context.origin());
    // A structure reference covers every chunk crossed by its pieces, even when its start is
    // elsewhere.
    if (level.getChunk(chunk.x, chunk.z).getAllReferences().entrySet().stream()
        .anyMatch(
            entry ->
                !entry.getValue().isEmpty()
                    && entry.getKey().step() == GenerationStep.Decoration.SURFACE_STRUCTURES))
      return false;
    RandomSource random = context.random();
    var region = Frontier.of(level.getBiome(chunk.getMiddleBlockPosition(80)));
    // Both ground and cliff layouts can flatten part of a landmark's central platform.
    if (region != null) {
      var cell = Frontier.at(level.getSeed(), chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
      if (Math.abs(chunk.getMiddleBlockX() - cell.x()) <= 16
          && Math.abs(chunk.getMiddleBlockZ() - cell.z()) <= 16) return false;
      var refuge = cell.roost();
      if (region == cell.region() && new ChunkPos(refuge).equals(chunk)) {
        var facing = cell.roostFacing();
        var layout =
            region.species == DragonSpecies.SKY_DRAGON
                ? DragonNestLayout.shelf(level, refuge, facing)
                : DragonNestLayout.ground(
                    level,
                    refuge,
                    region.species,
                    DragonBreath.forNest(level.getLevel(), refuge),
                    facing);
        return layout != null && populate(level, chunk, layout, region.species, random);
      }
    }
    var species =
        region != null && random.nextInt(4) != 0
            ? region.species
            : Util.getRandom(DragonSpecies.values(), random);
    var layout = DragonNestLayout.plan(level, chunk, species, random);
    return layout != null && populate(level, chunk, layout, species, random);
  }

  static boolean populate(
      WorldGenLevel level,
      ChunkPos chunk,
      DragonNestLayout layout,
      DragonSpecies species,
      RandomSource random) {
    if (!layout.canWrite(level, chunk)) return false;
    var type = ModAnimals.type(species);
    List<BlockPos> residents =
        findSpawns(level, chunk, layout, type, species, 2 + random.nextInt(3), random);
    if (residents.size() < 2) return false;
    layout.place(level);
    BlockPos nest = layout.center();
    if (!level.getBlockState(nest).canBeReplaced()) return false;
    DragonAnimal first = null, mate = null;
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
      if (first != null && mate == null) animal.setFemale(!first.isFemale());
      if (level.addFreshEntity(animal)) {
        if (first == null) first = animal;
        else if (mate == null) mate = animal;
      }
    }
    if (mate != null) NestEggs.placeInitial(level, nest, first, mate, random);
    return first != null;
  }

  private static List<BlockPos> findSpawns(
      WorldGenLevel level,
      ChunkPos chunk,
      DragonNestLayout layout,
      EntityType<DragonAnimal> type,
      DragonSpecies species,
      int count,
      RandomSource random) {
    var residents = new ArrayList<BlockPos>(count);
    boolean flying = species == DragonSpecies.SKY_DRAGON;
    int[][] positions = flying ? FLIGHT_POSITIONS : GROUND_POSITIONS;
    int first = random.nextInt(positions.length);
    for (int i = 0; i < positions.length && residents.size() < count; i++) {
      var offset = positions[(first + i) % positions.length];
      var column = layout.at(offset[0], offset[1]);
      // A full block of clearance also keeps a large dragon's collision checks within this chunk.
      int x = column.getX() - chunk.getMinBlockX();
      int z = column.getZ() - chunk.getMinBlockZ();
      if (x < 1 || x > 14 || z < 1 || z > 14) continue;
      var feet =
          flying ? column.above(2) : DragonNestLayout.surface(level, column.getX(), column.getZ());
      if (!flying
          && (Math.abs(feet.getY() - layout.center().getY()) > 3 || !canStandAt(level, type, feet)))
        continue;
      var bounds = type.getAABB(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
      if (level.noCollision(bounds) && !level.containsAnyLiquid(bounds)) residents.add(feet);
    }
    return residents;
  }

  private static final int[][] GROUND_POSITIONS = {
    {0, -5}, {5, -5}, {5, 0}, {5, 5}, {0, 5}, {-5, 5}, {-5, 0}, {-5, -5}
  };
  private static final int[][] FLIGHT_POSITIONS = {{0, 1}, {2, 2}, {-2, 2}, {0, 4}};

  private static boolean canStandAt(
      WorldGenLevel level, EntityType<DragonAnimal> type, BlockPos feet) {
    var floor = feet.below();
    var ground = level.getBlockState(floor);
    return ground.isValidSpawn(level, floor, type)
        && !ground.is(BlockTags.LOGS)
        && ground.getFluidState().isEmpty();
  }
}
