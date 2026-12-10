package io.github.meistermods.dragonous.reputation;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonHungerGameTests {
  @GameTest(batch = "dragon_food", template = "territory")
  public static void foodClockSexAndNaturalHealingSurviveReload(GameTestHelper test) {
    var full = drake(test, 12, 5);
    var fasting = drake(test, 18, 5);
    var empty = drake(test, 24, 5);
    for (var dragon : new DragonAnimal[] {full, fasting, empty}) {
      dragon.setNoAi(true);
      dragon.setHealth(10);
    }
    setDiet(full, 20, 0, 79, true);
    setDiet(fasting, 19, 1199, 79, false);
    setDiet(empty, 0, 1199, 79, true);
    test.startSequence()
        .thenIdle(5)
        .thenExecute(
            () -> {
              test.assertTrue(
                  full.isFemale() && !fasting.isFemale(), "Both saved sexes survive reload");
              test.assertTrue(
                  full.getHealth() == 11 && full.getHunger() == 20,
                  "A full dragon heals one point on its saved clock");
              test.assertTrue(
                  fasting.getHealth() == 10 && fasting.getHunger() == 18,
                  "Partial hunger does not regenerate and its saved food clock advances");
              test.assertTrue(
                  empty.getHealth() == 10 && empty.getHunger() == 0,
                  "An empty stomach never drains health");
              full.discard();
              fasting.discard();
              empty.discard();
            })
        .thenSucceed();
  }

  @GameTest(batch = "dragon_food", template = "territory", timeoutTicks = 220)
  public static void hungryHunterEatsOnlyEligiblePrey(GameTestHelper test) {
    var hunter = drake(test, 12, 4);
    var sibling = drake(test, 15, 1);
    var closeInAge = drake(test, 18, 3);
    var prey = drake(test, 24, 2);
    var chicken = test.spawnWithNoFreeWill(EntityType.CHICKEN, 42, 2, 5);
    sibling.setNest(hunter.getNest());
    sibling.setNoAi(true);
    closeInAge.setNoAi(true);
    prey.setNoAi(true);
    prey.setHealth(1);
    setDiet(hunter, 6, 0, 0, false);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    hunter.getTarget() == prey,
                    "Only the outside nest's two-stage-younger dragon is eligible"))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    !prey.isAlive() && hunter.getHunger() == 20,
                    "The hunter actually kills the prey and eats"))
        .thenExecute(
            () -> {
              test.assertTrue(
                  sibling.getHealth() == sibling.getMaxHealth()
                      && closeInAge.getHealth() == closeInAge.getMaxHealth(),
                  "Nearby ineligible dragons were not bitten");
              chicken.moveTo(prey.position());
            })
        .thenIdle(20)
        .thenExecute(
            () -> {
              test.assertTrue(
                  chicken.isAlive()
                      && hunter.getTarget() == null
                      && hunter.getRestrictRadius() == 24,
                  "After a meal the hunter ignores a nearby chicken and uses its ordinary range");
              hunter.discard();
              sibling.discard();
              closeInAge.discard();
              chicken.discard();
            })
        .thenSucceed();
  }

  @GameTest(batch = "dragon_food", template = "territory", timeoutTicks = 260)
  public static void hungerExpandsTheHuntAndProtectsTrustedPlayers(GameTestHelper test) {
    var level = test.getLevel();
    var hunter = drake(test, 32, 5);
    hunter.setNest(test.absolutePos(new BlockPos(4, 2, 4)));
    hunter.setNoAi(true);
    var friend = DragonReputationGameTests.player(level, "TrustedMeal");
    var neutral = DragonReputationGameTests.player(level, "NeutralMeal");
    friend.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(32, 2, 7))));
    neutral.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(50, 2, 4))));
    friend.setXRot(-90);
    neutral.setXRot(-90);
    DragonReputation.get(level.getServer()).adjust(friend.getUUID(), 50);
    DragonAffinityBehaviorTests.isolateArena(test);
    test.startSequence()
        .thenIdle(65)
        .thenExecute(
            () -> {
              neutral.setHealth(1);
              setDiet(hunter, 6, 0, 0, false);
              hunter.setNoAi(false);
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    hunter.getTarget() == neutral && hunter.getRestrictRadius() == 48,
                    "Hungry dragons detect a neutral survival player beyond the usual territory"))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    neutral.isDeadOrDying() && hunter.getHunger() == 20,
                    "A confirmed player kill feeds the hunting dragon"))
        .thenExecute(
            () -> {
              test.assertTrue(
                  friend.getHealth() == friend.getMaxHealth(),
                  "The closer trusted player was spared");
              hunter.discard();
              level.removePlayerImmediately(friend, Entity.RemovalReason.DISCARDED);
              level.removePlayerImmediately(neutral, Entity.RemovalReason.DISCARDED);
            })
        .thenSucceed();
  }

  private static DragonAnimal drake(GameTestHelper test, int x, int stage) {
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), x, 2, 5);
    dragon.setNest(dragon.blockPosition());
    dragon.setGrowthStage(stage);
    return dragon;
  }

  private static void setDiet(
      DragonAnimal dragon, int food, int foodTicks, int healTicks, boolean female) {
    var saved = dragon.saveWithoutId(new CompoundTag());
    saved.putInt("Hunger", food);
    saved.putInt("FoodTicks", foodTicks);
    saved.putInt("NaturalHealTicks", healTicks);
    saved.putBoolean("Female", female);
    dragon.load(saved);
  }

  private DragonHungerGameTests() {}
}
