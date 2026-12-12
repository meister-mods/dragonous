package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonBreathGameTests {
  @GameTest(batch = "dragon_breath", template = "territory")
  public static void commandHornUsesRidersAimAndDragonResources(GameTestHelper test) {
    var w = test.getLevel();
    var rider = DragonReputationGameTests.player(w, "Navigator");
    var other = DragonReputationGameTests.player(w, "Witness");
    try {
      // A previous failed run can leave a second target at the same coordinates.
      test.killAllEntitiesOfClass(Zombie.class);
      var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 6, 2, 4);
      dragon.setNoAi(true);
      dragon.setGrowthStage(4);
      dragon.setHealth(dragon.getMaxHealth());
      dragon.setHunger(20);
      dragon.setNest(dragon.blockPosition());
      DragonBondGameTests.setTrust(dragon, rider, 100);
      rider.setPos(dragon.position());
      test.assertTrue(rider.startRiding(dragon, true), "Rider");
      dragon.positionRider(rider);
      var horn =
          new ItemStack(
              ForgeRegistries.ITEMS.getValue(ResourceLocation.parse("dragonous:command_horn")));
      var hand = InteractionHand.MAIN_HAND;
      rider.setItemInHand(hand, horn);
      var target = test.spawn(EntityType.ZOMBIE, 14, 2, 4);
      target.setNoAi(true);
      other.setPos(dragon.position().add(4, 0, 0));
      rider.lookAt(EntityAnchorArgument.Anchor.EYES, other.getBoundingBox().getCenter());
      horn.use(w, rider, hand);
      test.assertTrue(
          other.getHealth() == other.getMaxHealth() && dragon.getHunger() == 20,
          "No player targets");
      other.setPos(dragon.position().add(3, 0, 3));
      rider.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
      for (int i = 2; i <= 6; i++) test.setBlock(10, i, 4, Blocks.STONE);
      horn.use(w, rider, hand);
      test.assertTrue(
          dragon.getHunger() == 20 && target.getHealth() == target.getMaxHealth(),
          "No casting through walls");
      for (int i = 2; i <= 6; i++) test.setBlock(10, i, 4, Blocks.AIR);
      horn.use(w, rider, hand);
      var damage = target.getLastDamageSource();
      test.assertTrue(
          damage != null
              && damage.is(DamageTypes.INDIRECT_MAGIC)
              && damage.getEntity() == rider
              && damage.getDirectEntity() == dragon,
          "Aimed breath credited to rider. Cast="
              + damage
              + " from "
              + rider.getEyePosition()
              + " at "
              + target.getBoundingBox().getCenter()
              + " via "
              + rider.getLookAngle()
              + " food "
              + dragon.getHunger()
              + " health "
              + target.getHealth()
              + " passenger "
              + dragon.getControllingPassenger());
      test.assertTrue(
          dragon.getHunger() == 18
              && dragon.getTarget() == null
              && dragon.nextBreath == w.getGameTime() + 160,
          "One cast shares wild cooldown and costs two food");
      var saved = new CompoundTag();
      dragon.addAdditionalSaveData(saved);
      dragon.readAdditionalSaveData(saved);
      rider.getCooldowns().removeCooldown(horn.getItem());
      horn.use(w, rider, hand);
      test.assertTrue(
          dragon.getHunger() == 18 && dragon.nextBreath > w.getGameTime(),
          "Dragon cooldown survives a reload and swapping horns");
      target.discard();
      dragon.discard();
      test.succeed();
    } finally {
      w.removePlayerImmediately(rider, Entity.RemovalReason.DISCARDED);
      w.removePlayerImmediately(other, Entity.RemovalReason.DISCARDED);
    }
  }

  @GameTest(batch = "dragon_breath", template = "territory")
  public static void eachElementDealsMagicAndItsOwnEffect(GameTestHelper test) {
    var level = test.getLevel();
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 10, 2, 4);
    dragon.setNoAi(true);
    var bystander = test.spawn(EntityType.COW, 16, 2, 5);
    test.setBlock(16, 1, 4, Blocks.OAK_PLANKS);
    for (var element : DragonBreath.values()) {
      var target = test.spawn(EntityType.COW, 16, 2, 4);
      target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
      target.setHealth(100);
      dragon.setTarget(target);
      element.release(level, dragon, target);
      var damage = target.getLastDamageSource();
      test.assertTrue(
          damage != null && damage.is(DamageTypes.INDIRECT_MAGIC) && damage.getEntity() == dragon,
          "Each direct hit is attributed magic from this dragon: " + element);
      test.assertTrue(
          Math.abs(100 - target.getHealth() - dragon.getMagicDamage()) < 0.001,
          "Direct damage follows the dragon's magic attribute: " + element);
      switch (element) {
        case FIRE -> {
          test.assertTrue(
              target.getRemainingFireTicks() == 60,
              "Fire ignites the living target for three seconds");
          test.assertTrue(
              !bystander.isOnFire() && bystander.getHealth() == bystander.getMaxHealth(),
              "A bystander remains unharmed");
          test.assertBlockPresent(Blocks.OAK_PLANKS, 16, 1, 4);
          test.assertBlockPresent(Blocks.AIR, 16, 2, 4);
        }
        case ICE -> {
          test.assertTrue(
              target.isFullyFrozen() && target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
              "Ice freezes the target away from powder snow");
          var reloaded = EntityType.COW.create(level);
          reloaded.load(target.saveWithoutId(new CompoundTag()));
          test.assertTrue(
              reloaded.getTicksFrozen() == target.getTicksFrozen()
                  && reloaded.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
              "Frozen state and slowdown survive entity reload");
        }
        case POISON ->
            test.assertTrue(
                target.hasEffect(MobEffects.POISON)
                    && target.getEffect(MobEffects.POISON).getAmplifier() == 0,
                "Poison is level I");
        case CURSE -> {
          var reloaded = EntityType.COW.create(level);
          reloaded.load(target.saveWithoutId(new CompoundTag()));
          test.assertTrue(
              reloaded.hasEffect(MobEffects.BLINDNESS)
                  && reloaded.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
              "Curse blindness and slowdown survive entity reload");
        }
      }
      target.discard();
    }
    dragon.setTarget(bystander);
    test.setBlock(13, 2, 4, Blocks.OAK_PLANKS);
    test.setBlock(13, 3, 4, Blocks.OAK_PLANKS);
    test.setBlock(13, 4, 4, Blocks.OAK_PLANKS);
    test.setBlock(13, 2, 5, Blocks.OAK_PLANKS);
    test.setBlock(13, 3, 5, Blocks.OAK_PLANKS);
    test.setBlock(13, 4, 5, Blocks.OAK_PLANKS);
    DragonBreath.FIRE.release(level, dragon, bystander);
    test.assertTrue(
        !bystander.isOnFire() && bystander.getHealth() == bystander.getMaxHealth(),
        "A wooden wall stops fire breath");
    test.assertBlockPresent(Blocks.OAK_PLANKS, 13, 3, 4);
    test.assertBlockPresent(Blocks.AIR, 13, 5, 4);
    bystander.discard();
    dragon.discard();
    test.succeed();
  }

  @GameTest(batch = "dragon_breath", template = "territory")
  public static void nestsKeepTheirElementAcrossReload(GameTestHelper test) {
    var level = test.getLevel();
    var first = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 10, 2, 4);
    var second = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 12, 2, 4);
    var nest = test.absolutePos(new BlockPos(9, 2, 4));
    first.setNest(nest);
    second.setNest(nest);
    var restored = ModAnimals.type(DragonSpecies.DRAGON).create(level);
    restored.load(second.saveWithoutId(new CompoundTag()));
    test.assertTrue(
        nest.equals(restored.getNest())
            && DragonBreath.forNest(level, first.getNest())
                == DragonBreath.forNest(level, restored.getNest()),
        "Saved nestmates share the same element");
    var elements = java.util.EnumSet.noneOf(DragonBreath.class);
    for (int x = 0; x < 96; x++)
      elements.add(DragonBreath.forNest(level, nest.offset(x, 0, 3 * x)));
    test.assertTrue(elements.size() == 4, "Different nests can produce all four elements");
    first.discard();
    second.discard();
    test.succeed();
  }

  private DragonBreathGameTests() {}
}
