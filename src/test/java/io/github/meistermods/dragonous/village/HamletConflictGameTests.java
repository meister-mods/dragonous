package io.github.meistermods.dragonous.village;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonOrder;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.nest.DragonLineage;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.village.HamletIncident.Kind;
import io.github.meistermods.dragonous.village.HamletIncident.Route;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HamletConflictGameTests {
  @GameTest(template = "territory", batch = "hamlet_membership")
  public static void aPatrolKeepsItsVillageAfterLosingTheFirstWitness(GameTestHelper test) {
    var world = test.getLevel();
    var records = new HamletLedger();
    var first = ModResidents.RESIDENT.get().create(world);
    var next = ModResidents.RESIDENT.get().create(world);
    var far = ModResidents.RESIDENT.get().create(world);
    var dragon = ModAnimals.type(DragonSpecies.DRAGON).create(world);
    first.setHunter(true);
    next.setHunter(true);
    var point = new net.minecraft.core.BlockPos(87620, 65, 34126);
    first.moveTo(point, 0, 0);
    next.moveTo(point.east(8), 0, 0);
    far.moveTo(point.north(48), 0, 0);
    dragon.moveTo(point.west(4), 0, 0);
    var home = records.community(first);
    var now = world.getGameTime();
    records.post(home, dragon, Kind.LOSS, now);
    records.lostResident(home);
    first.discard();
    var copy = HamletLedger.load(records.save(new CompoundTag()));
    var group = copy.community(next);
    test.assertTrue(
        group.center.equals(point) && group.deaths == 1,
        "A nearby hunter inherits the existing settlement after its first defender falls");
    test.assertTrue(
        copy.post(group, dragon, Kind.RAID, now + 1) == copy.live(dragon.getUUID(), now + 1)
            && group.notices.size() == 1,
        "The incident stays on the original board");
    test.assertFalse(
        copy.community(far) == group, "A distant resident founds a separate community");
    test.succeed();
  }

  private static final int HUNT = HamletBoard.PLEDGE + Route.HUNT.ordinal();
  private static final int PROTECT = HamletBoard.PLEDGE + Route.DEFEND.ordinal();

  private static HamletResident resident(GameTestHelper test, boolean hunter) {
    var actor = test.spawn(ModResidents.RESIDENT.get(), 5, 2, 4);
    actor.setNoAi(true);
    actor.setOccupation(hunter ? HamletOccupation.HUNTER : HamletOccupation.FARMER);
    actor.setHamlet(actor.blockPosition());
    return actor;
  }

  private static DragonAnimal dragon(GameTestHelper test) {
    var actor = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 9, 2, 4);
    actor.setNoAi(true);
    actor.setNest(actor.blockPosition());
    return actor;
  }

  private static ResidentReputationMenu open(ServerPlayer player, HamletResident resident) {
    player.setPos(resident.getX() + 1, resident.getY(), resident.getZ());
    player.setShiftKeyDown(true);
    player.interactOn(resident, InteractionHand.MAIN_HAND);
    return (ResidentReputationMenu) player.containerMenu;
  }

  private static void leave(ServerPlayer player) {
    player.closeContainer();
    player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
  }

  @GameTest(template = "territory", batch = "hamlet_events")
  public static void raidBindsTheOffenderAndOnlyOneOutcome(GameTestHelper test) {
    var level = test.getLevel();
    var a = DragonReputationGameTests.player(level, "Slayer");
    var b = DragonReputationGameTests.player(level, "Advocate");
    var r = resident(test, false);
    var d = dragon(test);
    var ledger = HamletLedger.get(level);
    var home = ledger.community(r);
    if (home.stock() == 0) {
      ledger.expire(home, home.restockTime() - 1);
      test.assertTrue(home.stock() == 0, "Sold-out hamlet waits until its scheduled restock");
      ledger.expire(home, home.restockTime());
      test.assertTrue(home.stock() > 0, "Stock is renewed after one day");
    }
    int raids = home.raids;
    try {
      r.hurt(level.damageSources().mobAttack(d), 3);
      r.invulnerableTime = 0;
      r.hurt(level.damageSources().mobAttack(d), 2);
      var first = open(a, r);
      var second = open(b, r);
      test.assertTrue(
          home.raids == raids + 1
              && first.board().kind() == Kind.RAID
              && first.board().pages() == 1,
          "Two hits post one bounty");
      test.assertTrue(
          first.board().fieldId().equals("#" + d.getUUID().toString().substring(0, 8)),
          "Readable exact ID");
      test.assertFalse(first.clickMenuButton(b, HUNT), "Wrong viewer");
      test.assertTrue(
          first.clickMenuButton(a, HUNT) && second.clickMenuButton(b, PROTECT),
          "Rivals take different paths");
      var restored = HamletLedger.load(ledger.save(new CompoundTag()));
      var active = restored.live(d.getUUID(), level.getGameTime());
      test.assertTrue(
          active.pledges.get(a.getUUID()) == Route.HUNT
              && active.pledges.get(b.getUUID()) == Route.DEFEND,
          "Independent pledges survive save and load");
      var stranger = dragon(test);
      stranger.hurt(level.damageSources().playerAttack(a), Float.MAX_VALUE);
      stranger.discard();
      test.assertTrue(
          a.getInventory().countItem(Items.EMERALD) == 0,
          "Other member of the same species is not the offender");
      d.hurt(level.damageSources().playerAttack(a), Float.MAX_VALUE);
      test.assertTrue(
          a.getInventory().countItem(Items.EMERALD) == 7
              && home.notices.isEmpty()
              && b.getInventory().countItem(ModItems.MANA_CRYSTAL.get()) == 0,
          "One resolver and one reward");
      test.assertFalse(
          second.clickMenuButton(b, PROTECT) || first.clickMenuButton(a, HUNT),
          "Stale views cannot reuse a case");
      test.assertTrue(
          DragonReputation.get(a.server).score(a.getUUID()) == -26, "Two kills plus one bounty");
      var inventory = a.getInventory();
      int price = home.price();
      int stock = home.stock();
      first.broadcastChanges();
      test.assertFalse(
          first.clickMenuButton(a, first.board().purchaseId() + 1), "Do not accept a stale quote");
      test.assertTrue(
          first.clickMenuButton(a, first.board().purchaseId())
              && inventory.countItem(Items.EMERALD) == 7 - price
              && second.board().stock() == stock,
          "Charged authoritative price");
      second.broadcastChanges();
      test.assertTrue(
          second.board().stock() == stock - 1
              && !second.clickMenuButton(b, second.board().purchaseId()),
          "Shared stock, individual wallets");
    } finally {
      d.discard();
      r.discard();
      leave(a);
      leave(b);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "hamlet_events")
  public static void protectionAndRescueUseLiveTargets(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "Warden");
    var hunter = resident(test, true);
    var d = dragon(test);
    var ledger = HamletLedger.get(level);
    try {
      hunter.hurt(level.damageSources().mobAttack(d), 15);
      var menu = open(player, hunter);
      test.assertTrue(
          menu.board().pages() == 2
              && menu.clickMenuButton(player, HamletBoard.NEXT)
              && menu.board().kind() == Kind.RESCUE,
          "Injury creates a separate aid notice");
      test.assertTrue(
          menu.clickMenuButton(player, HamletBoard.PLEDGE + Route.AID.ordinal()), "Aid pledge");
      player.closeContainer();
      player.setItemInHand(
          InteractionHand.MAIN_HAND,
          PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.HEALING));
      player.interactOn(hunter, InteractionHand.MAIN_HAND);
      test.assertTrue(
          player.getMainHandItem().is(Items.GLASS_BOTTLE)
              && player.getInventory().countItem(Items.EMERALD) == 3
              && !hunter.needsAid(),
          "Heal one specific hunter and return the bottle");
      player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      menu = open(player, hunter);
      test.assertTrue(menu.clickMenuButton(player, PROTECT), "Defense accepted");
      player.closeContainer();
      player.setPos(d.getX() + 1, d.getY(), d.getZ());
      player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE, 2));
      player.interactOn(d, InteractionHand.MAIN_HAND);
      test.assertTrue(
          HamletConflicts.intervening(hunter, player)
              && player.getMainHandItem().getCount() == 1
              && HamletConflicts.atPeace(hunter, d),
          "Player is the hunter's new opponent");
      var notice = ledger.live(d.getUUID(), level.getGameTime());
      notice.guardedTicks = 399;
      player.setPos(d.getX() + 13, d.getY(), d.getZ());
      HamletConflicts.guard(level, d);
      test.assertTrue(
          notice.guardedTicks == 0 && notice.defender == null,
          "Leaving the dragon interrupts protection");
      player.setPos(d.getX() + 1, d.getY(), d.getZ());
      player.interactOn(d, InteractionHand.MAIN_HAND);
      notice.guardedTicks = 390;
      notice.lastGuard = level.getGameTime() - 10;
      HamletConflicts.guard(level, d);
      HamletConflicts.guard(level, d);
      test.assertTrue(
          player.getInventory().countItem(ModItems.MANA_CRYSTAL.get()) == 2
              && !HamletConflicts.intervening(hunter, player)
              && hunter.getPlayerReputation(player) < 0,
          "Single payment and hunter distrust");
      var saved = d.saveWithoutId(new CompoundTag());
      saved.remove("PacifiedUntil");
      d.load(saved);
      test.assertTrue(
          d.respectsHamlet(hunter.hamlet()) && !d.respectsHamlet(hunter.hamlet().east(300)),
          "The pact names this hamlet only");
    } finally {
      d.discard();
      hunter.discard();
      leave(player);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "hamlet_events")
  public static void mediationRequiresActualHorizontalRelocation(GameTestHelper test) {
    var level = test.getLevel();
    var keeper = DragonReputationGameTests.player(level, "Mediator");
    var resident = resident(test, false);
    var dragon = dragon(test);
    var post = dragon.blockPosition();
    var center = post.west(92).above(60);
    resident.setHamlet(center);
    var ledger = HamletLedger.get(level);
    var home = ledger.community(resident);
    int treaties = home.treaties;
    try {
      dragon.setGrowthStage(DragonAnimal.ANCIENT_STAGE);
      ledger.post(home, dragon, Kind.LEGEND, level.getGameTime());
      resident.hurt(level.damageSources().mobAttack(dragon), 2);
      var menu = open(keeper, resident);
      test.assertTrue(
          menu.board().kind() == Kind.RAID
              && Route.HUNT.reward(menu.board().kind(), menu.board().stage()).getCount() == 20,
          "An elder attack retains its full bounty");
      test.assertTrue(
          menu.clickMenuButton(keeper, HamletBoard.PLEDGE + Route.MOVE.ordinal()),
          "Join as mediator");
      keeper.closeContainer();
      setTrust(dragon, keeper, 100);
      keeper.setPos(Vec3.atBottomCenterOf(post.east()));
      var horn =
          new ItemStack(
              ForgeRegistries.ITEMS.getValue(
                  ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "command_horn")));
      keeper.setItemInHand(InteractionHand.MAIN_HAND, horn);
      test.assertTrue(dragon.giveOrder(keeper, DragonOrder.FOLLOW), "A bonded dragon follows");
      for (int dx : new int[] {2, 4}) {
        var hay = post.east(dx).below();
        level.setBlockAndUpdate(hay, Blocks.HAY_BLOCK.defaultBlockState());
        horn.useOn(
            new UseOnContext(
                keeper,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(hay), Direction.UP, hay, false)));
        test.assertTrue(
            dragon.getNest().equals(hay.above()), "The existing horn really moves the nest");
        if (dx == 2)
          test.assertTrue(
              !home.notices.isEmpty() && home.treaties == treaties,
              "Height alone cannot satisfy the distance");
      }
      test.assertTrue(
          home.notices.isEmpty()
              && home.treaties == treaties + 1
              && keeper.getInventory().countItem(Items.EMERALD) == 10
              && DragonReputation.get(keeper.server).score(keeper.getUUID()) == 8,
          "96 horizontal blocks mediates the dispute");
      dragon.pacify(center.east(200));
      var saved = dragon.saveWithoutId(new CompoundTag());
      saved.remove("PacifiedUntil");
      dragon.load(saved);
      test.assertTrue(
          dragon.respectsHamlet(center)
              && dragon.respectsHamlet(center.east(200))
              && !dragon.respectsHamlet(center.east(1)),
          "An additional pact leaves existing pledges intact");
    } finally {
      dragon.discard();
      resident.discard();
      leave(keeper);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "hamlet_events")
  public static void breedingShowChecksRealParentsAndPaysOnce(GameTestHelper test) {
    var level = test.getLevel();
    var keeper = DragonReputationGameTests.player(level, "Breeder");
    var resident = resident(test, false);
    var dragon = dragon(test);
    var lineage = DragonLineage.get(keeper.server);
    try {
      var book = new ItemStack(ModItems.DRAGON_BOOK.get());
      book.getOrCreateTag().putUUID("SelectedMate", dragon.getUUID());
      keeper.setItemInHand(InteractionHand.OFF_HAND, book);
      var menu = open(keeper, resident);
      test.assertTrue(
          menu.board().exhibit() == BreedingExhibit.UNKNOWN
              && !menu.clickMenuButton(keeper, HamletBoard.EXHIBIT),
          "A wild founder has no recorded parents");
      var tag = dragon.saveWithoutId(new CompoundTag());
      var family = new CompoundTag();
      family.putUUID("Mother", UUID.randomUUID());
      family.putUUID("Father", UUID.randomUUID());
      family.putString("Dimension", level.dimension().location().toString());
      family.putLong("Pos", dragon.getNest().asLong());
      tag.put("BirthFamily", family);
      var traits = new int[6];
      java.util.Arrays.fill(traits, 50);
      tag.putIntArray("Temperament", traits);
      dragon.load(tag);
      setTrust(dragon, keeper, 100);
      test.assertTrue(dragon.giveOrder(keeper, DragonOrder.FOLLOW), "Offspring follows keeper");
      menu.broadcastChanges();
      test.assertTrue(
          menu.board().exhibit() == BreedingExhibit.SCORE_MISS
              && !menu.clickMenuButton(keeper, HamletBoard.EXHIBIT),
          "A middling score does not qualify");
      tag = dragon.saveWithoutId(new CompoundTag());
      traits[menu.board().policy().preferredTrait().ordinal()] =
          menu.board().policy() == HamletPolicy.SHRINE ? 30 : 70;
      tag.putIntArray("Temperament", traits);
      dragon.load(tag);
      menu.broadcastChanges();
      test.assertTrue(
          menu.board().exhibit() == BreedingExhibit.READY
              && menu.clickMenuButton(keeper, HamletBoard.EXHIBIT)
              && lineage.exhibited(dragon.getUUID())
              && menu.board().exhibit() == BreedingExhibit.EXHIBITED,
          "The actual preferred trait at its boundary qualifies");
      test.assertTrue(
          !menu.clickMenuButton(keeper, HamletBoard.EXHIBIT)
              && keeper.getInventory().countItem(Items.EMERALD) == 8
              && keeper.getOffhandItem() == book
              && dragon.isAlive(),
          "One award. Neither book nor dragon is consumed");
    } finally {
      dragon.discard();
      resident.discard();
      leave(keeper);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "hamlet_events")
  public static void witnessesReportHerdLossAndHuntersSettleWithoutPlayers(GameTestHelper test) {
    var level = test.getLevel();
    var hunter = resident(test, true);
    var actor = dragon(test);
    var observer = DragonReputationGameTests.player(level, "LateHunter");
    var ledger = HamletLedger.get(level);
    var home = ledger.community(hunter);
    int oldHunts = home.hunts, oldRaids = home.raids;
    try {
      for (int y = 2; y <= 5; y++) test.setBlock(6, y, 4, Blocks.STONE);
      var hidden = test.spawn(net.minecraft.world.entity.EntityType.SHEEP, 8, 2, 4);
      hidden.hurt(level.damageSources().mobAttack(actor), Float.MAX_VALUE);
      test.assertTrue(
          ledger.live(actor.getUUID(), level.getGameTime()) == null,
          "No hearsay about an unseen kill");
      for (int y = 2; y <= 5; y++) test.setBlock(6, y, 4, Blocks.AIR);
      var sheep = test.spawn(net.minecraft.world.entity.EntityType.SHEEP, 8, 2, 4);
      sheep.hurt(level.damageSources().mobAttack(actor), Float.MAX_VALUE);
      var menu = open(observer, hunter);
      test.assertTrue(
          menu.board().kind() == Kind.LIVESTOCK && menu.clickMenuButton(observer, HUNT),
          "Witness saw a herd loss");
      hunter.hurt(level.damageSources().mobAttack(actor), 2);
      menu.broadcastChanges();
      test.assertTrue(
          menu.board().kind() == Kind.RAID
              && home.raids == oldRaids + 1
              && menu.board().joined() == Route.HUNT,
          "The same incident escalates without charging twice");
      actor.hurt(level.damageSources().mobAttack(hunter), Float.MAX_VALUE);
      menu.broadcastChanges();
      test.assertTrue(
          home.hunts == oldHunts + 1
              && menu.board().pages() == 0
              && observer.getInventory().countItem(Items.EMERALD) == 0,
          "An autonomous hunt counts locally and does not pay a bystander");
    } finally {
      actor.discard();
      hunter.discard();
      leave(observer);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "hamlet_events")
  public static void repeatedOutcomesReshapeOneVillageAndRestockItsMarket(GameTestHelper test) {
    var level = test.getLevel();
    var host = resident(test, false);
    var actor = dragon(test);
    var ledger = new HamletLedger();
    var home = ledger.community(host);
    long now = level.getGameTime();
    try {
      var origin = host.hamlet();
      host.setHamlet(origin.east(300));
      var other = ledger.community(host);
      host.setHamlet(origin);
      ledger.expire(home, now);
      for (int i = 0; i < 3; i++) {
        var raid = ledger.post(home, actor, Kind.RAID, now);
        ledger.lostResident(home);
        test.assertTrue(
            ledger.resolve(raid, Route.HUNT) && !ledger.resolve(raid, Route.MOVE),
            "Only the first outcome counts");
      }
      test.assertTrue(
          home.policy() == HamletPolicy.HUNTERS
              && home.outlook() == -4
              && home.price() > HamletPolicy.HUNTERS.basePrice,
          "Repeated attacks and losses make the hamlet hostile and deplete its stores");
      ledger.expire(home, now + HamletLedger.DAY);
      test.assertTrue(home.stock() < 4, "Restock reflects depleted supplies");
      for (int i = 0; i < 3; i++) {
        ledger.resolve(ledger.post(home, actor, Kind.BOUNDARY, now), Route.MOVE);
        if (i == 0)
          test.assertTrue(
              home.policy() == home.tradition, "A moderate hamlet returns to its original trade");
      }
      ledger.expire(home, now + 2L * HamletLedger.DAY);
      var reloaded = HamletLedger.load(ledger.save(new CompoundTag())).community(host);
      test.assertTrue(
          reloaded.policy() == HamletPolicy.HAVEN
              && reloaded.outlook() == 4
              && reloaded.price() == 2
              && reloaded.stock() == 6
              && reloaded.treaties == 3
              && reloaded.hunts == 3,
          "Relocation restores trade and a lasting policy of coexistence");
      test.assertTrue(
          other.policy() == other.tradition && other.stock() == 4 && other.raids == 0,
          "Another hamlet is unaffected");
      var notice = ledger.post(home, actor, Kind.LEGEND, now);
      notice.defender = UUID.randomUUID();
      notice.lastGuard = now;
      notice.guardedTicks = 210;
      test.assertTrue(
          !notice.guarding(now + 21) && notice.guardedTicks == 0,
          "Unloaded protection cannot keep the player marked");
    } finally {
      host.discard();
      actor.discard();
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "hamlet_events")
  public static void survivorRemembersWhoAvengedTheHousehold(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "Avenger");
    var victim = resident(test, false);
    var survivor = resident(test, false);
    var neighbor = resident(test, false);
    var d = dragon(test);
    var ledger = HamletLedger.get(level);
    long now = level.getGameTime();
    try {
      victim.setHousehold("33,8");
      survivor.setHousehold("33,8");
      neighbor.setHousehold("15,23");
      var child = survivor.getBreedOffspring(level, neighbor);
      var sibling = neighbor.getBreedOffspring(level, survivor);
      child.load(child.saveWithoutId(new CompoundTag()));
      survivor.load(survivor.saveWithoutId(new CompoundTag()));
      test.assertTrue(
          child.isFamilyOf(neighbor)
              && survivor.isFamilyOf(child)
              && child.isFamilyOf(sibling)
              && victim.isFamilyOf(survivor)
              && !survivor.isFamilyOf(neighbor),
          "Households, parents and siblings survive a reload");
      victim.hurt(level.damageSources().mobAttack(d), Float.MAX_VALUE);
      survivor.hurt(level.damageSources().mobAttack(d), 1);
      var restored = HamletLedger.load(ledger.save(new CompoundTag()));
      var claim = restored.live(d.getUUID(), now);
      test.assertTrue(
          claim.kind == Kind.VENGEANCE && survivor.getUUID().equals(claim.bereaved),
          "Subsequent injuries cannot erase the named family's request");
      var menu = open(player, neighbor);
      test.assertTrue(
          menu.board().kind() == Kind.VENGEANCE && menu.clickMenuButton(player, HUNT),
          "The village shares the request");
      d.hurt(level.damageSources().playerAttack(player), Float.MAX_VALUE);
      test.assertTrue(
          player.getInventory().countItem(Items.EMERALD) == 15
              && survivor.getPlayerReputation(player) - neighbor.getPlayerReputation(player) == 10,
          "The bereaved resident remembers a personal debt");
    } finally {
      d.discard();
      victim.discard();
      survivor.discard();
      neighbor.discard();
      leave(player);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "hamlet_events")
  public static void lossAndExpiryAreLocal(GameTestHelper test) {
    var level = test.getLevel();
    var r = resident(test, false);
    var d = dragon(test);
    var ledger = HamletLedger.get(level);
    var village = ledger.community(r);
    int deaths = village.deaths;
    r.hurt(level.damageSources().mobAttack(d), Float.MAX_VALUE);
    var incident = ledger.live(d.getUUID(), level.getGameTime());
    test.assertTrue(
        incident.kind == Kind.LOSS && village.deaths == deaths + 1,
        "A death escalates the same notice");
    test.assertTrue(
        ledger.live(d.getUUID(), incident.expires) == null && village.notices.isEmpty(),
        "Expired subjects leave both indexes");
    var server = new MenuNumbers(4);
    var client = new MenuNumbers(4);
    server.setInt(0, -28965300);
    server.setInt(2, MenuNumbers.fieldId(UUID.fromString("feedbabe-0000-0000-0000-000000000000")));
    for (int i = 0; i < 4; i++) client.set(i, (short) server.get(i));
    test.assertTrue(
        client.getInt(0) == -28965300
            && MenuNumbers.displayId(client.getInt(2)).equals("#feedbabe"),
        "Vanilla signed menu shorts preserve field codes and distant coordinates");
    r.discard();
    d.discard();
    test.succeed();
  }
}
