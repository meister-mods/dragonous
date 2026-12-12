package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.frontier.Frontier;
import io.github.meistermods.dragonous.frontier.RegionalEcology;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.world.DragonNests;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonLifeGameTests {
  @GameTest(template = "territory", batch = "homing", timeoutTicks = 420)
  public static void anEmptyStomachDoesNotCancelTheReturnTrip(GameTestHelper test) {
    for (int x = 3; x <= 53; x++) for (int z = 2; z <= 6; z++) test.setBlock(x, 1, z, Blocks.STONE);
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 50, 2, 4);
    var home = dragon.blockPosition().west(44);
    dragon.setNest(home);
    dragon.setHunger(0);
    dragon.setNoAi(false);
    dragon.getRandom().setSeed(126540L);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    home.closerToCenterThan(dragon.position(), 24),
                    "Finish coming home after an unsuccessful hunt"))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.getRestrictRadius() == DragonHunger.ROAM_RADIUS,
                    "Resume hunting after returning home"))
        .thenExecute(dragon::discard)
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "kin", timeoutTicks = 300)
  public static void anAdultForagesOnlyAfterExhaustingItsFood(GameTestHelper test) {
    var w = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    var home = Frontier.BONE_WASTES.nearest(w.getSeed(), new BlockPos(-17825, 80, 19891)).roost();
    w.getChunkAt(home);
    var adult = ModAnimals.type(DragonSpecies.DRAKE).create(w);
    adult.moveTo(home.getX() + .5, home.getY(), home.getZ() + .5);
    adult.setGrowthStage(DragonAnimal.ADULT_STAGE);
    adult.setNest(home);
    adult.setHunger(0);
    w.addFreshEntity(adult);
    var region = RegionalEcology.get(w).region(w, home);
    try {
      int start = region.forage();
      adult.life.consider(w, adult);
      test.assertTrue(
          adult.getHunger() == 5 && adult.hungryForHunt() && region.forage() == start - 1,
          "An idle wild adult can forage without losing interest in prey");
      adult.life.consider(w, adult);
      test.assertTrue(region.forage() == start - 1, "No second serving while still digesting");
      adult.setHunger(0);
      adult.imprint(java.util.UUID.randomUUID());
      adult.life.consider(w, adult);
      test.assertTrue(
          adult.getHunger() == 0 && region.forage() == start - 1,
          "Cared-for adults rely on hunting and feeding");
    } finally {
      adult.discard();
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "kin")
  public static void movingDoesNotTurnCloseFamilyIntoPrey(GameTestHelper test) {
    var level = test.getLevel();
    var mother = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 4, 2, 4);
    var child = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 10, 2, 4);
    try {
      child.setGrowthStage(2);
      child.setNest(child.blockPosition());
      mother.setGrowthStage(5);
      mother.setNest(mother.blockPosition().west(36));
      mother.setHunger(0);
      var diet = new DragonHunger(mother);
      var rep = DragonReputation.get(level.getServer());
      mother.tickCount = Math.floorMod(1 - mother.getId(), 10);
      mother.setTarget(child);
      test.assertTrue(
          diet.pursuePrey(level, rep),
          "Unrelated animals in different nests remain potential prey");
      var origin = new CompoundTag();
      origin.putUUID("Mother", mother.getUUID());
      origin.putString("Dimension", level.dimension().location().toString());
      origin.putLong("Pos", child.getNest().asLong());
      var saved = new CompoundTag();
      saved.put("BirthFamily", origin);
      child.family().load(saved);
      test.assertFalse(
          diet.pursuePrey(level, rep) || diet.isHunting(child),
          "A parent must not hunt their own child after moving");
      origin.putUUID("Mother", java.util.UUID.randomUUID());
      mother.family().load(saved);
      child.family().load(saved);
      mother.setTarget(child);
      test.assertFalse(diet.pursuePrey(level, rep), "Siblings can live in different nests");
    } finally {
      mother.discard();
      child.discard();
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "kin", timeoutTicks = 300)
  public static void youngForageOnlyAtAProductiveWildHome(GameTestHelper test) {
    var w = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    var home = Frontier.CRYSTAL_RIFT.nearest(w.getSeed(), new BlockPos(9152, 80, -7936)).roost();
    w.getChunkAt(home);
    var pup = ModAnimals.type(DragonSpecies.DRAKE).create(w);
    pup.moveTo(home.getX() + .5, home.getY(), home.getZ() + .5);
    pup.setGrowthStage(2);
    pup.setNest(home);
    pup.setHunger(0);
    w.addFreshEntity(pup);
    var region = RegionalEcology.get(w).region(w, home);
    try {
      int start = region.forage();
      pup.life.consider(w, pup);
      test.assertTrue(
          pup.getHunger() == 4 && pup.hungryForHunt() && region.forage() == start - 1,
          "A hungry juvenile can grow slowly on the local reserve and still hunt");
      pup.life.consider(w, pup);
      test.assertTrue(region.forage() == start - 1, "A recently fed juvenile cannot draw twice");
      pup.setPos(pup.position().add(36, 0, 0));
      pup.setHunger(0);
      pup.life.consider(w, pup);
      test.assertTrue(region.forage() == start - 1, "Foraging is local to the nest");
      pup.setPos(pup.position().subtract(36, 0, 0));
      pup.setHunger(0);
      pup.imprint(java.util.UUID.randomUUID());
      pup.life.consider(w, pup);
      test.assertTrue(
          pup.getHunger() == 0 && region.forage() == start - 1,
          "Keeper feeding and growth rules remain intact");
    } finally {
      pup.discard();
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "age")
  public static void protectedLivesAndCompetition(GameTestHelper test) {
    // An arena near the edge of the active area may expose blocks a few ticks
    // before the server indexes its entities. Dispersal searches that index.
    test.startSequence()
        .thenWaitUntil(
            () -> {
              for (int x : new int[] {8, 15, 24, 55})
                test.assertTrue(
                    test.getLevel()
                        .isPositionEntityTicking(test.absolutePos(new BlockPos(x, 2, 4))),
                    "Wait for the migration arena to tick");
            })
        .thenExecute(() -> testDispersal(test));
  }

  private static void testDispersal(GameTestHelper test) {
    var w = test.getLevel();
    var p = DragonReputationGameTests.player(w, "OldFriend");
    var wild = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 8, 2, 4);
    var raised = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 12, 2, 4);
    try {
      var age = new CompoundTag();
      age.putInt("LifeTicks", 250 * DragonLife.DAY);
      for (var d : new DragonAnimal[] {raised, wild}) {
        d.setNoAi(false);
        d.life.load(age);
      }
      setTrust(raised, p, 1);
      raised.life.consider(w, raised);
      wild.life.consider(w, wild);
      test.assertTrue(
          raised.isAlive() && !wild.isAlive(), "Only simulated wild elders can die of age");
      var saved = new CompoundTag();
      raised.life.save(saved);
      test.assertTrue(saved.getBoolean("ProtectedLife"), "Protected flag persists");
      var rival = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 15, 2, 4);
      var younger = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 24, 2, 4);
      var partner = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 55, 2, 4);
      younger.setGrowthStage(5);
      younger.setHealth(younger.getMaxHealth());
      younger.setFemale(false);
      rival.setGrowthStage(7);
      partner.setGrowthStage(5);
      partner.setFemale(true);
      for (var d : new DragonAnimal[] {younger, rival, partner}) {
        d.setNoAi(false);
        d.setNest(d.blockPosition());
      }
      partner.setNest(younger.getNest().east(34));
      test.assertTrue(
          w.getEntity(partner.getUUID()) == partner,
          "The potential mate is tracked by this server");
      age.putInt("LifeTicks", 2 * DragonLife.DAY);
      age.putInt("MatureTicks", DragonLife.DAY);
      younger.life.load(age);
      var start = younger.position();
      younger.life.consider(w, younger);
      test.assertTrue(
          younger.getNest().equals(partner.getNest()) && younger.position().equals(start),
          "Displaced adult selects a new family without teleport");
      test.succeed();
    } finally {
      w.removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
    }
  }

  @GameTest(template = "territory", batch = "age")
  public static void releaseRequiresAnAccompanyingPartner(GameTestHelper test) {
    var world = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    var keeper = DragonReputationGameTests.player(world, "Rewilder");
    var dragon = ModAnimals.type(DragonSpecies.DRAKE).create(world);
    var p = new BlockPos(-15, 240, 9);
    world.getChunkAt(p);
    keeper.setPos(p.getX(), p.getY(), p.getZ());
    dragon.setPos(keeper.position().add(1, 0, 0));
    dragon.setGrowthStage(5);
    dragon.setHealth(dragon.getMaxHealth());
    dragon.setNest(p.north(16));
    world.addFreshEntity(dragon);
    try {
      setTrust(dragon, keeper, 100);
      test.assertFalse(dragon.releaseAt(keeper, p), "No control over a free animal");
      test.assertTrue(
          dragon.giveOrder(keeper, DragonOrder.FOLLOW) && dragon.releaseAt(keeper, p),
          "Release following animal");
      test.assertTrue(
          !dragon.isAccompanying()
              && dragon.getNest().equals(p)
              && RegionalEcology.get(world).region(world, p).total() >= 1,
          "New home in regional census");
      test.succeed();
    } finally {
      dragon.discard();
      world.removePlayerImmediately(keeper, Entity.RemovalReason.DISCARDED);
    }
  }
}
