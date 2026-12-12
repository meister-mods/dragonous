package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HamletCommissionGameTests {
  @GameTest(template = "territory", batch = "hamlet_access")
  public static void anOccludedResidentCannotOpenTheVillageBoard(GameTestHelper test) {
    var level = test.getLevel();
    var guest = DragonReputationGameTests.player(level, "TownGuest");
    var farmer = resident(test, HamletOccupation.FARMER);
    try {
      guest.setPos(farmer.getX() + 3, farmer.getY(), farmer.getZ());
      guest.setShiftKeyDown(true);
      for (int y = 2; y <= 4; y++) test.setBlock(6, y, 4, Blocks.STONE);
      test.assertTrue(
          guest.canReach(farmer, 0) && !guest.hasLineOfSight(farmer), "Wall inside talking range");
      guest.interactOn(farmer, InteractionHand.MAIN_HAND);
      test.assertFalse(
          guest.containerMenu instanceof ResidentReputationMenu || farmer.hamlet() != null,
          "A hidden resident cannot open the board or create a settlement");
      for (int y = 2; y <= 4; y++) test.setBlock(6, y, 4, Blocks.AIR);
      var board = open(guest, farmer);
      test.assertTrue(board.stillValid(guest), "Visible villager answers");
      guest.setPos(farmer.getX() + 3, farmer.getY(), farmer.getZ());
      for (int y = 2; y <= 4; y++) test.setBlock(6, y, 4, Blocks.STONE);
      test.assertFalse(
          board.stillValid(guest) || board.clickMenuButton(guest, ResidentReputationMenu.ACCEPT),
          "Rebuilding the wall ends the conversation");
    } finally {
      guest.closeContainer();
      farmer.discard();
      level.removePlayerImmediately(guest, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  private static HamletResident resident(GameTestHelper test, HamletOccupation role) {
    var resident = test.spawn(ModResidents.RESIDENT.get(), 5, 2, 4);
    resident.setNoAi(true);
    resident.setOccupation(role);
    return resident;
  }

  private static ResidentReputationMenu open(ServerPlayer player, HamletResident resident) {
    player.setPos(resident.getX() + 1, resident.getY(), resident.getZ());
    player.setShiftKeyDown(true);
    player.interactOn(resident, InteractionHand.MAIN_HAND);
    return (ResidentReputationMenu) player.containerMenu;
  }

  private static ItemStack item(String id, int count) {
    return new ItemStack(
        ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, id)),
        count);
  }

  @GameTest(template = "territory", batch = "hamlet_commissions")
  public static void deliveriesUseTheReadersInventoryAndStanding(GameTestHelper test) {
    var level = test.getLevel();
    var a = DragonReputationGameTests.player(level, "WeaverClient");
    var b = DragonReputationGameTests.player(level, "OtherClient");
    var weaver = resident(test, HamletOccupation.WEAVER);
    try {
      var first = open(a, weaver);
      var second = open(b, weaver);
      test.assertTrue(
          first.clickMenuButton(a, ResidentReputationMenu.ACCEPT)
              && second.clickMenuButton(b, ResidentReputationMenu.ACCEPT),
          "Both players can accept");
      a.getInventory().setItem(12, item("tide_dragon_hide", 1));
      a.getInventory().setItem(14, item("amber_dragon_hide", 1));
      test.assertFalse(
          first.clickMenuButton(a, ResidentReputationMenu.DELIVER), "Partial payment cannot claim");
      a.setItemInHand(InteractionHand.OFF_HAND, item("jade_dragon_hide", 2));
      test.assertFalse(
          first.clickMenuButton(b, ResidentReputationMenu.DELIVER), "Another reader cannot claim");
      a.setPos(weaver.getX() + 20, weaver.getY(), weaver.getZ());
      test.assertFalse(
          first.clickMenuButton(a, ResidentReputationMenu.DELIVER), "Out of reach cannot claim");
      a.setPos(weaver.getX() + 1, weaver.getY(), weaver.getZ());
      test.assertTrue(
          first.clickMenuButton(a, ResidentReputationMenu.DELIVER), "Mixed hides delivered");
      test.assertTrue(
          a.getOffhandItem().getCount() == 1
              && a.getInventory().getItem(12).isEmpty()
              && a.getInventory().countItem(HamletOccupation.WEAVER.reward().getItem()) == 1
              && first.total() == 2
              && DragonReputation.get(level.getServer()).score(a.getUUID()) == -4,
          "Correct cost, reward and both factions");
      test.assertFalse(
          first.clickMenuButton(a, ResidentReputationMenu.DELIVER)
              || first.clickMenuButton(a, ResidentReputationMenu.ACCEPT),
          "No replay or immediate repeat");
      second.broadcastChanges();
      test.assertTrue(
          second.activeCommission() == HamletOccupation.WEAVER
              && second.total() == 0
              && DragonReputation.get(level.getServer()).score(b.getUUID()) == 0,
          "Independent progress and standing");
      test.assertTrue(
          second.clickMenuButton(b, ResidentReputationMenu.CANCEL), "Can abandon without cost");
      weaver.setOccupation(HamletOccupation.BAKER);
      a.closeContainer();
      a.getInventory().selected = 8; // The first reward now occupies the original hotbar slot.
      var bakery = open(a, weaver);
      test.assertTrue(
          bakery.clickMenuButton(a, ResidentReputationMenu.ACCEPT),
          "A different trade is available");
      a.getInventory().setItem(12, new ItemStack(Items.WHEAT, 12));
      test.assertTrue(
          bakery.clickMenuButton(a, ResidentReputationMenu.DELIVER)
              && a.getInventory().countItem(Items.BREAD) == 8
              && DragonReputation.get(level.getServer()).score(a.getUUID()) == -4,
          "Peaceful delivery leaves affinity intact");
      weaver.getGossips().add(b.getUUID(), GossipType.MINOR_NEGATIVE, 100);
      test.assertFalse(
          second.clickMenuButton(b, ResidentReputationMenu.ACCEPT),
          "Hostile resident refuses work");
    } finally {
      a.closeContainer();
      b.closeContainer();
      weaver.discard();
      level.removePlayerImmediately(a, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(b, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  private static void kill(GameTestHelper test, ServerPlayer player, DragonSpecies species) {
    var dragon = test.spawn(ModAnimals.type(species), 14, 2, 4);
    dragon.hurt(test.getLevel().damageSources().playerAttack(player), Float.MAX_VALUE);
    dragon.discard();
  }

  @GameTest(template = "territory", batch = "hamlet_commissions")
  public static void bountyCountsOnlyTheAcceptingWyvernSlayer(GameTestHelper test) {
    var level = test.getLevel();
    var a = DragonReputationGameTests.player(level, "BountyHunter");
    var b = DragonReputationGameTests.player(level, "Bystander");
    var hunter = resident(test, HamletOccupation.HUNTER);
    try {
      var menu = open(a, hunter);
      test.assertTrue(menu.clickMenuButton(a, ResidentReputationMenu.ACCEPT), "Accepted bounty");
      kill(test, a, DragonSpecies.DRAKE);
      kill(test, b, DragonSpecies.WYVERN);
      test.assertTrue(
          HamletCommissions.progress(a, HamletOccupation.HUNTER) == 0,
          "No credit for other species or players");
      kill(test, a, DragonSpecies.WYVERN);
      int before = DragonReputation.get(level.getServer()).score(a.getUUID());
      test.assertTrue(
          menu.clickMenuButton(a, ResidentReputationMenu.DELIVER)
              && DragonReputation.get(level.getServer()).score(a.getUUID()) == before - 6
              && a.getInventory().countItem(HamletOccupation.HUNTER.reward().getItem()) == 1,
          "Report actual kill and receive bounty once");
      for (var job : HamletOccupation.values()) {
        hunter.setOccupation(job);
        var copy = ModResidents.RESIDENT.get().create(level);
        copy.load(hunter.saveWithoutId(new CompoundTag()));
        test.assertTrue(
            copy.occupation() == job
                && copy.isHunter() == (job == HamletOccupation.HUNTER)
                && copy.getOffers().stream()
                    .anyMatch(o -> ItemStack.matches(o.getResult(), job.supplyTrade().getResult())),
            "Job and trade persist: " + job);
      }
    } finally {
      a.closeContainer();
      hunter.discard();
      level.removePlayerImmediately(a, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(b, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }
}
