package io.github.meistermods.dragonous.reputation;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.ModResidents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HunterReputationGameTests {
  @GameTest(batch = "hamlet_ai", template = "territory", timeoutTicks = 100)
  public static void hunterRespondsToPersonalReputation(GameTestHelper test) {
    DragonAffinityBehaviorTests.isolateArena(test);
    var level = test.getLevel();
    var rival = DragonReputationGameTests.player(level, "Poacher");
    var friend = DragonReputationGameTests.player(level, "Neighbour");
    var hunter = test.spawn(ModResidents.RESIDENT.get(), 18, 2, 4);
    var other = test.spawn(ModResidents.RESIDENT.get(), 26, 2, 4);
    hunter.setHunter(true);
    other.setHunter(true);
    rival.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(21, 2, 4))));
    friend.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(17, 2, 4))));
    hunter.getGossips().add(rival.getUUID(), GossipType.MINOR_NEGATIVE, 99);
    test.startSequence()
        .thenIdle(8)
        .thenExecute(
            () -> {
              test.assertTrue(hunter.getTarget() == null, "Reputation -99 is still neutral");
              hunter.getGossips().add(rival.getUUID(), GossipType.MINOR_NEGATIVE, 1);
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    hunter.getTarget() == rival && other.getTarget() == null,
                    "Only the offended hunter targets the -100 survival player, despite a closer"
                        + " bystander"))
        .thenExecute(() -> rival.setGameMode(GameType.CREATIVE))
        .thenIdle(7)
        .thenExecute(
            () -> {
              test.assertTrue(hunter.getTarget() == null, "A creative player is released");
              rival.setGameMode(GameType.SPECTATOR);
            })
        .thenIdle(7)
        .thenExecute(
            () -> {
              test.assertTrue(hunter.getTarget() == null, "Spectators are excluded");
              rival.setGameMode(GameType.SURVIVAL);
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(hunter.getTarget() == rival, "The remembered rival is seen again"))
        .thenExecute(() -> hunter.getGossips().remove(rival.getUUID(), GossipType.MINOR_NEGATIVE))
        .thenIdle(7)
        .thenExecute(
            () -> {
              test.assertTrue(
                  hunter.getTarget() == null && other.getTarget() == null,
                  "Recovering reputation ends hostility");
              hunter.discard();
              other.discard();
              level.removePlayerImmediately(friend, Entity.RemovalReason.DISCARDED);
              level.removePlayerImmediately(rival, Entity.RemovalReason.DISCARDED);
            })
        .thenSucceed();
  }

  private HunterReputationGameTests() {}
}
