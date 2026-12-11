package io.github.meistermods.dragonous.world;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonPersonality;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.nest.NestClutch;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NestWorldgenGameTests {
  @GameTest(template = "nest_sites", batch = "nest_worldgen")
  public static void terrestrialNestsHaveDistinctStructures(GameTestHelper test) {
    var center = preparePlot(test);
    var level = test.getLevel();
    var chunk = new ChunkPos(center);
    var shapes = new HashSet<Set<BlockPos>>();
    for (var element : DragonBreath.values()) {
      var nest =
          DragonNestLayout.ground(level, center, DragonSpecies.DRAGON, element, Direction.EAST);
      test.assertTrue(
          nest != null && nest.canWrite(level, chunk), "Each breath fits on a dry plot");
      test.assertTrue(shapes.add(nest.blocks().keySet()), "Each element changes the footprint");
    }
    for (var species : new DragonSpecies[] {DragonSpecies.DRAKE, DragonSpecies.WYVERN}) {
      var nest = DragonNestLayout.ground(level, center, species, DragonBreath.FIRE, Direction.EAST);
      test.assertTrue(
          nest != null && shapes.add(nest.blocks().keySet()), "Each species has its own geometry");
    }
    var rng = RandomSource.create(103);
    var layout = DragonNestLayout.plan(level, chunk, DragonSpecies.DRAGON, rng);
    var breath = DragonBreath.forNest(level, layout.center());
    var expectedBed =
        switch (breath) {
          case FIRE -> Blocks.BLACKSTONE;
          case ICE -> Blocks.SNOW_BLOCK;
          case POISON -> Blocks.MOSS_BLOCK;
          case CURSE -> Blocks.SOUL_SOIL;
        };
    test.assertTrue(
        !layout.canWrite(level, new ChunkPos(chunk.x + 1, chunk.z)),
        "A different chunk cannot commit the plan");
    test.assertTrue(
        DragonNests.populate(level, chunk, layout, DragonSpecies.DRAGON, rng),
        "The planned natural nest generates with its family");
    test.assertTrue(
        level.getBlockState(layout.center().below()).is(expectedBed),
        "The nest's central bedding matches its owners' breath element");
    checkFamily(test, layout, DragonSpecies.DRAGON);
    level.setBlockAndUpdate(center.below(), Blocks.OAK_PLANKS.defaultBlockState());
    test.assertTrue(
        DragonNestLayout.ground(level, center, DragonSpecies.DRAKE, breath, Direction.EAST) == null,
        "Player building materials do not qualify as ground for a nest");
    clearPlot(test, center);
    test.succeed();
  }

  @GameTest(template = "nest_sites", batch = "nest_worldgen")
  public static void skyNestsHangOnRealCliffs(GameTestHelper test) {
    var center = preparePlot(test);
    var level = test.getLevel();
    var chunk = new ChunkPos(center);
    var rng = RandomSource.create(29);
    test.assertTrue(
        DragonNestLayout.plan(level, chunk, DragonSpecies.SKY_DRAGON, rng) == null,
        "A flat field cannot generate a sky dragon nest");
    // Raise a natural rock wall with an abrupt six-block drop along its southern edge.
    for (int x = 0; x < 16; x++) {
      for (int z = 0; z < 7; z++) {
        for (int y = 0; y < 6; y++) {
          var pos =
              new BlockPos(chunk.getMinBlockX() + x, center.getY() + y, chunk.getMinBlockZ() + z);
          level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        }
      }
    }
    var layout = DragonNestLayout.plan(level, chunk, DragonSpecies.SKY_DRAGON, rng);
    test.assertTrue(
        layout != null && layout.facing() == Direction.SOUTH,
        "The ledge opens away from the cliff face");
    test.assertTrue(
        DragonNests.populate(level, chunk, layout, DragonSpecies.SKY_DRAGON, rng),
        "A cliff can support a family and its clutch");
    for (int side = -1; side <= 1; side++)
      test.assertTrue(
          level.getBlockState(layout.at(side, -2).below()).is(Blocks.STONE),
          "The ledge remains attached to solid natural rock across its rear edge");
    test.assertTrue(
        level.getBlockState(layout.center().below()).is(Blocks.HAY_BLOCK)
            && level.isEmptyBlock(layout.center().below(2))
            && level.isEmptyBlock(layout.center().below(3)),
        "The egg bedding is suspended over open air");
    checkFamily(test, layout, DragonSpecies.SKY_DRAGON);
    clearPlot(test, center);
    test.succeed();
  }

  private static BlockPos preparePlot(GameTestHelper test) {
    var base = test.absolutePos(BlockPos.ZERO);
    var chunk = new ChunkPos(base.offset(15, 0, 15));
    // GameTest rooms can be far below the world's outdoor heightmap. Use a field above the
    // terrain so this exercises the same surface query as chunk decoration.
    var center =
        new BlockPos(
            chunk.getMinBlockX() + 8,
            test.getLevel().getMaxBuildHeight() - 18,
            chunk.getMinBlockZ() + 8);
    clearPlot(test, center);
    for (int x = 0; x < 16; x++)
      for (int z = 0; z < 16; z++) {
        var pos =
            new BlockPos(chunk.getMinBlockX() + x, center.getY() - 1, chunk.getMinBlockZ() + z);
        test.getLevel().setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
      }
    return center;
  }

  private static void clearPlot(GameTestHelper test, BlockPos center) {
    var chunk = new ChunkPos(center);
    for (var pos :
        BlockPos.betweenClosed(
            chunk.getMinBlockX(),
            center.getY() - 1,
            chunk.getMinBlockZ(),
            chunk.getMaxBlockX(),
            center.getY() + 8,
            chunk.getMaxBlockZ())) {
      if (!test.getLevel().isEmptyBlock(pos)) test.getLevel().removeBlock(pos, false);
    }
  }

  private static void checkFamily(
      GameTestHelper test, DragonNestLayout layout, DragonSpecies species) {
    var level = test.getLevel();
    var nest = layout.center();
    test.assertTrue(
        level.getBlockEntity(nest) instanceof NestClutch, "Eggs occupy the shared nest center");
    var residents =
        level.getEntitiesOfClass(
            DragonAnimal.class,
            new AABB(nest).inflate(10),
            dragon -> dragon.getNest().equals(nest) && dragon.getSpecies() == species);
    test.assertTrue(
        residents.size() >= 2 && residents.size() <= 4,
        "Two to four adults share the decorated nest");
    var eggs = level.getBlockEntity(nest).saveWithoutMetadata().getList("Eggs", Tag.TAG_COMPOUND);
    test.assertTrue(!eggs.isEmpty(), "World generation creates at least one egg");
    for (int i = 0; i < eggs.size(); i++) {
      var parents = eggs.getCompound(i).getCompound("Parents");
      for (String role : new String[] {"Mother", "Father"}) {
        var snapshot = parents.getCompound(role);
        test.assertTrue(
            residents.stream()
                .anyMatch(
                    adult ->
                        adult.getUUID().equals(snapshot.getUUID("Id"))
                            && adult.isFemale() == role.equals("Mother")
                            && adult.getPersonality().equals(DragonPersonality.read(snapshot))),
            "Each wild egg records this nest's actual " + role);
      }
    }
    for (var resident : residents) {
      test.assertTrue(
          level.noCollision(resident, resident.getBoundingBox()),
          "A resident starts clear of decorations");
      resident.discard();
    }
  }

  private NestWorldgenGameTests() {}
}
