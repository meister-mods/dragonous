package io.github.meistermods.dragonous.reputation;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonBreathTargetingTests {
  @GameTest(batch = "dragon_breath_players", template = "territory", timeoutTicks = 360)
  public static void nestBreathTracksOnlyTheCurrentHostilePlayer(GameTestHelper test) {
    var level = test.getLevel();
    var first = DragonReputationGameTests.player(level, "FrostTarget");
    var second = DragonReputationGameTests.player(level, "CurseTarget");
    var ledger = DragonReputation.get(level.getServer());
    ledger.adjust(second.getUUID(), 50);
    DragonAffinityBehaviorTests.isolateArena(test);
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 18, 2, 4);
    dragon.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
    dragon.setNest(nearbyNest(level, dragon.blockPosition(), DragonBreath.ICE));
    first.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(26, 2, 4))));
    second.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(26, 2, 5))));
    test.startSequence()
        // Fresh survival players have the vanilla server's spawn damage protection.
        .thenIdle(65)
        .thenExecute(() -> ledger.adjust(first.getUUID(), -30))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    first.isFullyFrozen() && first.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "The AI casts the nest's ice breath at the hostile player"))
        .thenExecute(
            () -> {
              test.assertTrue(
                  second.getHealth() == second.getMaxHealth() && second.getTicksFrozen() == 0,
                  "The nearby allied player was unharmed");
              dragon.setNest(nearbyNest(level, dragon.blockPosition(), DragonBreath.CURSE));
              ledger.adjust(first.getUUID(), 100);
              ledger.adjust(second.getUUID(), -100);
            })
        .thenIdle(100)
        .thenExecute(
            () ->
                test.assertTrue(
                    !second.hasEffect(MobEffects.BLINDNESS),
                    "Switching targets cannot reset the breath cooldown"))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    second.hasEffect(MobEffects.BLINDNESS)
                        && second.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "The next cast gives both curse effects to the new hostile player"))
        .thenExecute(
            () -> {
              test.assertTrue(
                  !first.hasEffect(MobEffects.BLINDNESS), "Curse affects only the current target");
              dragon.discard();
              level.removePlayerImmediately(first, Entity.RemovalReason.DISCARDED);
              level.removePlayerImmediately(second, Entity.RemovalReason.DISCARDED);
            })
        .thenSucceed();
  }

  private static BlockPos nearbyNest(ServerLevel level, BlockPos origin, DragonBreath element) {
    for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-5, 0, -5), origin.offset(5, 0, 5))) {
      if (DragonBreath.forNest(level, pos) == element) return pos.immutable();
    }
    throw new AssertionError("Could not find a nearby " + element + " nest");
  }

  private DragonBreathTargetingTests() {}
}
