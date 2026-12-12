package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.frontier.RegionalEcology;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.world.DragonNests;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonLifeGameTests {
  @GameTest(template = "territory", batch = "age")
  public static void protectedLivesAndCompetition(GameTestHelper test) {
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
