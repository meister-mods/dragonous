package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;
import static io.github.meistermods.dragonous.entity.DragonBondGameTests.use;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonCompanionGameTests {
  @GameTest(template = "nest_sites", batch = "companions", timeoutTicks = 480)
  public static void skyDragonFollowsAndFights(GameTestHelper test) {
    checkJourney(test, DragonSpecies.SKY_DRAGON);
  }

  @GameTest(template = "nest_sites", batch = "companions", timeoutTicks = 480)
  public static void wyvernFollowsAndFights(GameTestHelper test) {
    checkJourney(test, DragonSpecies.WYVERN);
  }

  private static void checkJourney(GameTestHelper test, DragonSpecies species) {
    var level = test.getLevel();
    int floor = level.getMaxBuildHeight() - 24 - test.absolutePos(BlockPos.ZERO).getY();
    for (int x = 0; x <= 30; x++) {
      for (int z = 2; z <= 12; z++) test.setBlock(x, floor, z, Blocks.STONE);
    }
    var dragon = test.spawn(ModAnimals.type(species), 4, floor + 1, 7);
    var leader = DragonReputationGameTests.player(level, "Guide" + species.ordinal());
    var visitor = DragonReputationGameTests.player(level, "Guest" + species.ordinal());
    var nest = dragon.blockPosition().offset(-64, 0, 0);
    dragon.setNest(nest);
    dragon.setGrowthStage(4);
    int threshold = dragon.getPersonality().ridingTrust();
    setTrust(dragon, visitor, 100);
    setTrust(dragon, leader, threshold - 1);
    use(leader, dragon, ItemStack.EMPTY);
    test.assertFalse(dragon.companion.assigned(), "Insufficient trust");
    setTrust(dragon, leader, threshold);
    dragon.setGrowthStage(3);
    use(leader, dragon, ItemStack.EMPTY);
    test.assertFalse(dragon.companion.assigned(), "Too young to accompany a player");
    dragon.setGrowthStage(4);
    use(leader, dragon, ItemStack.EMPTY);
    use(visitor, dragon, ItemStack.EMPTY);
    test.assertTrue(
        dragon.companion.follows(leader.getUUID()) && !leader.isPassenger(),
        "One trusted player cannot take another's companion");
    var destination = test.absolutePos(new BlockPos(23, floor + 1, 7));
    leader.setPos(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5);
    var foe = test.spawn(EntityType.HUSK, 24, floor + 1, 7);
    foe.setNoAi(true);
    var attacker = test.spawn(EntityType.HUSK, 23, floor + 1, 9);
    attacker.setNoAi(true);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.distanceToSqr(leader) < 5 * 5,
                    species
                        + " should navigate from "
                        + dragon.position()
                        + " to "
                        + leader.position()
                        + " (active="
                        + dragon.isAccompanying()
                        + ", assigned="
                        + dragon.companion.assigned()
                        + ", ticks="
                        + dragon.tickCount
                        + ", path="
                        + dragon.getNavigation().getPath()
                        + ", center="
                        + dragon.getRestrictCenter()
                        + ", leaderAlive="
                        + leader.isAlive()
                        + ")"))
        .thenExecute(
            () -> {
              test.assertTrue(
                  dragon.getNest().equals(nest) && dragon.getTarget() == null,
                  "The companion remembers home and waits for a fight");
              leader.attack(foe);
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.getLastHurtMob() == foe && foe.getHealth() < foe.getMaxHealth() - 1,
                    species + " landed its own melee hit on the player's opponent"))
        .thenExecute(() -> leader.setLastHurtByMob(attacker))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.getTarget() == attacker, "Defends its player from a new attacker"))
        .thenExecute(
            () -> {
              use(leader, dragon, ItemStack.EMPTY);
              test.assertTrue(
                  !dragon.companion.assigned() && dragon.getTarget() == null,
                  "The leader can dismiss during combat");
              dragon.aiStep();
              test.assertTrue(
                  dragon.getRestrictCenter().equals(nest), "Returns to its original nest");
              dragon.discard();
              foe.discard();
              attacker.discard();
              level.removePlayerImmediately(leader, Entity.RemovalReason.DISCARDED);
              level.removePlayerImmediately(visitor, Entity.RemovalReason.DISCARDED);
            })
        .thenSucceed();
  }

  @GameTest(template = "territory")
  public static void companionsRespectAlliesAndNeeds(GameTestHelper test) {
    var level = test.getLevel();
    var leader = DragonReputationGameTests.player(level, "HerdKeeper");
    var friend = DragonReputationGameTests.player(level, "DragonFriend");
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 7, 2, 4);
    var sibling = test.spawn(ModAnimals.type(DragonSpecies.SKY_DRAGON), 10, 2, 4);
    var pet = test.spawn(EntityType.WOLF, 8, 2, 4);
    try {
      friend.setPos(dragon.position());
      DragonReputation.get(level.getServer()).adjust(friend.getUUID(), 50);
      pet.setOwnerUUID(leader.getUUID());
      setTrust(dragon, leader, 100);
      setTrust(sibling, leader, 100);
      use(leader, sibling, ItemStack.EMPTY);
      use(leader, dragon, ItemStack.EMPTY);
      for (var ally : new LivingEntity[] {sibling, pet, dragon, friend}) {
        leader.tickCount++;
        leader.setLastHurtMob(ally);
        dragon.aiStep();
        test.assertTrue(
            dragon.getTarget() == null, "Companion ignores a protected target: " + ally);
      }
      dragon.setHunger(6);
      dragon.aiStep();
      test.assertFalse(dragon.companion.assigned(), "A hungry companion ends the trip");
      use(leader, dragon, ItemStack.EMPTY);
      test.assertFalse(dragon.companion.assigned(), "A hungry dragon also declines a new trip");
      dragon.setHunger(20);
      dragon.aiStep(); // A hungry dragon may have acquired nearby prey on the preceding tick.
      use(leader, dragon, ItemStack.EMPTY);
      test.assertTrue(dragon.companion.active(), "The rested companion rejoins");
      dragon.hurt(level.damageSources().playerAttack(leader), 1);
      test.assertFalse(dragon.companion.assigned(), "Harm by its leader ends the trip");
    } finally {
      dragon.discard();
      sibling.discard();
      pet.discard();
      level.removePlayerImmediately(friend, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(leader, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  private DragonCompanionGameTests() {}
}
