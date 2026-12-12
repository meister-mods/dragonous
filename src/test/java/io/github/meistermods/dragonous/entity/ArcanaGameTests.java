package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;
import static io.github.meistermods.dragonous.entity.DragonBondGameTests.use;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.DragonFocus;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ArcanaGameTests {
  @GameTest(template = "territory", batch = "arcana")
  public static void vetoedSpellsKeepTheirChargeAndCooldown(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "Warden");
    var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
    player.setItemInHand(InteractionHand.MAIN_HAND, focus);
    player.setPos(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(4, 2, 4))));
    var cow = test.spawn(EntityType.COW, 11, 2, 4);
    var guard =
        new Object() {
          @SubscribeEvent
          public void preventDamage(LivingAttackEvent event) {
            if (event.getEntity() == cow) event.setCanceled(true);
          }

          @SubscribeEvent
          public void preventWard(MobEffectEvent.Applicable event) {
            if (event.getEntity() == player) event.setResult(Event.Result.DENY);
          }
        };
    MinecraftForge.EVENT_BUS.register(guard);
    try {
      DragonFocus.awaken(focus);
      player.lookAt(EntityAnchorArgument.Anchor.EYES, cow.getBoundingBox().getCenter());
      boolean hit = cast(player, false);
      cow.discard();
      boolean paid = charge(focus) != 48 || player.getCooldowns().isOnCooldown(focus.getItem());
      player.getCooldowns().removeCooldown(focus.getItem());
      boolean ward = cast(player, false);
      test.assertTrue(
          !hit
              && !paid
              && !ward
              && charge(focus) == 48
              && !player.getCooldowns().isOnCooldown(focus.getItem()),
          "Rejected hit " + hit + ", ward " + ward + ", charge " + charge(focus));
    } finally {
      MinecraftForge.EVENT_BUS.unregister(guard);
      cow.discard();
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "arcana")
  public static void protectedWaterStaysLiquidWhenFrostIsDenied(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "IceWalker");
    var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
    player.setItemInHand(InteractionHand.MAIN_HAND, focus);
    player.setPos(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(4, 2, 4))));
    DragonFocus.awaken(focus);
    var water = test.absolutePos(new BlockPos(9, 2, 4));
    level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
    player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(water));
    var guard =
        new Object() {
          boolean denied;

          @SubscribeEvent
          public void preventIce(BlockEvent.EntityPlaceEvent event) {
            if (event.getEntity() == player && event.getPlacedBlock().is(Blocks.FROSTED_ICE)) {
              denied = true;
              event.setCanceled(true);
            }
          }
        };
    MinecraftForge.EVENT_BUS.register(guard);
    try {
      cast(player, true);
      boolean effect = cast(player, false);
      test.assertTrue(
          guard.denied
              && !effect
              && level.getBlockState(water).is(Blocks.WATER)
              && level.getFluidState(water).isSource()
              && charge(focus) == 48,
          "A denied ice placement must restore the water and charge");
    } finally {
      MinecraftForge.EVENT_BUS.unregister(guard);
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  private static boolean cast(ServerPlayer player, boolean sneak) {
    player.setShiftKeyDown(sneak);
    return player
        .getMainHandItem()
        .use(player.level(), player, InteractionHand.MAIN_HAND)
        .getResult()
        .consumesAction();
  }

  private static int charge(ItemStack focus) {
    return focus.getOrCreateTag().getInt("Charge");
  }

  @GameTest(template = "territory", batch = "arcana")
  public static void aFocusKeepsItsEnergyButChecksTheNewKeepersBond(GameTestHelper test) {
    var level = test.getLevel();
    var keeper = DragonReputationGameTests.player(level, "Resonant");
    var other = DragonReputationGameTests.player(level, "Guest");
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 8, 2, 4);
    dragon.setNoAi(true);
    try {
      var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
      use(keeper, dragon, focus);
      test.assertFalse(focus.hasTag(), "A stranger cannot attune");
      setTrust(dragon, keeper, 100);
      use(keeper, dragon, focus);
      test.assertTrue(
          focus.getTag().getUUID("Source").equals(dragon.getUUID()), "Specific source stored");
      keeper.tickCount = 40;
      focus.inventoryTick(level, keeper, 0, true);
      test.assertTrue(charge(focus) == 1, "Live resonance");
      keeper.setPos(dragon.position().add(13, 0, 0));
      keeper.tickCount = 80;
      focus.inventoryTick(level, keeper, 0, true);
      keeper.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      other.setItemInHand(InteractionHand.MAIN_HAND, focus);
      other.setPos(dragon.position().add(1, 0, 0));
      other.tickCount = 40;
      focus.inventoryTick(level, other, 0, true);
      test.assertTrue(charge(focus) == 1, "Distance and a different holder both stop resonance");
      var fuel = new ItemStack(ModItems.MANA_CRYSTAL.get(), 2);
      other.setItemInHand(InteractionHand.OFF_HAND, fuel);
      cast(other, true);
      test.assertTrue(charge(focus) == 13 && fuel.getCount() == 1, "Crystals add 12");
      var heart = new ItemStack(ModItems.HEART.get(), 2);
      other.setItemInHand(InteractionHand.OFF_HAND, heart);
      cast(other, true);
      cast(other, true);
      test.assertTrue(
          charge(focus) == 24 && heart.getCount() == 1, "Cap and full-charge fuel safety");
      test.assertTrue(
          DragonFocus.awaken(focus) && !DragonFocus.awaken(focus) && charge(focus) == 48,
          "One awakening");
      var reloaded = ItemStack.of(focus.save(new CompoundTag()));
      test.assertTrue(
          charge(reloaded) == 48 && reloaded.getItem().isFoil(reloaded), "Awakened focus reloads");
    } finally {
      dragon.discard();
      level.removePlayerImmediately(keeper, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(other, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "arcana")
  public static void fourSchoolsRespectAimWallsAndCooldown(GameTestHelper test) {
    var level = test.getLevel();
    var caster = DragonReputationGameTests.player(level, "Invoker");
    var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
    caster.setItemInHand(InteractionHand.MAIN_HAND, focus);
    caster.setPos(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(4, 2, 4))));
    try {
      test.assertFalse(cast(caster, false), "Empty focus does nothing");
      caster.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.HEART.get()));
      cast(caster, true);
      int energy = 24;
      for (var element : DragonBreath.values()) {
        var cow = test.spawn(EntityType.COW, 11, 2, 4);
        cow.setNoAi(true);
        caster.setHealth(10);
        caster.lookAt(EntityAnchorArgument.Anchor.EYES, cow.getBoundingBox().getCenter());
        test.assertTrue(
            cast(caster, false) && cow.getHealth() < cow.getMaxHealth(), "Direct magic " + element);
        boolean applied =
            switch (element) {
              case FIRE -> cow.isOnFire();
              case ICE -> cow.isFullyFrozen() && cow.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
              case POISON -> cow.hasEffect(MobEffects.POISON) && cow.hasEffect(MobEffects.WEAKNESS);
              case CURSE -> cow.hasEffect(MobEffects.BLINDNESS) && caster.getHealth() > 10;
            };
        test.assertTrue(
            applied && !cast(caster, false) && charge(focus) == (energy -= 3),
            "Effect and cooldown " + element);
        cow.discard();
        caster.getCooldowns().removeCooldown(focus.getItem());
        cast(caster, true);
      }
      var cow = test.spawn(EntityType.COW, 11, 2, 4);
      caster.lookAt(EntityAnchorArgument.Anchor.EYES, cow.getBoundingBox().getCenter());
      for (int y = 2; y < 5; y++) test.setBlock(8, y, 4, Blocks.STONE);
      test.assertTrue(
          cast(caster, false)
              && cow.getHealth() == cow.getMaxHealth()
              && caster.hasEffect(MobEffects.FIRE_RESISTANCE),
          "Wall clips the bolt and invokes a personal ward");
      cow.discard();
    } finally {
      level.removePlayerImmediately(caster, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "arcana")
  public static void directAndSplashMagicRespectTheServerAndBonds(GameTestHelper test) {
    var level = test.getLevel();
    var caster = DragonReputationGameTests.player(level, "Spellbinder");
    var visitor = DragonReputationGameTests.player(level, "Visitor");
    var server = level.getServer();
    boolean pvp = server.isPvpAllowed();
    var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
    DragonFocus.awaken(focus);
    focus.getOrCreateTag().putInt("School", DragonBreath.POISON.ordinal());
    caster.setItemInHand(InteractionHand.MAIN_HAND, focus);
    caster.setPos(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(4, 2, 4))));
    visitor.setPos(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(10, 2, 4))));
    var friend = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 10, 2, 6);
    friend.setNoAi(true);
    setTrust(friend, caster, 50);
    try {
      server.setPvpAllowed(false);
      caster.lookAt(EntityAnchorArgument.Anchor.EYES, visitor.getBoundingBox().getCenter());
      test.assertTrue(
          !cast(caster, false)
              && charge(focus) == 48
              && visitor.getHealth() == visitor.getMaxHealth(),
          "A disabled PvP hit spends no charge");
      visitor.setPos(friend.getX(), friend.getY(), friend.getZ() - 4);
      caster.lookAt(EntityAnchorArgument.Anchor.EYES, friend.getBoundingBox().getCenter());
      test.assertTrue(
          !cast(caster, false) && charge(focus) == 48, "Friendly dragon cannot be targeted");
      var cow = test.spawn(EntityType.COW, 10, 2, 4);
      caster.lookAt(EntityAnchorArgument.Anchor.EYES, cow.getBoundingBox().getCenter());
      test.assertTrue(
          cast(caster, false) && charge(focus) == 45 && cow.hasEffect(MobEffects.POISON),
          "One valid venom cast");
      for (var ally : java.util.List.<net.minecraft.world.entity.LivingEntity>of(friend, visitor))
        test.assertTrue(
            ally.getHealth() == ally.getMaxHealth()
                && !ally.hasEffect(MobEffects.POISON)
                && !ally.hasEffect(MobEffects.WEAKNESS),
            "No collateral damage or debuffs on protected targets");
      cow.discard();
    } finally {
      server.setPvpAllowed(pvp);
      friend.discard();
      level.removePlayerImmediately(visitor, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(caster, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "arcana")
  public static void utilityMagicConsumesExactlyOneIngredient(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "Alchemist");
    var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
    player.setItemInHand(InteractionHand.MAIN_HAND, focus);
    player.setPos(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(4, 2, 4))));
    try {
      player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.MANA_CRYSTAL.get()));
      cast(player, true);
      player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.RAW_COPPER, 2));
      cast(player, false);
      test.assertTrue(
          player.getOffhandItem().getCount() == 1
              && player.getInventory().countItem(Items.COPPER_INGOT) == 1,
          "Smelt one unprocessed metal with the server recipe");
      player.getCooldowns().removeCooldown(focus.getItem());
      cast(player, true);
      BlockPos water = test.absolutePos(new BlockPos(9, 2, 4));
      level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
      player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(water));
      test.assertTrue(
          cast(player, false) && level.getBlockState(water).is(Blocks.FROSTED_ICE),
          "Freeze open water");
      player.getCooldowns().removeCooldown(focus.getItem());
      cast(player, true);
      player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.GLASS_BOTTLE, 2));
      cast(player, false);
      test.assertTrue(
          player.getOffhandItem().getCount() == 1
              && player.getInventory().items.stream()
                  .anyMatch(i -> PotionUtils.getPotion(i) == Potions.POISON)
              && charge(focus) == 3,
          "Bottle one dose and deduct three charges per spell");
    } finally {
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }
}
