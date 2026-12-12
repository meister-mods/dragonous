package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;
import static io.github.meistermods.dragonous.entity.DragonBondGameTests.use;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LegacyGameTests {
  @GameTest(template = "territory", batch = "legacy")
  public static void elderYearsAndAuraRespectFoodKinAndTrust(GameTestHelper test) {
    var level = test.getLevel();
    var keeper = DragonReputationGameTests.player(level, "HearthKeeper");
    var stranger = DragonReputationGameTests.player(level, "Visitor");
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 9, 2, 4);
    var relative = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 7, 2, 4);
    try {
      dragon.setNoAi(true);
      relative.setNoAi(true);
      var home = dragon.blockPosition();
      dragon.setNest(home);
      relative.setNest(home);
      keeper.setPos(Vec3.atBottomCenterOf(home.east(2)));
      stranger.setPos(Vec3.atBottomCenterOf(home.west(3)));
      setTrust(dragon, keeper, 75);
      for (int stage = 5; stage < 7; stage++) {
        float height = dragon.getBbHeight();
        float health = dragon.getMaxHealth();
        var tag = dragon.saveWithoutId(new CompoundTag());
        tag.putInt(
            "ElderTicks",
            (stage == 5 ? DragonLegacy.ANCIENT_TICKS : DragonLegacy.LEGENDARY_TICKS) - 1);
        tag.putInt("Hunger", 6);
        dragon.load(tag);
        dragon.aiStep();
        test.assertTrue(dragon.getGrowthStage() == stage, "Hunger pauses old age");
        dragon.setHunger(18);
        dragon.aiStep();
        dragon.load(dragon.saveWithoutId(new CompoundTag()));
        test.assertTrue(
            dragon.getGrowthStage() == stage + 1
                && dragon.getMaxHealth() > health
                && dragon.getBbHeight() > height,
            "Elder stage, dimensions and attributes survive saving");
        dragon.setNoAi(false);
        dragon.tickCount = 100 - Math.floorMod(dragon.getId(), 100);
        dragon.aiStep();
        dragon.setNoAi(true);
        test.assertTrue(
            relative.hasEffect(MobEffects.DAMAGE_RESISTANCE)
                && keeper.hasEffect(MobEffects.DAMAGE_RESISTANCE)
                && !stranger.hasEffect(MobEffects.DAMAGE_RESISTANCE),
            "Only family and trusted players benefit");
        test.assertTrue(
            keeper.hasEffect(MobEffects.REGENERATION) == (stage == 6),
            "Only a legend grants regeneration");
      }
    } finally {
      dragon.discard();
      relative.discard();
      level.removePlayerImmediately(keeper, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(stranger, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "legacy")
  public static void sealIsPersonalAndRitualConsumesExactlyOne(GameTestHelper test) {
    var level = test.getLevel();
    var keeper = DragonReputationGameTests.player(level, "ElderKeeper");
    var visitor = DragonReputationGameTests.player(level, "ElderVisitor");
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 9, 2, 4);
    try {
      dragon.setNoAi(true);
      dragon.setGrowthStage(DragonAnimal.LEGENDARY_STAGE);
      dragon.setHunger(18);
      var crystal = new ItemStack(ModItems.MANA_CRYSTAL.get(), 3);
      use(keeper, dragon, crystal);
      test.assertTrue(crystal.getCount() == 3, "An unknown player keeps the crystal");
      setTrust(dragon, keeper, 90);
      setTrust(dragon, visitor, 90);
      use(keeper, dragon, crystal);
      dragon.load(dragon.saveWithoutId(new CompoundTag()));
      use(keeper, dragon, crystal);
      use(visitor, dragon, new ItemStack(ModItems.MANA_CRYSTAL.get()));
      test.assertTrue(
          crystal.getCount() == 2
              && keeper.getInventory().countItem(ModItems.ELDER_SEAL.get()) == 2
              && visitor.getInventory().countItem(ModItems.ELDER_SEAL.get()) == 2,
          "One gift per keeper across saves");
      var seals =
          keeper.getInventory().items.stream()
              .filter(s -> s.is(ModItems.ELDER_SEAL.get()))
              .findFirst()
              .orElseThrow()
              .split(2);
      keeper.setItemInHand(InteractionHand.OFF_HAND, seals);
      var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
      keeper.setItemInHand(InteractionHand.MAIN_HAND, focus);
      BlockPos altar = dragon.blockPosition().east(3);
      level.setBlockAndUpdate(altar, ModItems.ELDER_RUNESTONE.get().defaultBlockState());
      var hit = new BlockHitResult(Vec3.atCenterOf(altar), Direction.WEST, altar, false);
      for (int i = 0; i < 2; i++)
        level.getBlockState(altar).use(level, keeper, InteractionHand.MAIN_HAND, hit);
      test.assertTrue(
          seals.getCount() == 1
              && focus.getItem().isFoil(focus)
              && focus.getTag().getInt("Charge") == 48,
          "Activating twice does not spend another seal");
      var area = dragon.getBoundingBox().inflate(1);
      var previous = level.getEntitiesOfClass(ItemEntity.class, area);
      boolean killed = dragon.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
      var loot = level.getEntitiesOfClass(ItemEntity.class, area, e -> !previous.contains(e));
      int drops =
          loot.stream()
              .map(ItemEntity::getItem)
              .filter(item -> item.is(ModItems.ELDER_SEAL.get()))
              .mapToInt(ItemStack::getCount)
              .sum();
      test.assertTrue(
          killed && dragon.isDeadOrDying() && drops == 2,
          "Expected two seals. Found "
              + drops
              + " at stage "
              + dragon.getGrowthStage()
              + ", health "
              + dragon.getHealth()
              + ", previous "
              + previous.size()
              + ", loot "
              + loot);
      loot.forEach(ItemEntity::discard);
    } finally {
      dragon.discard();
      level.removePlayerImmediately(keeper, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(visitor, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }
}
