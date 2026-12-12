package io.github.meistermods.dragonous.reputation;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonAffinityBehaviorTests {
  @GameTest(template = "territory", timeoutTicks = 150)
  public static void gazeAndHostilityArePersonal(GameTestHelper test) {
    isolateArena(test);
    var level = test.getLevel();
    var ledger = DragonReputation.get(level.getServer());
    var friend = DragonReputationGameTests.player(level, "Observer");
    var rival = DragonReputationGameTests.player(level, "Rival");
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 14, 2, 4);
    dragon.setNest(dragon.blockPosition());
    dragon.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
    standAt(test, friend, 10);
    standAt(test, rival, 22);
    test.onEachTick(
        () -> friend.lookAt(EntityAnchorArgument.Anchor.EYES, dragon.getBoundingBox().getCenter()));
    rival.setXRot(-90);
    ledger.adjust(friend.getUUID(), 30);
    ledger.adjust(rival.getUUID(), -29);
    test.startSequence()
        .thenIdle(45)
        .thenExecute(
            () -> {
              test.assertTrue(dragon.getTarget() == null, "+30 can stare and -29 can pass by");
              for (int y = 2; y <= 4; y++) test.setBlock(18, y, 4, Blocks.STONE);
              ledger.adjust(rival.getUUID(), -1);
            })
        .thenIdle(4)
        .thenExecute(
            () -> {
              test.assertTrue(
                  dragon.getTarget() == null, "A wall blocks first sight of a hostile player");
              for (int y = 2; y <= 4; y++) test.setBlock(18, y, 4, Blocks.AIR);
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.getTarget() == rival,
                    "The dragon selects the visible -30 rival who is looking away"))
        .thenExecute(() -> ledger.adjust(rival.getUUID(), 80))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.getTarget() == null, "The dragon drops the active target at +50"))
        .thenExecute(() -> ledger.adjust(friend.getUUID(), -1))
        .thenIdle(35)
        .thenExecute(
            () ->
                test.assertTrue(
                    dragon.getTarget() == null, "The earlier +30 stare did not accumulate"))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.getTarget() == friend, "A sustained gaze at +29 provokes the dragon"))
        .thenExecute(
            () -> {
              dragon.discard();
              remove(friend, rival);
            })
        .thenSucceed();
  }

  @GameTest(template = "territory")
  public static void retaliationUsesAffinityAfterTheHit(GameTestHelper test) {
    var level = test.getLevel();
    var ledger = DragonReputation.get(level.getServer());
    var friend = DragonReputationGameTests.player(level, "Friend");
    try {
      var dragon = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 14, 2, 4);
      dragon.setNest(dragon.blockPosition());
      standAt(test, friend, 17);
      ledger.adjust(friend.getUUID(), 52);
      var attack = level.damageSources().playerAttack(friend);
      test.assertTrue(
          dragon.hurt(attack, 1) && ledger.score(friend.getUUID()) == 50,
          "The first wound leaves exactly +50");
      test.assertTrue(dragon.getTarget() == null, "A +50 player is protected after the hit");
      dragon.invulnerableTime = 0;
      test.assertTrue(
          dragon.hurt(attack, 1) && ledger.score(friend.getUUID()) == 48,
          "The second wound breaks protection");
      test.assertTrue(
          dragon.getTarget() == friend, "The dragon retaliates on the hit that crosses +50");
      dragon.discard();
    } finally {
      remove(friend);
    }
    test.succeed();
  }

  @GameTest(template = "territory", timeoutTicks = 420)
  public static void pursuitBeyondTheNestRequiresMinusFifty(GameTestHelper test) {
    isolateArena(test);
    var level = test.getLevel();
    var ledger = DragonReputation.get(level.getServer());
    var player = DragonReputationGameTests.player(level, "Intruder");
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 18, 2, 4);
    var nest = test.absolutePos(new BlockPos(5, 2, 4));
    dragon.setNest(nest);
    standAt(test, player, 23);
    player.setXRot(-90);
    ledger.adjust(player.getUUID(), -49);
    test.startSequence()
        .thenWaitUntil(
            () -> test.assertTrue(dragon.getTarget() == player, "-49 provokes first sight"))
        .thenExecute(() -> standAt(test, player, 53))
        .thenWaitUntil(() -> test.assertTrue(dragon.getTarget() == null, "-49 loses aggro outside"))
        .thenExecute(
            () -> {
              standAt(test, player, 23);
              ledger.adjust(player.getUUID(), -1);
            })
        .thenWaitUntil(
            () -> test.assertTrue(dragon.getTarget() == player, "-50 provokes first sight"))
        .thenExecute(() -> standAt(test, player, 53))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    player.getLastHurtByMob() == dragon
                        && player.getHealth() < player.getMaxHealth()
                        && !nest.closerToCenterThan(dragon.position(), 40),
                    "The dragon must walk beyond 40 blocks and strike its -50 target"))
        .thenExecute(() -> ledger.adjust(player.getUUID(), 1))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    dragon.getTarget() == null,
                    "Reaching -49 during the chase restores the nest limit"))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    nest.closerToCenterThan(dragon.position(), 30),
                    "The dragon walks back towards its own nest"))
        .thenExecute(
            () -> {
              dragon.discard();
              remove(player);
            })
        .thenSucceed();
  }

  // Survival players also attract ordinary zombies when a reused test world reaches night.
  static void isolateArena(GameTestHelper test) {
    // In a reused non-flat GameTest world, water from exposed aquifers can push a
    // grounded combatant off the track or float it out of breath range mid-test.
    for (int x = 0; x < 58; x++) {
      for (int z = 0; z < 9; z++) {
        test.setBlock(x, 5, z, Blocks.BARRIER);
        boolean edge = x == 0 || x == 57 || z == 0 || z == 8;
        for (int y = 2; y <= 4; y++) {
          var pos = new BlockPos(x, y, z);
          if (edge) test.setBlock(pos, Blocks.BARRIER);
          else if (!test.getBlockState(pos).getFluidState().isEmpty())
            test.setBlock(pos, Blocks.AIR);
        }
      }
    }
    var area =
        new AABB(test.absolutePos(BlockPos.ZERO), test.absolutePos(new BlockPos(58, 5, 9)))
            .inflate(5);
    test.onEachTick(
        () ->
            test.getLevel()
                .getEntitiesOfClass(Mob.class, area, mob -> mob instanceof Enemy)
                .forEach(Entity::discard));
  }

  private static void standAt(GameTestHelper test, ServerPlayer player, int x) {
    var position = Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(x, 2, 4)));
    player.teleportTo(position.x, position.y, position.z);
    player.setDeltaMovement(Vec3.ZERO);
  }

  private static void remove(ServerPlayer... players) {
    for (var player : players) {
      player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
  }

  private DragonAffinityBehaviorTests() {}
}
