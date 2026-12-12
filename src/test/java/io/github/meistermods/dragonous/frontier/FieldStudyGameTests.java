package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FieldStudyGameTests {
  private static void leave(ServerPlayer player) {
    player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
  }

  private static boolean track(
      FieldStudy study, ServerPlayer player, DragonAnimal d, BlockPos start, int speed, long time) {
    boolean noted = false;
    for (int i = 0; i <= 8; i++) {
      d.setPos(Vec3.atBottomCenterOf(start).add(0, 0, i * .2 * speed));
      player.lookAt(EntityAnchorArgument.Anchor.EYES, d.getBoundingBox().getCenter());
      noted |= study.sample(player, time + i * 5);
    }
    return noted;
  }

  @GameTest(template = "territory", batch = "expedition")
  public static void trackingWildMovementRequiresSightAndPaysOnce(GameTestHelper test) {
    var world = test.getLevel();
    var player = DragonReputationGameTests.player(world, "Watcher");
    var study = new FieldStudy();
    var origin = test.absolutePos(new BlockPos(1, 1, 4)).atY(220);
    world.getChunkAt(origin.east(24));
    player.setPos(Vec3.atBottomCenterOf(origin));
    player.setShiftKeyDown(true);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ATLAS.get()));
    try {
      test.assertTrue(study.visit(player) == 0, "Start with no payment");
      for (var species : DragonSpecies.values()) {
        var d = ModAnimals.type(species).create(world);
        d.setPos(Vec3.atBottomCenterOf(origin.east(24)));
        d.setGrowthStage(5);
        d.setNest(origin.east(24));
        test.assertTrue(world.addFreshEntity(d), "Wild subject");
        try {
          long base = 400L * species.ordinal();
          test.assertFalse(track(study, player, d, origin.east(24), 0, base), "Wait for movement");
          test.assertFalse(
              track(study, player, d, origin.east(12), 1, base + 60),
              "Do not approach too closely");
          for (int i = 0; i < 4; i++)
            for (int j = -1; j < 3; j++)
              world.setBlockAndUpdate(origin.offset(10, i, j), Blocks.STONE.defaultBlockState());
          try {
            test.assertFalse(
                track(study, player, d, origin.east(24), 1, base + 120),
                "No observation through a wall");
          } finally {
            for (int i = 0; i < 4; i++)
              for (int j = -1; j < 3; j++)
                world.setBlockAndUpdate(origin.offset(10, i, j), Blocks.AIR.defaultBlockState());
          }
          test.assertTrue(
              track(study, player, d, origin.east(24), 1, base + 180), "Observe " + species);
          var saved = study.save();
          study = new FieldStudy();
          study.read(saved);
          test.assertFalse(
              track(study, player, d, origin.east(24), 1, base + 240), "One entry per species");
        } finally {
          d.discard();
        }
      }
      test.assertTrue(study.visit(player) == 4, "Submit observations");
      var copy = new FieldStudy();
      copy.read(study.save());
      test.assertTrue(
          copy.visit(player) == 0
              && player.getInventory().countItem(ModItems.DRAGON_BOOK.get()) == 1
              && player.getInventory().countItem(Items.EMERALD) == 8
              && DragonReputation.get(player.server).score(player.getUUID()) == 8,
          "No duplicate book, affinity or emeralds on a repeat visit");
      test.succeed();
    } finally {
      leave(player);
    }
  }

  private static void forge(ServerPlayer p, BlockPos stone) {
    var hit = new BlockHitResult(Vec3.atCenterOf(stone), Direction.UP, stone, false);
    FrontierWeather.forge(
        new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, stone, hit));
  }

  @GameTest(template = "territory", batch = "expedition", timeoutTicks = 300)
  public static void naturalForgeChecksLocationAndEachPlayersCooldown(GameTestHelper test) {
    var w = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    var a = DragonReputationGameTests.player(w, "Smith");
    var b = DragonReputationGameTests.player(w, "Visitor");
    var site = Frontier.EMBER_BASIN.nearest(w.getSeed(), BlockPos.ZERO).center();
    w.getChunkAt(site);
    try {
      for (var p : List.of(a, b)) {
        p.setPos(Vec3.atBottomCenterOf(site));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RAW_GOLD, 3));
        forge(p, site.offset(2, 3, 2));
        test.assertTrue(p.getMainHandItem().getCount() == 3, "Pillars are not the forge");
        forge(p, site.below());
        forge(p, site.below());
        test.assertTrue(
            p.getMainHandItem().getCount() == 2
                && p.getInventory().countItem(Items.GOLD_INGOT) == 1,
            "One ingot each");
      }
      test.succeed();
    } finally {
      leave(a);
      leave(b);
    }
  }

  @GameTest(template = "territory", batch = "expedition")
  public static void fenWaterRespectsBoatsAndCurseWards(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "Ferryman");
    var boat = EntityType.BOAT.create(level);
    var pool = test.absolutePos(new BlockPos(3, 1, 4)).atY(200);
    level.setBlockAndUpdate(pool, Blocks.WATER.defaultBlockState());
    try {
      player.setPos(Vec3.atBottomCenterOf(pool));
      player.baseTick();
      FrontierWeather.expose(player, Frontier.FORGOTTEN_FEN);
      test.assertTrue(player.hasEffect(MobEffects.POISON), "Swimming is hazardous");
      player.removeEffect(MobEffects.POISON);
      var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
      focus.getOrCreateTag().putInt("School", DragonBreath.CURSE.ordinal());
      focus.getOrCreateTag().putInt("Charge", 1);
      player.setItemInHand(InteractionHand.MAIN_HAND, focus);
      player.tickCount = 200;
      FrontierWeather.expose(player, Frontier.FORGOTTEN_FEN);
      test.assertTrue(
          !player.hasEffect(MobEffects.POISON) && focus.getTag().getInt("Charge") == 0,
          "Spend one charge");
      player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      boat.setPos(player.position());
      level.addFreshEntity(boat);
      test.assertTrue(player.startRiding(boat, true), "Board boat");
      FrontierWeather.expose(player, Frontier.FORGOTTEN_FEN);
      test.assertFalse(player.hasEffect(MobEffects.POISON), "Safe crossing");
      test.succeed();
    } finally {
      boat.discard();
      leave(player);
      level.setBlockAndUpdate(pool, Blocks.AIR.defaultBlockState());
    }
  }
}
