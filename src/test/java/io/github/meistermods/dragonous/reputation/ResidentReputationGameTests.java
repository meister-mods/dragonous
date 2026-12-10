package io.github.meistermods.dragonous.reputation;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.village.ResidentReputationMenu;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ResidentReputationGameTests {
  @GameTest(template = "territory", batch = "resident_reputation")
  public static void foreignWitnessMustSeeBothVictimAndAttacker(GameTestHelper test) {
    var level = test.getLevel();
    var attacker = DragonReputationGameTests.player(level, "Archer");
    var bystander = DragonReputationGameTests.player(level, "Traveller");
    try {
      place(test, attacker, 10);
      place(test, bystander, 12);
      var victim = test.spawn(EntityType.VILLAGER, 15, 2, 4);
      var witness = test.spawn(ModResidents.RESIDENT.get(), 18, 2, 4);
      var distant = test.spawn(ModResidents.RESIDENT.get(), 45, 2, 4);
      var arrow = new Arrow(level, attacker);
      var shot = level.damageSources().arrow(arrow, attacker);
      wall(test, 13, true);
      test.assertTrue(
          witness.hasLineOfSight(victim) && !witness.hasLineOfSight(attacker),
          "Only the victim is visible");
      victim.hurt(shot, 2);
      test.assertTrue(
          witness.getPlayerReputation(attacker) == 0, "An unseen archer cannot be identified");
      wall(test, 13, false);
      place(test, attacker, 19);
      wall(test, 16, true);
      test.assertTrue(
          !witness.hasLineOfSight(victim) && witness.hasLineOfSight(attacker),
          "Only the archer is visible");
      victim.invulnerableTime = 0;
      victim.hurt(shot, 2);
      test.assertTrue(
          witness.getPlayerReputation(attacker) == 0, "The witness must also see the victim");
      wall(test, 16, false);
      victim.invulnerableTime = 0;
      victim.hurt(shot, 2);
      test.assertTrue(
          witness.getPlayerReputation(attacker) == -25, "A witnessed wound identifies the shooter");
      test.assertTrue(
          witness.getPlayerReputation(bystander) == 0 && distant.getPlayerReputation(attacker) == 0,
          "No guilt by association or broadcast to distant residents");

      // Include both kinds of witness in vanilla's cached list. A foreign witness gets one event.
      var local = test.spawn(EntityType.VILLAGER, 20, 2, 4);
      victim
          .getBrain()
          .setMemory(
              MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES,
              new NearestVisibleLivingEntities(victim, List.of(witness, local)));
      victim.hurt(shot, 100);
      test.assertTrue(
          witness.getPlayerReputation(attacker) == -150, "One witnessed killing adds exactly -125");
      test.assertTrue(
          local.getPlayerReputation(attacker) == -125, "Vanilla murder witnesses still work");

      var unseenKill = test.spawn(EntityType.VILLAGER, 15, 2, 4);
      place(test, attacker, 10);
      wall(test, 13, true);
      unseenKill
          .getBrain()
          .setMemory(
              MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES,
              new NearestVisibleLivingEntities(unseenKill, List.of(witness)));
      unseenKill.hurt(shot, 100);
      test.assertTrue(
          witness.getPlayerReputation(attacker) == -150,
          "A victim's sight memory cannot identify a hidden attacker for a foreign witness");
      wall(test, 13, false);
      place(test, attacker, 19);

      var foreignVictim = test.spawn(ModResidents.RESIDENT.get(), 17, 2, 4);
      foreignVictim.setAbsorptionAmount(4);
      foreignVictim.hurt(shot, 2);
      test.assertTrue(
          local.getPlayerReputation(attacker) == -125, "A fully absorbed hit is not a wound");
      foreignVictim.invulnerableTime = 0;
      foreignVictim.setAbsorptionAmount(0);
      foreignVictim.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
      foreignVictim.hurt(shot, 100);
      test.assertTrue(
          foreignVictim.isAlive() && local.getPlayerReputation(attacker) == -150,
          "A vanilla witness recognizes a totem survivor as wounded");
      foreignVictim.invulnerableTime = 0;
      foreignVictim.hurt(shot, 100);
      test.assertTrue(
          foreignVictim.isDeadOrDying() && local.getPlayerReputation(attacker) == -275,
          "A vanilla witness recognizes the killing of a hamlet resident");
    } finally {
      remove(attacker, bystander);
      test.killAllEntitiesOfClass(Villager.class);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "resident_reputation")
  public static void gossipRequiresACommonLanguage(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "Subject");
    try {
      var resident = test.spawn(ModResidents.RESIDENT.get(), 12, 2, 4);
      var neighbor = test.spawn(ModResidents.RESIDENT.get(), 13, 2, 4);
      var vanilla = test.spawn(EntityType.VILLAGER, 14, 2, 4);
      var villager = test.spawn(EntityType.VILLAGER, 15, 2, 4);
      resident.getGossips().add(player.getUUID(), GossipType.MINOR_NEGATIVE, 100);
      vanilla.getGossips().add(player.getUUID(), GossipType.MINOR_POSITIVE, 100);
      vanilla.gossip(level, resident, 2400);
      resident.gossip(level, vanilla, 4800);
      test.assertTrue(
          vanilla.getPlayerReputation(player) == 100
              && resident.getPlayerReputation(player) == -100,
          "Neither language group receives the other's gossip");
      neighbor.gossip(level, resident, 7200);
      villager.gossip(level, vanilla, 7200);
      test.assertTrue(
          neighbor.getPlayerReputation(player) < 0 && villager.getPlayerReputation(player) > 0,
          "Each language group can still pass on gossip");
      var saved = new CompoundTag();
      neighbor.addAdditionalSaveData(saved);
      var reloaded = ModResidents.RESIDENT.get().create(level);
      reloaded.readAdditionalSaveData(saved);
      test.assertTrue(
          reloaded.getPlayerReputation(player) == neighbor.getPlayerReputation(player),
          "Local gossip survives saving");
    } finally {
      remove(player);
      test.killAllEntitiesOfClass(Villager.class);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "resident_reputation")
  public static void viewersReceiveTheirOwnLiveReputation(GameTestHelper test) {
    var level = test.getLevel();
    var trader = DragonReputationGameTests.player(level, "Trader");
    var rival = DragonReputationGameTests.player(level, "Rival");
    try {
      var resident = test.spawn(ModResidents.RESIDENT.get(), 14, 2, 4);
      place(test, trader, 13);
      place(test, rival, 15);
      resident.setVillagerData(resident.getVillagerData().setProfession(VillagerProfession.FARMER));
      trader.interactOn(resident, InteractionHand.MAIN_HAND);
      test.assertTrue(
          trader.containerMenu instanceof MerchantMenu,
          "A normal interaction still opens the farmer's trades");
      trader.closeContainer();
      level.onReputationEvent(ReputationEventType.TRADE, trader, resident);
      level.onReputationEvent(ReputationEventType.VILLAGER_HURT, rival, resident);
      var good = open(trader, resident);
      var poor = open(rival, resident);
      test.assertTrue(
          good.total() == 2 && poor.total() == -25,
          "Two viewers of the same resident receive their own scores");
      level.onReputationEvent(ReputationEventType.VILLAGER_HURT, rival, resident);
      good.broadcastChanges();
      poor.broadcastChanges();
      test.assertTrue(
          good.total() == 2
              && good.contribution(0) == 2
              && poor.total() == -50
              && poor.contribution(3) == -50,
          "Each live breakdown matches the native gossip weights");
      place(test, trader, 30);
      test.assertTrue(
          !good.stillValid(trader) && poor.stillValid(rival),
          "Walking away closes only that player's menu");
    } finally {
      trader.closeContainer();
      rival.closeContainer();
      remove(trader, rival);
      test.killAllEntitiesOfClass(Villager.class);
    }
    test.succeed();
  }

  private static ResidentReputationMenu open(ServerPlayer player, Villager resident) {
    player.setShiftKeyDown(true);
    player.interactOn(resident, InteractionHand.MAIN_HAND);
    return (ResidentReputationMenu) player.containerMenu;
  }

  private static void wall(GameTestHelper test, int x, boolean present) {
    for (int y = 2; y <= 5; y++) test.setBlock(x, y, 4, present ? Blocks.STONE : Blocks.AIR);
  }

  private static void place(GameTestHelper test, ServerPlayer player, int x) {
    player.moveTo(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(x, 2, 4))));
  }

  private static void remove(ServerPlayer... players) {
    for (var player : players)
      player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
  }

  private ResidentReputationGameTests() {}
}
