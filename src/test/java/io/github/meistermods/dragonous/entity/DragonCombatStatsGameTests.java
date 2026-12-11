package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonCombatStatsGameTests {
  @GameTest(template = "empty", batch = "dragon_growth")
  public static void fiveStagesAcrossFourSpecies(GameTestHelper test) {
    for (var species : DragonSpecies.values()) {
      var dragon = ModAnimals.type(species).create(test.getLevel());
      useReferenceScores(dragon);
      check(test, dragon.getHealth(), dragon.getMaxHealth(), "new adult starts at full health");
      double lastHealth = 0, lastMelee = 0, lastMagic = 0;
      for (int stage = 1; stage <= 5; stage++) {
        dragon.setGrowthStage(stage);
        double melee = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE);
        test.assertTrue(
            dragon.getMaxHealth() > lastHealth
                && melee > lastMelee
                && dragon.getMagicDamage() > lastMagic,
            species + " grows stronger at stage " + stage);
        lastHealth = dragon.getMaxHealth();
        lastMelee = melee;
        lastMagic = dragon.getMagicDamage();
      }
      dragon.setGrowthStage(3);
      var expected =
          switch (species) {
            case DRAGON -> new double[] {20, 0, 4, 3};
            case DRAKE -> new double[] {36, 10, 4, 3};
            case WYVERN -> new double[] {18, 0, 3.6, 2.7};
            case SKY_DRAGON -> new double[] {16, 0, 3.2, 2.4};
          };
      check(test, dragon.getMaxHealth(), expected[0], species + " stage 3 health");
      check(
          test,
          dragon.getAttributeValue(Attributes.ARMOR),
          expected[1],
          species + " stage 3 armor");
      check(
          test,
          dragon.getAttributeValue(Attributes.ATTACK_DAMAGE),
          expected[2],
          species + " stage 3 melee");
      check(test, dragon.getMagicDamage(), expected[3], species + " stage 3 magic");
    }
    test.succeed();
  }

  @GameTest(template = "empty", batch = "dragon_growth")
  public static void stageAndInjuriesSurviveReload(GameTestHelper test) {
    var type = ModAnimals.type(DragonSpecies.DRAGON);
    var dragon = type.create(test.getLevel());
    useReferenceScores(dragon);
    dragon.setGrowthStage(3);
    dragon.getAttribute(Attributes.MAX_HEALTH).setBaseValue(24);
    var charm =
        new AttributeModifier(
            UUID.randomUUID(), "Test charm", 4, AttributeModifier.Operation.ADDITION);
    dragon.getAttribute(Attributes.MAX_HEALTH).addPermanentModifier(charm);
    dragon.setHealth(14);
    dragon.setGrowthStage(5);
    check(test, dragon.getMaxHealth(), 49, "growth scales a modified base");
    check(test, dragon.getHealth(), 24.5, "changing stage preserves wounds");
    for (int pass = 0; pass < 2; pass++) {
      var data = dragon.saveWithoutId(new CompoundTag());
      dragon = type.create(test.getLevel());
      dragon.load(data);
      test.assertTrue(dragon.getGrowthStage() == 5, "growth stage persisted");
      check(test, dragon.getMaxHealth(), 49, "stage modifiers do not stack on reload");
      check(test, dragon.getHealth(), 24.5, "absolute hit points survive reload");
      test.assertTrue(
          dragon.getAttribute(Attributes.MAX_HEALTH).hasModifier(charm),
          "third-party modifier survives");
    }
    dragon.setGrowthStage(1);
    check(test, dragon.getMaxHealth(), 15.4, "stage decreases remove the old growth bonus");
    var hatchling = type.create(test.getLevel());
    hatchling.load(dragon.saveWithoutId(new CompoundTag()));
    check(test, hatchling.getHealth(), 7.7, "reload restores the young dragon's wounds");
    test.succeed();
  }

  @GameTest(template = "empty", batch = "dragon_growth")
  public static void youngDragonsMatureAfterOneThreeFiveAndSevenDays(GameTestHelper test) {
    int[] intervals = {24000, 72000, 120000, 168000};
    for (var species : DragonSpecies.values()) {
      var type = ModAnimals.type(species);
      var dragon = type.create(test.getLevel());
      dragon.setNoAi(true);
      dragon.setGrowthStage(1);
      dragon.setHealth(dragon.getMaxHealth() / 2);
      var traits = dragon.getCombatTraits();
      for (int stage = 1; stage <= intervals.length; stage++) {
        var data = dragon.saveWithoutId(new CompoundTag());
        data.putInt("StageTicks", intervals[stage - 1] - 2);
        dragon.load(data);
        dragon.aiStep();
        test.assertTrue(
            dragon.getGrowthStage() == stage, "Must wait the full interval at stage " + stage);
        data = dragon.saveWithoutId(new CompoundTag());
        test.assertTrue(
            data.getInt("StageTicks") == intervals[stage - 1] - 1, "Partial interval saved");
        dragon = type.create(test.getLevel());
        dragon.load(data);
        float previousMax = dragon.getMaxHealth();
        dragon.aiStep();
        test.assertTrue(
            dragon.getGrowthStage() == stage + 1
                && dragon.getMaxHealth() > previousMax
                && dragon.getCombatTraits().equals(traits),
            "Natural growth applies the next stage and retains inherited traits");
        check(
            test, dragon.getHealth() / dragon.getMaxHealth(), 0.5, "Natural growth retains wounds");
        test.assertTrue(
            dragon.saveWithoutId(new CompoundTag()).getInt("StageTicks") == 0,
            "New interval starts at zero");
      }
      dragon.aiStep();
      test.assertTrue(
          dragon.getGrowthStage() == 5
              && !dragon.saveWithoutId(new CompoundTag()).contains("StageTicks"),
          "Adult stops accumulating growth time");
    }
    test.succeed();
  }

  @GameTest(template = "empty", batch = "dragon_growth")
  public static void incomingDamageUsesItsResistance(GameTestHelper test) {
    var dragon = ModAnimals.type(DragonSpecies.DRAGON).create(test.getLevel());
    useReferenceScores(dragon);
    var attacker = ModAnimals.type(DragonSpecies.WYVERN).create(test.getLevel());
    var damage = test.getLevel().damageSources();
    dragon.setGrowthStage(1);
    check(
        test,
        dragon.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE),
        0,
        "young knockback resistance");
    check(test, takeHit(dragon, damage.magic(), 4), 4.6, "young dragon has a magic vulnerability");
    dragon.setGrowthStage(5);
    check(
        test,
        dragon.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE),
        0.16,
        "adult knockback resistance");
    check(test, takeHit(dragon, damage.magic(), 4), 3.2, "adult resists magic");
    dragon.setGrowthStage(3);
    setResistance(dragon, "physical_resistance", 0.1);
    setResistance(dragon, "magic_resistance", 0.2);
    setResistance(dragon, "fire_resistance", 0.3);
    setResistance(dragon, "frost_resistance", 0.4);
    check(test, takeHit(dragon, damage.mobAttack(attacker), 10), 9, "physical hit");
    check(
        test, takeHit(dragon, damage.indirectMagic(attacker, attacker), 10), 8, "attributed spell");
    check(test, takeHit(dragon, damage.onFire(), 10), 7, "burning");
    check(test, takeHit(dragon, damage.freeze(), 10), 6, "freezing");
    check(test, takeHit(dragon, damage.fall(), 10), 10, "a fall uses no elemental resistance");
    test.succeed();
  }

  private static void setResistance(DragonAnimal dragon, String name, double value) {
    var attribute =
        ForgeRegistries.ATTRIBUTES.getValue(
            ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, name));
    dragon.getAttribute(attribute).setBaseValue(value);
  }

  private static void useReferenceScores(DragonAnimal dragon) {
    int[] scores = new int[DragonCombatTraits.Trait.values().length];
    Arrays.fill(scores, 50);
    var tag = new CompoundTag();
    tag.putIntArray("CombatTraits", scores);
    dragon.setCombatTraits(DragonCombatTraits.read(tag, dragon.getUUID()));
  }

  @GameTest(template = "empty", batch = "dragon_growth")
  public static void combatVariationClustersAtBaselineAndPersistsWithGrowth(GameTestHelper test) {
    var random = RandomSource.create(9221);
    int middle = 0, low = 0, high = 0;
    for (int i = 0; i < 2048; i++) {
      var scores = DragonCombatTraits.founder(new UUID(random.nextLong(), random.nextLong()));
      double health = scores.adjustment(DragonCombatTraits.Trait.HEALTH, 1);
      test.assertTrue(Math.abs(health) <= 1, "Founder respects the score limits");
      if (Math.abs(health) <= .5) middle++;
      else if (health < 0) low++;
      else high++;
    }
    test.assertTrue(
        middle > 2 * (low + high) && low > 100 && high > 100,
        "Wild health clusters around the baseline with two tails");

    var type = ModAnimals.type(DragonSpecies.DRAKE);
    var dragon = type.create(test.getLevel());
    var tag = new CompoundTag();
    tag.putIntArray("CombatTraits", new int[] {100, 0, 75, 0, 100, 100, 0, 75, 25});
    dragon.setCombatTraits(DragonCombatTraits.read(tag, dragon.getUUID()));
    dragon.setGrowthStage(3);
    check(test, dragon.getMaxHealth(), 39.6, "Strong health at stage 3");
    check(
        test,
        dragon.getAttributeValue(Attributes.ATTACK_DAMAGE),
        3.6,
        "Weak melee despite strong health");
    check(test, dragon.getMagicDamage(), 3.15, "Independent magic");
    check(test, dragon.getAttributeValue(Attributes.ARMOR), 9, "Individual armor");
    check(
        test,
        dragon.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE),
        .32,
        "Individual knockback resistance");
    check(
        test,
        dragon.getAttributeValue(DragonCombatStats.PHYSICAL_RESISTANCE.get()),
        .17,
        "Physical resistance");
    check(
        test,
        dragon.getAttributeValue(DragonCombatStats.MAGIC_RESISTANCE.get()),
        .13,
        "Magic resistance");
    check(
        test,
        dragon.getAttributeValue(DragonCombatStats.FIRE_RESISTANCE.get()),
        .16,
        "Fire resistance");
    check(
        test,
        dragon.getAttributeValue(DragonCombatStats.FROST_RESISTANCE.get()),
        .14,
        "Frost resistance");
    dragon.setHealth(dragon.getMaxHealth() / 2);
    dragon.setGrowthStage(5);
    var loaded = type.create(test.getLevel());
    loaded.load(dragon.saveWithoutId(new CompoundTag()));
    check(test, loaded.getMaxHealth(), 69.3, "Growth retains the health advantage after reload");
    check(test, loaded.getHealth(), 34.65, "Reload preserves the actual wound");
    test.assertTrue(
        loaded.getCombatTraits().equals(dragon.getCombatTraits()),
        "Inherited scores survive reload");
    test.succeed();
  }

  private static float takeHit(DragonAnimal dragon, DamageSource source, float amount) {
    dragon.invulnerableTime = 0;
    dragon.setHealth(dragon.getMaxHealth());
    dragon.hurt(source, amount);
    return dragon.getMaxHealth() - dragon.getHealth();
  }

  private static void check(GameTestHelper test, double actual, double expected, String what) {
    test.assertTrue(
        Math.abs(actual - expected) < 0.001, what + ": expected " + expected + ", got " + actual);
  }

  private DragonCombatStatsGameTests() {}
}
