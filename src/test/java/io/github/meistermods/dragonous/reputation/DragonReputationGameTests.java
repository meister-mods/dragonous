package io.github.meistermods.dragonous.reputation;

import com.mojang.authlib.GameProfile;
import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonReputationGameTests {
  @GameTest(template = "empty")
  public static void combatCreditsOnlyTheAttacker(GameTestHelper test) {
    ServerLevel level = test.getLevel();
    var ledger = DragonReputation.get(level.getServer());
    var fighter = player(level, "Fighter");
    var archer = player(level, "Archer");
    var fighterId = fighter.getUUID();
    var archerId = archer.getUUID();
    try {
      var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), BlockPos.ZERO);
      var attack = level.damageSources().playerAttack(fighter);
      test.assertTrue(ledger.score(fighterId) == 0 && ledger.score(archerId) == 0, "Start neutral");
      dragon.hurt(attack, 2);
      test.assertTrue(
          ledger.score(fighterId) == -2 && ledger.score(archerId) == 0,
          "Only the attacker pays for a nonlethal hit");
      dragon.hurt(attack, 2);
      test.assertTrue(ledger.score(fighterId) == -2, "A hit during invulnerability costs nothing");

      var arrow = new Arrow(level, archer);
      dragon.hurt(level.damageSources().arrow(arrow, arrow.getOwner()), dragon.getMaxHealth() * 4);
      test.assertTrue(
          dragon.isDeadOrDying() && ledger.score(archerId) == -10 && ledger.score(fighterId) == -2,
          "The shooter's killing blow has one penalty");

      var wyvern = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), BlockPos.ZERO);
      wyvern.setAbsorptionAmount(4);
      wyvern.hurt(attack, 2);
      test.assertTrue(ledger.score(fighterId) == -2, "Fully absorbed damage costs nothing");
      wyvern.invulnerableTime = 0;
      wyvern.setAbsorptionAmount(0);
      wyvern.hurt(attack, 2);
      wyvern.hurt(level.damageSources().fall(), 100);
      test.assertTrue(
          wyvern.isDeadOrDying() && ledger.score(fighterId) == -4,
          "A subsequent environmental death costs the previous attacker nothing");

      var survivor = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), BlockPos.ZERO);
      survivor.setHealth(1);
      survivor.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
      survivor.hurt(attack, 100);
      test.assertTrue(
          survivor.isAlive() && survivor.getHealth() == 1 && survivor.getOffhandItem().isEmpty(),
          "The totem restored the dragon's original one health point");
      test.assertTrue(ledger.score(fighterId) == -6, "A totem rescue costs one nonlethal hit");
      survivor.discard();
    } finally {
      level.removePlayerImmediately(fighter, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(archer, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "empty")
  public static void rewardsAndPenaltiesStayWithinBounds(GameTestHelper test) {
    var ledger = DragonReputation.get(test.getLevel().getServer());
    var id = UUID.randomUUID();
    test.assertTrue(ledger.adjust(id, 15) == 15, "A reward raises reputation");
    test.assertTrue(ledger.adjust(id, Integer.MAX_VALUE) == 100, "Reward saturates at +100");
    test.assertTrue(ledger.adjust(id, -150) == -50, "A penalty can cross neutral");
    test.assertTrue(ledger.adjust(id, Integer.MIN_VALUE) == -100, "Penalty saturates at -100");
    test.assertTrue(ledger.adjust(id, 100) == 0, "A player can recover back to neutral");
    test.succeed();
  }

  // The vanilla GameTest mock reports creative mode; combat tests need a survival player.
  public static ServerPlayer player(ServerLevel level, String name) {
    var server = level.getServer();
    var player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), name));
    player.connection =
        new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player);
    level.addNewPlayer(player);
    return player;
  }

  private DragonReputationGameTests() {}
}
