package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HybridFlightGameTests {
  @GameTest(template = "nest_sites", batch = "hybrid_flight", timeoutTicks = 650)
  public static void dragonFliesAndLands(GameTestHelper test) {
    checkPatrol(test, DragonSpecies.DRAGON);
  }

  @GameTest(template = "nest_sites", batch = "hybrid_flight", timeoutTicks = 650)
  public static void wyvernFliesAndLands(GameTestHelper test) {
    checkPatrol(test, DragonSpecies.WYVERN);
  }

  private static void checkPatrol(GameTestHelper test, DragonSpecies species) {
    // GameTest structures are placed near bedrock, often inside an aquifer. Use clear open sky.
    int floorY = test.getLevel().getMaxBuildHeight() - 24 - test.absolutePos(BlockPos.ZERO).getY();
    for (int x = 0; x < 32; x++) {
      for (int z = 0; z < 32; z++) test.setBlock(x, floorY, z, Blocks.STONE);
    }
    var dragon = (WingedDragon) test.spawn(ModAnimals.type(species), 16, floorY + 1, 16);
    var home = dragon.blockPosition();
    var touchdown = new Vec3[1];
    dragon.setNest(home);
    var tag = dragon.saveWithoutId(new CompoundTag());
    tag.putInt("GroundedTicks", 15);
    dragon.load(tag);
    test.assertTrue(dragon.getNavigation() instanceof GroundPathNavigation, "Starts walking");
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.inFlight()
                        && dragon.flightBlend(1) >= .99F
                        && dragon.getY() > home.getY() + 2
                        && dragon.getNavigation() instanceof FlyingPathNavigation,
                    "An idle dragon takes off and gains altitude with flying navigation"))
        .thenExecute(
            () -> {
              var saved = dragon.saveWithoutId(new CompoundTag());
              var copy = (WingedDragon) ModAnimals.type(species).create(test.getLevel());
              copy.load(saved);
              test.assertTrue(
                  copy.inFlight()
                      && copy.isNoGravity()
                      && copy.getNavigation() instanceof FlyingPathNavigation,
                  "An airborne save restores flight");
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    !dragon.inFlight()
                        && dragon.flightBlend(1) <= .01F
                        && dragon.onGround()
                        && dragon.getNavigation() instanceof GroundPathNavigation
                        && !dragon.isNoGravity(),
                    "The patrol lands and restores walking"))
        .thenExecute(
            () -> {
              test.assertTrue(
                  home.closerToCenterThan(dragon.position(), 25), "Landed inside its nesting area");
              touchdown[0] = dragon.position();
              double goalX = dragon.getX() + (dragon.getX() < home.getX() ? 4 : -4);
              test.assertTrue(
                  dragon.getNavigation().moveTo(goalX, dragon.getY(), dragon.getZ(), 1),
                  "A ground route is available after landing");
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.onGround()
                        && !dragon.inFlight()
                        && dragon.position().subtract(touchdown[0]).horizontalDistanceSqr() > 1.5,
                    "The dragon actually walks after landing"))
        .thenExecute(
            () -> {
              dragon.discard();
              for (int x = 0; x < 32; x++) {
                for (int z = 0; z < 32; z++) test.setBlock(x, floorY, z, Blocks.AIR);
              }
            })
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "hybrid_combat", timeoutTicks = 420)
  public static void aWyvernFliesToElevatedPrey(GameTestHelper test) {
    var dragon = (WingedDragon) test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 12, 2, 4);
    dragon.setNest(dragon.blockPosition());
    dragon.setHunger(4);
    var chicken = test.spawnWithNoFreeWill(EntityType.CHICKEN, 21, 8, 4);
    chicken.setNoGravity(true);
    chicken.setHealth(1);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.inFlight() && dragon.getTarget() == chicken && !dragon.onGround(),
                    "A hungry wyvern takes flight to reach airborne prey"))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    chicken.isDeadOrDying() && dragon.getHunger() == DragonAnimal.MAX_HUNGER,
                    "It reaches the airborne prey and feeds"))
        .thenExecute(dragon::discard)
        .thenSucceed();
  }

  private HybridFlightGameTests() {}
}
