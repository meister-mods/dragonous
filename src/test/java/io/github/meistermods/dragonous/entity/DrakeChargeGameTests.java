package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DrakeChargeGameTests {
  @GameTest(template = "empty", batch = "drake_charge")
  public static void drakeUsesAppropriateWoodenToolsAndBareHands(GameTestHelper test) {
    var level = test.getLevel();
    var pos = test.absolutePos(BlockPos.ZERO);
    test.assertTrue(
        Drake.breakChance(Blocks.STONE.defaultBlockState(), level, pos) == 10.0 / 23,
        "Stone takes 23 ticks with a wooden pickaxe");
    test.assertTrue(
        Drake.breakChance(Blocks.OAK_LOG.defaultBlockState(), level, pos) == 10.0 / 30,
        "Oak uses the wooden axe's 30-tick mining time");
    test.assertTrue(
        Drake.breakChance(Blocks.WHITE_WOOL.defaultBlockState(), level, pos) == 10.0 / 24,
        "Wool can be broken with bare hands without shears");
    for (var block : new Block[] {Blocks.DIRT, Blocks.SAND, Blocks.GRAVEL, Blocks.OAK_LEAVES}) {
      test.assertTrue(
          Drake.breakChance(block.defaultBlockState(), level, pos) == 0.85,
          "Soft obstacles can still withstand an impact: " + block);
    }
    for (var block : new Block[] {Blocks.IRON_ORE, Blocks.OBSIDIAN, Blocks.BEDROCK}) {
      test.assertTrue(
          Drake.breakChance(block.defaultBlockState(), level, pos) == 0,
          "Wooden pickaxes cannot harvest " + block);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 220)
  public static void drakeRetreatsBeforeItsNextImpact(GameTestHelper test) {
    ramWall(test, Blocks.STONE, Items.COBBLESTONE);
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 220)
  public static void drakeRamsAndDropsOakLogs(GameTestHelper test) {
    ramWall(test, Blocks.OAK_LOG, Items.OAK_LOG);
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 220)
  public static void drakeRamsAndDropsDirt(GameTestHelper test) {
    ramWall(test, Blocks.DIRT, Items.DIRT);
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 220)
  public static void drakeHarvestsSnowballsWithAShovel(GameTestHelper test) {
    ramWall(test, Blocks.SNOW_BLOCK, Items.SNOWBALL);
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 220)
  public static void aTorchInFrontOfASealedWallDoesNotTriggerAnImpact(GameTestHelper test) {
    var drake = buildArena(test, Blocks.STONE);
    test.setBlock(9, 2, 4, Blocks.TORCH);
    var wall = test.absolutePos(new BlockPos(10, 2, 4));
    var probe = new ChargeProbe(drake, wall);
    probe.allowed = true;
    MinecraftForge.EVENT_BUS.register(probe);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    test.getLevel().isEmptyBlock(wall), "The real stone obstacle was breached"))
        .thenExecute(
            () -> {
              MinecraftForge.EVENT_BUS.unregister(probe);
              test.assertBlockPresent(Blocks.TORCH, 9, 2, 4);
              drake.discard();
            })
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 180)
  public static void aWalkableStepAndGrassAreLeftInPlace(GameTestHelper test) {
    var drake = buildArena(test, Blocks.AIR);
    for (int z = 2; z <= 6; z++) test.setBlock(10, 2, z, Blocks.STONE);
    test.setBlock(9, 1, 4, Blocks.DIRT);
    test.setBlock(9, 2, 4, Blocks.GRASS);
    walkWithoutBreaking(
        test,
        drake,
        () -> {
          test.assertBlockPresent(Blocks.GRASS, 9, 2, 4);
          for (int z = 2; z <= 6; z++) test.assertBlockPresent(Blocks.STONE, 10, 2, z);
        });
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 180)
  public static void drakeLeavesItsOldWanderRouteToWalkAroundAPost(GameTestHelper test) {
    var drake = buildArena(test, Blocks.AIR);
    for (int y = 2; y <= 4; y++) test.setBlock(10, y, 4, Blocks.OAK_LOG);
    drake.setOnGround(true);
    var nav = drake.getNavigation();
    for (int x = 1; x <= 3; x++) for (int z = 2; z <= 5; z++) test.setBlock(x, 1, z, Blocks.STONE);
    var wander = test.absolutePos(new BlockPos(1, 2, 3));
    test.assertTrue(
        nav.moveTo(wander.getX() + .5, wander.getY(), wander.getZ() + .5, 1), "Start walking away");
    var previous = nav.getPath();
    var pursuit = nav.createPath(drake.getTarget(), 0);
    test.assertTrue(
        pursuit != null && pursuit.canReach() && previous != pursuit && previous == nav.getPath(),
        "Previewing a chase doesn't replace the active path");
    walkWithoutBreaking(
        test,
        drake,
        () -> {
          for (int y = 2; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 10, y, 4);
        });
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 180)
  public static void drakeWalksAroundAShortWall(GameTestHelper test) {
    var drake = buildArena(test, Blocks.AIR);
    for (int y = 2; y <= 4; y++) test.setBlock(10, y, 4, Blocks.OAK_LOG);
    walkWithoutBreaking(
        test,
        drake,
        () -> {
          for (int y = 2; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 10, y, 4);
        });
  }

  private static void walkWithoutBreaking(GameTestHelper test, Drake drake, Runnable check) {
    var probe = new ChargeProbe(drake, test.absolutePos(new BlockPos(10, 2, 4)));
    probe.allowed = true;
    MinecraftForge.EVENT_BUS.register(probe);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    drake.getX() > test.absolutePos(new BlockPos(11, 2, 4)).getX(),
                    "The drake reaches the far side by walking"))
        .thenExecute(
            () -> {
              MinecraftForge.EVENT_BUS.unregister(probe);
              test.assertTrue(
                  probe.impacts == 0, "A walkable obstacle never reaches the impact roll");
              check.run();
              drake.discard();
            })
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "drake_charge", rotationSteps = 1, timeoutTicks = 220)
  public static void aDiagonalBraceDoesNotReinforceThroughAir(GameTestHelper test) {
    var drake = buildArena(test, Blocks.AIR);
    test.setBlock(10, 2, 4, Blocks.STONE);
    test.setBlock(10, 3, 4, Blocks.STONE);
    test.setBlock(10, 4, 5, Blocks.OBSIDIAN);
    // These side posts leave one-block slits, too narrow for an adult Drake to bypass the face.
    for (int y = 2; y <= 4; y++) {
      test.setBlock(10, y, 2, Blocks.BEDROCK);
      test.setBlock(10, y, 6, Blocks.BEDROCK);
    }
    test.setBlock(11, 2, 4, Blocks.DIRT);
    var wall = test.absolutePos(new BlockPos(10, 2, 4));
    var probe = new ChargeProbe(drake, wall);
    probe.allowed = true;
    MinecraftForge.EVENT_BUS.register(probe);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    test.getLevel().isEmptyBlock(wall), "Connected stones can be breached"))
        .thenExecute(
            () -> {
              MinecraftForge.EVENT_BUS.unregister(probe);
              drake.discard();
              test.assertBlockPresent(Blocks.AIR, 10, 3, 4);
              test.assertBlockPresent(Blocks.OBSIDIAN, 10, 4, 5);
              test.assertBlockPresent(Blocks.DIRT, 11, 2, 4);
              test.assertTrue(
                  dropCount(test, wall, Items.COBBLESTONE) == 2,
                  "Exactly the two face-connected stones were removed");
            })
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 100)
  public static void mobGriefingDenialProtectsTheWall(GameTestHelper test) {
    var drake = buildArena(test, Blocks.STONE);
    var wall = test.absolutePos(new BlockPos(10, 2, 4));
    var probe = new ChargeProbe(drake, wall);
    MinecraftForge.EVENT_BUS.register(probe);
    test.startSequence()
        .thenWaitUntil(() -> test.assertTrue(probe.denials > 0, "The Drake checked mob griefing"))
        .thenIdle(30)
        .thenExecute(
            () -> {
              MinecraftForge.EVENT_BUS.unregister(probe);
              drake.discard();
              test.assertTrue(probe.impacts == 0, "A denied charge never reached its impact check");
              assertFace(test, wall, Blocks.STONE, Blocks.STONE);
              test.assertTrue(dropCount(test, wall, Items.COBBLESTONE) == 0, "No stone dropped");
            })
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 150)
  public static void obsidianCoreReinforcesEightStones(GameTestHelper test) {
    var wall = test.absolutePos(new BlockPos(10, 2, 4));
    var drake = buildArena(test, Blocks.STONE);
    test.setBlock(10, 3, 4, Blocks.OBSIDIAN);
    var probe = new ChargeProbe(drake, wall);
    probe.allowed = true;
    MinecraftForge.EVENT_BUS.register(probe);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    Math.abs(drake.getBoundingBox().maxX - wall.getX()) <= 0.07
                        && Math.abs(drake.getZ() - (wall.getZ() + 0.5)) < 0.5,
                    "The Drake reaches the center of the reinforced wall"))
        .thenIdle(60)
        .thenExecute(
            () -> {
              MinecraftForge.EVENT_BUS.unregister(probe);
              drake.discard();
              assertFace(test, wall, Blocks.STONE, Blocks.OBSIDIAN);
              test.assertTrue(
                  dropCount(test, wall, Items.COBBLESTONE) == 0,
                  "The reinforced wall shed no stone");
            })
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 150)
  public static void aProtectedCornerPreventsTheWholeBreach(GameTestHelper test) {
    var wall = test.absolutePos(new BlockPos(10, 2, 4));
    var drake = buildArena(test, Blocks.STONE);
    var probe = new ChargeProbe(drake, wall);
    probe.allowed = true;
    probe.vetoPos = wall.above(2).south();
    MinecraftForge.EVENT_BUS.register(probe);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(probe.vetoes > 0, "Forge is consulted for the corner of the face"))
        .thenExecute(
            () -> {
              MinecraftForge.EVENT_BUS.unregister(probe);
              drake.discard();
              assertFace(test, wall, Blocks.STONE, Blocks.STONE);
              test.assertTrue(
                  dropCount(test, wall, Items.COBBLESTONE) == 0, "Denied group produced no drops");
            })
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "drake_charge", timeoutTicks = 220)
  public static void hardBlockHoldsAMixedFaceTogether(GameTestHelper test) {
    var drake = buildArena(test, Blocks.DIRT);
    var wall = test.absolutePos(new BlockPos(10, 2, 4));
    test.setBlock(10, 3, 4, Blocks.FURNACE);
    var probe = new ChargeProbe(drake, wall);
    probe.allowed = true;
    MinecraftForge.EVENT_BUS.register(probe);
    test.startSequence()
        .thenWaitUntil(
            () -> test.assertTrue(probe.impacts > 0, "First impact reached the mixed face"))
        .thenExecute(
            () -> {
              // Seed 0 rolls 0.731. Eight dirt blocks and a furnace have harmonic probability
              // 0.612 and arithmetic probability 0.777.
              assertFace(test, wall, Blocks.DIRT, Blocks.FURNACE);
              test.assertTrue(
                  dropCount(test, wall, Items.DIRT) == 0, "The failed roll broke no dirt");
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    test.getLevel().isEmptyBlock(wall), "Second impact reaches the mixed face"))
        .thenExecute(
            () -> {
              MinecraftForge.EVENT_BUS.unregister(probe);
              drake.discard();
              test.assertTrue(probe.impacts == 2, "The mixed face fell on its second impact");
              assertFace(test, wall, Blocks.AIR, Blocks.AIR);
              test.assertTrue(
                  dropCount(test, wall, Items.FURNACE) == 1
                      && dropCount(test, wall, Items.DIRT) == 8,
                  "Every material yielded the drops for its own harvest tool");
            })
        .thenSucceed();
  }

  private static void assertFace(GameTestHelper test, BlockPos wall, Block material, Block core) {
    for (int up = 0; up < 3; up++) {
      for (int side = -1; side <= 1; side++) {
        var pos = wall.offset(0, up, side);
        var expected = up == 1 && side == 0 ? core : material;
        test.assertTrue(
            test.getLevel().getBlockState(pos).is(expected), "Expected " + expected + " at " + pos);
      }
    }
  }

  private static int dropCount(GameTestHelper test, BlockPos wall, Item item) {
    return test
        .getLevel()
        .getEntitiesOfClass(
            ItemEntity.class, new AABB(wall).inflate(2, 3, 2), drop -> drop.getItem().is(item))
        .stream()
        .mapToInt(drop -> drop.getItem().getCount())
        .sum();
  }

  private static Drake buildArena(GameTestHelper test, Block material) {
    test.killAllEntitiesOfClass(ItemEntity.class);
    test.killAllEntitiesOfClass(Drake.class);
    for (int x = 4; x <= 14; x++) {
      for (int z = 1; z <= 7; z++) {
        test.setBlock(x, 1, z, Blocks.STONE);
        for (int y = 2; y <= 4; y++) {
          Block block = Blocks.AIR;
          if (z == 1 || z == 7) block = Blocks.BEDROCK;
          else if (x == 10) block = material;
          test.setBlock(x, y, z, block);
        }
      }
    }
    var target = test.makeMockSurvivalPlayer();
    target.moveTo(test.absoluteVec(new Vec3(13.5, 2, 4.5)));
    var drake = (Drake) test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 7, 2, 4);
    drake.setNest(drake.blockPosition());
    drake.setTarget(target);
    return drake;
  }

  private static void ramWall(GameTestHelper test, Block material, Item drop) {
    var level = test.getLevel();
    var drake = buildArena(test, material);
    var wall = test.absolutePos(new BlockPos(10, 2, 4));
    if (material == Blocks.STONE) test.setBlock(11, 3, 4, Blocks.STONE);
    var probe = new ChargeProbe(drake, wall);
    probe.allowed = true;
    MinecraftForge.EVENT_BUS.register(probe);
    test.onEachTick(
        () -> {
          if (probe.impacts == 1)
            probe.maxRetreat =
                Math.max(probe.maxRetreat, drake.position().distanceTo(probe.firstImpact));
        });
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    probe.impacts > 0 && level.isEmptyBlock(wall),
                    "The drake ran into and broke " + material))
        .thenExecute(
            () -> {
              MinecraftForge.EVENT_BUS.unregister(probe);
              if (material == Blocks.STONE || material == Blocks.OAK_LOG) {
                test.assertTrue(
                    probe.impacts == 2 && probe.maxRetreat >= 1.6,
                    "The drake physically backed away after the first failed impact");
                assertFace(test, wall, Blocks.AIR, Blocks.AIR);
                int total = dropCount(test, wall, drop);
                test.assertTrue(
                    total == 9, "One successful strike should harvest 9 blocks, got " + total);
                test.assertTrue(
                    level.getBlockState(wall.north(2)).is(material)
                        && level.getBlockState(wall.south(2)).is(material)
                        && level.getBlockState(wall.below()).is(Blocks.STONE),
                    "The sides and floor outside the face are intact");
                if (material == Blocks.STONE) test.assertBlockPresent(Blocks.STONE, 11, 3, 4);
              }
              test.assertTrue(
                  !level
                      .getEntitiesOfClass(
                          ItemEntity.class,
                          new AABB(wall).inflate(2),
                          item -> item.getItem().is(drop))
                      .isEmpty(),
                  material + " dropped " + drop);
              drake.discard();
            })
        .thenSucceed();
  }

  public static class ChargeProbe {
    private final Drake drake;
    private final BlockPos wall;
    private int impacts;
    private boolean allowed;
    private int denials;
    private BlockPos vetoPos;
    private int vetoes;
    private Vec3 firstImpact = Vec3.ZERO;
    private double maxRetreat;

    private ChargeProbe(Drake drake, BlockPos wall) {
      this.drake = drake;
      this.wall = wall;
    }

    @SubscribeEvent
    public void griefing(EntityMobGriefingEvent event) {
      if (event.getEntity() != drake) return;
      if (!allowed) denials++;
      event.setResult(allowed ? Event.Result.ALLOW : Event.Result.DENY);
    }

    @SubscribeEvent
    public void impact(LivingDestroyBlockEvent event) {
      if (event.getEntity() != drake) return;
      if (event.getPos().equals(vetoPos)) {
        vetoes++;
        event.setCanceled(true);
      }
      if (!event.getPos().equals(wall)) return;
      impacts++;
      if (impacts == 1) firstImpact = drake.position();
      // Control only the impact roll, leaving movement, targeting and collision to the server.
      drake.getRandom().setSeed(impacts == 1 ? 0 : 4096);
    }
  }
}
