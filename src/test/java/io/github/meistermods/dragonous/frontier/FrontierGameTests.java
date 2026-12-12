package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.nest.NestClutch;
import io.github.meistermods.dragonous.world.DragonNests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FrontierGameTests {
  @GameTest(template = "territory", batch = "frontier")
  public static void wildMealsAreLimitedByActualRegionalFood(GameTestHelper test) {
    var level = test.getLevel();
    var home = new BlockPos(-94134, 85, 212554);
    var census = new RegionalEcology();
    var region = census.region(level, home);
    int original = region.forage();
    for (int remaining = original; remaining >= 60; remaining--) {
      if (remaining < 70) {
        test.assertFalse(
            census.takeWildMeal(level, home, 5), "Adults leave ten shares for hatchlings");
      }
      test.assertTrue(
          census.takeWildMeal(level, home, remaining >= 70 ? 5 : 1)
              && region.forage() == remaining - 1,
          "Only one share is spent per wild meal");
    }
    var reopened = RegionalEcology.load(census.save(new net.minecraft.nbt.CompoundTag()));
    test.assertFalse(reopened.takeWildMeal(level, home, 1), "Reloading cannot refill the reserve");
    reopened.update(Chronicle.day(level) + 1);
    test.assertFalse(reopened.takeWildMeal(level, home, 7), "Elders cannot bypass the reserve");
    test.assertTrue(
        reopened.takeWildMeal(level, home, 1) && reopened.region(level, home).forage() == 66,
        "One day of regeneration less one ration");
    test.assertFalse(level.hasChunkAt(home), "Food bookkeeping cannot wake remote nests");
    test.succeed();
  }

  @GameTest(template = "territory", batch = "frontier", timeoutTicks = 600)
  public static void sevenLandmarksWithNaturalBiomes(GameTestHelper test) {
    var server = test.getLevel().getServer();
    var wilds = server.getLevel(DragonNests.DRAGON_WILDS);
    var generator = wilds.getChunkSource().getGenerator();
    var sampler = wilds.getChunkSource().randomState().sampler();
    var overworld = server.overworld().getChunkSource().getGenerator().getBiomeSource();
    for (var f : Frontier.values()) {
      test.assertTrue(
          overworld.possibleBiomes().stream().noneMatch(b -> b.is(f.key())), "Only in Wilds");
      var c = f.nearest(wilds.getSeed(), BlockPos.ZERO);
      var p = c.center();
      var biome =
          generator
              .getBiomeSource()
              .getNoiseBiome(
                  QuartPos.fromBlock(p.getX()),
                  QuartPos.fromBlock(p.getY()),
                  QuartPos.fromBlock(p.getZ()),
                  sampler);
      test.assertTrue(biome.is(f.key()), "Sampler at " + p + " gives " + f);
      test.assertTrue(wilds.getBiome(p).is(f.key()), "Saved biome " + f);
      test.assertTrue(
          wilds.getBlockState(p.below()).is(Blocks.CHISELED_STONE_BRICKS),
          "Waystone " + f + " at " + p + " got " + wilds.getBlockState(p.below()));
      test.assertTrue(
          wilds.getBlockState(p).getCollisionShape(wilds, p).isEmpty(), "Walkable centre " + f);
      if (f.breath != null)
        test.assertTrue(DragonBreath.forNest(wilds, p) == f.breath, "Climate matches nest");
      if (f == Frontier.SKY_ISLES)
        test.assertTrue(wilds.isEmptyBlock(p.below(43)), "Open air beneath island");
      if (f == Frontier.CRYSTAL_RIFT)
        test.assertTrue(wilds.getBlockState(p.east(36).above(19)).isSolid(), "High canyon wall");
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "habitat", timeoutTicks = 600)
  public static void eachRegionSupportsANaturalNestingPair(GameTestHelper test) {
    var w = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    var spawn = w.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING);
    boolean before = spawn.get();
    try {
      spawn.set(true, w.getServer());
      for (var region : Frontier.values()) {
        var cell = region.nearest(w.getSeed(), new BlockPos(-214200, 64, 94100));
        var nest = cell.roost();
        test.assertTrue(w.getBiome(nest).is(region.key()), "Native habitat for " + region);
        test.assertTrue(
            w.getBlockEntity(nest) instanceof NestClutch,
            region
                + " natural clutch missing at "
                + nest
                + ", found "
                + w.getBlockState(nest)
                + " on "
                + w.getBlockState(nest.below()));
      }
      test.succeed();
    } finally {
      spawn.set(before, w.getServer());
    }
  }

  @GameTest(template = "territory", batch = "frontier")
  public static void atlasFindsEachRegionWithoutLoading(GameTestHelper test) {
    var w = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    for (long seed : new long[] {0, 1, Long.MIN_VALUE, Long.MAX_VALUE, w.getSeed()})
      for (int g = -12; g <= 12; g++) {
        BlockPos origin = new BlockPos(g * 729, 70, -790000 + g * 355);
        for (var region : Frontier.values()) {
          var cell = region.nearest(seed, origin);
          var center = cell.center();
          var roost = cell.roost();
          test.assertTrue(
              cell.weight(roost.getX(), roost.getZ()) == 1
                  && !center.closerThan(roost, 50)
                  && (roost.getX() & 15) == 8
                  && (roost.getZ() & 15) == 8,
              "Sheltered home clear of the landmark and chunk edges");
          test.assertTrue(
              Frontier.at(seed, center.getX(), center.getZ()).region() == region
                  && origin.closerThan(center, 1280),
              "Unreachable region");
          test.assertTrue(!w.hasChunkAt(center), "No exploration tickets");
        }
      }
    test.succeed();
  }
}
