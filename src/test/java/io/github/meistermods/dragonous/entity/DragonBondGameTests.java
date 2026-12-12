package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.DragonBookMenu;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonBondGameTests {
  @GameTest(template = "territory")
  public static void careRewardsOnlyRealNeedsAndTheRightPlayer(GameTestHelper test) {
    var level = test.getLevel();
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 5, 2, 4);
    var other = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 10, 2, 4);
    var a = DragonReputationGameTests.player(level, "Feeder");
    var b = DragonReputationGameTests.player(level, "Healer");
    var rep = DragonReputation.get(level.getServer());
    var food = new ItemStack(Items.BEEF, 3);
    var healing = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.HEALING);
    try {
      use(a, dragon, food);
      use(b, dragon, healing);
      test.assertTrue(
          food.getCount() == 3
              && b.getMainHandItem() == healing
              && rep.score(a.getUUID()) == 0
              && rep.score(b.getUUID()) == 0,
          "No item or reward is spent on a full, healthy dragon");
      dragon.setHunger(8);
      use(a, dragon, food);
      use(a, dragon, food);
      test.assertTrue(
          food.getCount() == 2
              && dragon.getHunger() == 12
              && rep.score(a.getUUID()) == 2
              && dragon.trust(a.getUUID())
                  == 5 + dragon.getPersonality().value(DragonPersonality.Trait.GREED) / 20,
          "A second click cannot repeat the meal reward");
      dragon.setHealth(dragon.getMaxHealth() - 6);
      use(b, dragon, healing);
      test.assertTrue(
          dragon.getHealth() == dragon.getMaxHealth() - 2
              && b.getMainHandItem().is(Items.GLASS_BOTTLE)
              && dragon.trust(b.getUUID()) == 10
              && rep.score(b.getUUID()) == 2,
          "Another player can treat the wound during the feeder's cooldown");
      test.assertTrue(
          other.trust(a.getUUID()) == 0 && other.trust(b.getUUID()) == 0,
          "Nestmates do not inherit personal trust");
      use(a, dragon, new ItemStack(ModItems.DRAGON_BOOK.get()));
      use(b, dragon, new ItemStack(ModItems.DRAGON_BOOK.get()));
      var first = (DragonBookMenu) a.containerMenu;
      var second = (DragonBookMenu) b.containerMenu;
      test.assertTrue(
          first.trust() == dragon.trust(a.getUUID())
              && second.trust() == 10
              && first.fame() == 2
              && first.trait(DragonPersonality.Trait.COURAGE)
                  == dragon.getPersonality().value(DragonPersonality.Trait.COURAGE),
          "The field guide shows this reader's relationship and the inspected dragon's traits");
    } finally {
      dragon.discard();
      other.discard();
      level.removePlayerImmediately(a, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(b, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory")
  public static void trustUnlocksRidingFromStageFourAndCanBeLost(GameTestHelper test) {
    var level = test.getLevel();
    var stranger = DragonReputationGameTests.player(level, "Visitor");
    DragonReputation.get(level.getServer()).adjust(stranger.getUUID(), 100);
    try {
      for (var species : new DragonSpecies[] {DragonSpecies.DRAGON, DragonSpecies.DRAKE}) {
        var rider = DragonReputationGameTests.player(level, "Rider" + species.ordinal());
        var dragon = test.spawn(ModAnimals.type(species), 7, 2, 4);
        try {
          dragon.setGrowthStage(4);
          int threshold = dragon.getPersonality().ridingTrust();
          setTrust(dragon, rider, threshold - 1);
          use(rider, dragon, ItemStack.EMPTY);
          test.assertFalse(rider.isPassenger(), "Below the personal threshold");
          rider.setShiftKeyDown(true);
          use(rider, dragon, ItemStack.EMPTY);
          rider.setShiftKeyDown(false);
          test.assertTrue(
              dragon.trust(rider.getUUID()) >= threshold, "A real greeting crosses the threshold");
          dragon.setGrowthStage(3);
          use(rider, dragon, ItemStack.EMPTY);
          test.assertFalse(rider.isPassenger(), "Stage three refuses even a trusted rider");
          dragon.setGrowthStage(4);
          dragon.setHunger(4);
          use(rider, dragon, ItemStack.EMPTY);
          test.assertFalse(rider.isPassenger(), "Hungry dragons refuse at stage four");
          dragon.setHunger(20);
          use(stranger, dragon, ItemStack.EMPTY);
          test.assertFalse(
              stranger.isPassenger(), "High global fame does not unlock another player's mount");
          use(rider, dragon, ItemStack.EMPTY);
          dragon.aiStep();
          test.assertTrue(
              dragon.getControllingPassenger() == rider,
              "Stage four keeps its rider for " + species);
          dragon.setGrowthStage(5);
          dragon.aiStep();
          test.assertTrue(
              dragon.getControllingPassenger() == rider,
              "The rider stays seated through growth to stage five for " + species);
          for (int hits = 0; hits < 3 && rider.isPassenger(); hits++) {
            dragon.invulnerableTime = 0;
            dragon.hurt(rider.damageSources().playerAttack(rider), 3);
            dragon.aiStep();
          }
          test.assertTrue(
              !rider.isPassenger() && dragon.trust(rider.getUUID()) < threshold,
              "Repeated harm breaks even a loyal dragon's willingness to carry its rider");
        } finally {
          dragon.discard();
          level.removePlayerImmediately(rider, Entity.RemovalReason.DISCARDED);
        }
      }
    } finally {
      level.removePlayerImmediately(stranger, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory")
  public static void skyDragonsAndWyvernsRefuseRiders(GameTestHelper test) {
    var level = test.getLevel();
    var rider = DragonReputationGameTests.player(level, "Grounded");
    try {
      DragonReputation.get(level.getServer()).adjust(rider.getUUID(), 100);
      for (var species : new DragonSpecies[] {DragonSpecies.SKY_DRAGON, DragonSpecies.WYVERN}) {
        var dragon = test.spawn(ModAnimals.type(species), 7, 2, 4);
        setTrust(dragon, rider, 100);
        for (int stage : new int[] {4, 5}) {
          dragon.setGrowthStage(stage);
          use(rider, dragon, ItemStack.EMPTY);
          test.assertFalse(
              rider.isPassenger(), species + " refuses a fully trusted rider at stage " + stage);
        }
        test.assertFalse(rider.startRiding(dragon), "Ordinary mounting is blocked");
        test.assertTrue(
            rider.startRiding(dragon, true), "Restore a passenger as when loading a save");
        test.assertTrue(dragon.getControllingPassenger() == null, "A restored rider cannot steer");
        dragon.aiStep();
        test.assertFalse(rider.isPassenger(), "The server dismounts the restored passenger");
        dragon.discard();
      }
    } finally {
      level.removePlayerImmediately(rider, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "dragon_personal_trust", timeoutTicks = 140)
  public static void trustedObserverCanApproachUntilGloballyHostile(GameTestHelper test) {
    var level = test.getLevel();
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 10, 2, 4);
    dragon.setNest(dragon.blockPosition());
    dragon.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
    var observer = DragonReputationGameTests.player(level, "OldFriend");
    observer.setPos(dragon.getX() - 4, dragon.getY(), dragon.getZ());
    setTrust(dragon, observer, 50);
    test.onEachTick(
        () ->
            observer.lookAt(EntityAnchorArgument.Anchor.EYES, dragon.getBoundingBox().getCenter()));
    var rep = DragonReputation.get(observer.server);
    test.startSequence()
        .thenIdle(45)
        .thenExecute(
            () -> {
              test.assertTrue(
                  dragon.getTarget() == null,
                  "Personal trust prevents gaze aggression at neutral fame");
              dragon.setHunger(6);
            })
        .thenIdle(16)
        .thenExecute(
            () -> {
              test.assertTrue(
                  dragon.getTarget() == null, "Hungry dragon excludes its trusted observer");
              rep.adjust(observer.getUUID(), -30);
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.getTarget() == observer, "Global hostility overrides personal trust"))
        .thenExecute(
            () -> {
              use(observer, dragon, new ItemStack(Items.COD));
              test.assertTrue(
                  rep.score(observer.getUUID()) == -28 && dragon.getHunger() == 10,
                  "A hungry dragon accepts a peace offering");
              dragon.discard();
              level.removePlayerImmediately(observer, Entity.RemovalReason.DISCARDED);
            })
        .thenSucceed();
  }

  @GameTest(template = "territory")
  public static void loyaltyChangesWhatHappensAfterTheRiderStrikes(GameTestHelper test) {
    for (boolean steady : new boolean[] {true, false}) {
      var dragon = adultWithTemperament(test, steady);
      var rider = DragonReputationGameTests.player(test.getLevel(), "BondRider");
      try {
        int boardingTrust = dragon.getPersonality().ridingTrust();
        setTrust(dragon, rider, boardingTrust);
        use(rider, dragon, ItemStack.EMPTY);
        test.assertTrue(rider.getVehicle() == dragon, "The rider was admitted");
        dragon.hurt(dragon.damageSources().playerAttack(rider), 3);
        dragon.aiStep();
        test.assertTrue(dragon.trust(rider.getUUID()) < boardingTrust, "Both riders lost trust");
        test.assertTrue(
            (rider.getVehicle() == dragon) == steady,
            "Only the loyal mount carries on after this blow");
        if (steady) {
          test.assertTrue(
              dragon.getTarget() != rider, "The dragon does not attack a rider it has accepted");
          rider.stopRiding();
          test.assertTrue(
              dragon.trust(rider.getUUID()) < dragon.getPersonality().ridingTrust(),
              "A fresh ride still requires full boarding trust");
        } else {
          test.assertTrue(
              rider.hurtMarked && rider.getDeltaMovement().horizontalDistance() > 0.25,
              "The dismount gives the rider a synchronized sideways impulse");
        }
      } finally {
        dragon.discard();
        test.getLevel().removePlayerImmediately(rider, Entity.RemovalReason.DISCARDED);
      }
    }
    test.succeed();
  }

  @GameTest(template = "territory")
  public static void injuryHungerAndDangerDependOnTemperament(GameTestHelper test) {
    checkDistress(test, dragon -> dragon.setHunger(4), true);
    checkDistress(test, dragon -> dragon.setHealth(dragon.getMaxHealth() * 0.35F), true);
    checkDistress(
        test,
        dragon -> dragon.hurt(dragon.damageSources().genericKill(), dragon.getMaxHealth() * 0.41F),
        false);
    checkDistress(test, dragon -> dragon.setSecondsOnFire(4), true);
    checkDistress(test, dragon -> dragon.setTicksFrozen(dragon.getTicksRequiredToFreeze()), true);
    checkDistress(test, dragon -> dragon.setHunger(0), false);
    test.succeed();
  }

  private static void checkDistress(
      GameTestHelper test, Consumer<DragonAnimal> danger, boolean steadyStays) {
    for (boolean steady : new boolean[] {true, false}) {
      var dragon = adultWithTemperament(test, steady);
      var rider = DragonReputationGameTests.player(test.getLevel(), "BondObserver");
      try {
        setTrust(dragon, rider, 100);
        use(rider, dragon, ItemStack.EMPTY);
        test.assertTrue(rider.getVehicle() == dragon, "Healthy, fed dragon admitted the rider");
        danger.accept(dragon);
        dragon.aiStep();
        test.assertTrue(
            (rider.getVehicle() == dragon) == (steady && steadyStays),
            "Distress reaction at health "
                + dragon.getHealth()
                + " and hunger "
                + dragon.getHunger()
                + " for steady="
                + steady);
        test.assertTrue(
            dragon.trust(rider.getUUID()) == 100,
            "The rider was not blamed for an external threat");
      } finally {
        dragon.discard();
        test.getLevel().removePlayerImmediately(rider, Entity.RemovalReason.DISCARDED);
      }
    }
  }

  private static DragonAnimal adultWithTemperament(GameTestHelper test, boolean steady) {
    // Courage/greed/loyalty are
    // 87/1/95 for the steady dragon and 11/98/16 for the other.
    return adultWithTemperament(test, steady ? 60 : 243);
  }

  private static DragonAnimal adultWithTemperament(GameTestHelper test, long seed) {
    var dragon = ModAnimals.type(DragonSpecies.DRAKE).create(test.getLevel());
    long low = UUID.randomUUID().getLeastSignificantBits();
    dragon.setUUID(new UUID(seed ^ Long.rotateLeft(low, 17), low));
    var pos = test.absolutePos(new BlockPos(6, 2, 4));
    dragon.moveTo(Vec3.atBottomCenterOf(pos));
    dragon.setNest(pos);
    test.getLevel().addFreshEntity(dragon);
    return dragon;
  }

  @GameTest(template = "territory")
  public static void heavyHitCanStartleEvenTheBravestMountOnce(GameTestHelper test) {
    var dragon = adultWithTemperament(test, 130); // Courage 100.
    var rider = DragonReputationGameTests.player(test.getLevel(), "ImpactRider");
    try {
      var brave = dragon.getPersonality();
      var moderate = new DragonPersonality(new UUID(58, 0)); // Courage 50.
      test.assertTrue(
          brave.value(DragonPersonality.Trait.COURAGE) == 100
              && brave.impactBuckChance(.10F) == 0
              && brave.impactBuckChance(.40F) == 1
              && Math.abs(brave.impactBuckChance(.20F) - 1F / 3) < 0.00001F
              && Math.abs(moderate.impactBuckChance(.20F) - .625F) < 0.00001F,
          "Impact risk scales with the health actually lost and falls with courage");
      setTrust(dragon, rider, 100);
      DragonReputation.get(rider.server).adjust(rider.getUUID(), 100);
      dragon.setNoAi(true);
      use(rider, dragon, ItemStack.EMPTY);
      test.assertTrue(rider.getVehicle() == dragon, "Started at maximum trust and affinity");
      boolean bucked = false, stayed = false;
      var seeds = RandomSource.create(71034);
      for (int i = 0; i < 32 && !(bucked && stayed); i++) {
        dragon.setHealth(dragon.getMaxHealth());
        dragon.invulnerableTime = 0;
        if (!rider.isPassenger()) rider.startRiding(dragon, true);
        test.assertTrue(
            rider.getVehicle() == dragon, "Rider seated before the next independent hit");
        dragon.getRandom().setSeed(seeds.nextLong());
        float damage = dragon.getMaxHealth() * .20F;
        dragon.hurt(dragon.damageSources().genericKill(), damage);
        test.assertTrue(
            Math.abs(dragon.getMaxHealth() - dragon.getHealth() - damage) < .001F,
            "The hit removed 20% of max health");
        if (rider.isPassenger()) {
          stayed = true;
          for (int tick = 0; tick < 60; tick++) dragon.aiStep();
          test.assertTrue(
              rider.getVehicle() == dragon, "A resisted hit is not rolled again on later ticks");
        } else {
          bucked = true;
        }
      }
      test.assertTrue(
          bucked && stayed, "The same strong hit can be resisted or throw a highly trusted rider");
      test.assertTrue(
          dragon.trust(rider.getUUID()) == 100
              && DragonReputation.get(rider.server).score(rider.getUUID()) == 100,
          "Being startled by outside damage does not change the relationship");
    } finally {
      dragon.discard();
      test.getLevel().removePlayerImmediately(rider, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory")
  public static void nestedSmallHitsAreNotOneHeavyHit(GameTestHelper test) {
    var dragon =
        adultWithTemperament(test, 24); // Courage 0: a combined 16% would guarantee a throw.
    var rider = DragonReputationGameTests.player(test.getLevel(), "NestedRider");
    float damage = dragon.getMaxHealth() * .08F;
    var listener =
        new Object() {
          boolean triggered;

          @SubscribeEvent
          public void onHurt(LivingHurtEvent event) {
            if (event.getEntity() == dragon && !triggered) {
              triggered = true;
              dragon.invulnerableTime = 0;
              dragon.hurt(dragon.damageSources().genericKill(), damage);
            }
          }
        };
    MinecraftForge.EVENT_BUS.register(listener);
    try {
      setTrust(dragon, rider, 100);
      use(rider, dragon, ItemStack.EMPTY);
      dragon.hurt(dragon.damageSources().genericKill(), damage);
      test.assertTrue(
          listener.triggered
              && Math.abs(dragon.getMaxHealth() - dragon.getHealth() - 2 * damage) < .001F,
          "Both hits actually landed");
      test.assertTrue(rider.getVehicle() == dragon, "Neither 8% hit qualifies for an impact roll");
    } finally {
      MinecraftForge.EVENT_BUS.unregister(listener);
      dragon.discard();
      test.getLevel().removePlayerImmediately(rider, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  static void use(ServerPlayer player, DragonAnimal dragon, ItemStack item) {
    player.setPos(dragon.getX() + 1, dragon.getY(), dragon.getZ());
    player.setItemInHand(InteractionHand.MAIN_HAND, item);
    player.interactOn(dragon, InteractionHand.MAIN_HAND);
  }

  public static void setTrust(DragonAnimal dragon, ServerPlayer player, int value) {
    var tag = new CompoundTag();
    dragon.addAdditionalSaveData(tag);
    var entry = new CompoundTag();
    entry.putUUID("Player", player.getUUID());
    entry.putInt("Trust", value);
    var entries = tag.getList("Bonds", Tag.TAG_COMPOUND);
    entries.removeIf(
        existing -> ((CompoundTag) existing).getUUID("Player").equals(player.getUUID()));
    entries.add(entry);
    tag.put("Bonds", entries);
    dragon.readAdditionalSaveData(tag);
  }

  private DragonBondGameTests() {}
}
