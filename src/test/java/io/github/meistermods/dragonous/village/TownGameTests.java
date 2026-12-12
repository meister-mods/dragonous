package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.frontier.JournalMenu;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TownGameTests {
  // Gradle reuses its GameTest world across invocations. Isolate each synchronous scenario
  // from existing routes and put the original ledger back before the next server tick.
  private static HamletLedger isolate(ServerLevel w) {
    var existing = HamletLedger.get(w);
    w.getDataStorage().set(HamletLedger.DATA_NAME, new HamletLedger());
    return existing;
  }

  private static void leave(ServerPlayer p) {
    p.closeContainer();
    p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
  }

  private static void give(ServerPlayer p, Item item, int n) {
    p.getInventory().add(new ItemStack(item, n));
  }

  private static void plot(ServerLevel w, BlockPos at) {
    for (int x = -3; x <= 3; x++)
      for (int z = -3; z <= 3; z++) {
        w.setBlockAndUpdate(at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        for (int y = 0; y <= 9; y++)
          w.setBlockAndUpdate(at.offset(x, y, z), Blocks.AIR.defaultBlockState());
      }
  }

  private static HamletResident settle(ServerLevel w, BlockPos at, HamletOccupation job) {
    var r = ModResidents.RESIDENT.get().create(w);
    r.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
    r.setOccupation(job);
    r.setHamlet(at);
    r.setNoAi(true);
    w.addFreshEntity(r);
    return r;
  }

  private static BlockPos origin(GameTestHelper test, int y) {
    var p = test.absolutePos(new BlockPos(5, 1, 5));
    return new BlockPos(p.getX(), y, p.getZ());
  }

  public record Veto(ServerPlayer builder) {
    @SubscribeEvent
    public void deny(BlockEvent.EntityMultiPlaceEvent event) {
      if (event.getEntity() == builder) event.setCanceled(true);
    }
  }

  public record Settlers(BlockPos town, List<HamletResident> people) {
    @SubscribeEvent
    public void enter(EntityJoinLevelEvent event) {
      if (event.getEntity() instanceof HamletResident resident && town.equals(resident.hamlet()))
        people.add(resident);
    }
  }

  @GameTest(template = "territory", batch = "building")
  public static void improvementsCommitOnceWithOneSpecialist(GameTestHelper test) {
    var w = test.getLevel();
    var p = DragonReputationGameTests.player(w, "Planner");
    var at = origin(test, 211);
    var r = settle(w, at, HamletOccupation.FARMER);
    var prior = isolate(w);
    var ledger = HamletLedger.get(w);
    var home = ledger.community(r);
    var jobs =
        new HamletOccupation[] {
          HamletOccupation.MASON, HamletOccupation.CARTOGRAPHER, HamletOccupation.APOTHECARY
        };
    try {
      for (int i = 0; i < 3; i++) {
        var table = at.east(7 + i * 9);
        plot(w, table);
        p.setPos(table.getX() + .5, table.getY(), table.getZ() + 3.5);
        w.setBlockAndUpdate(table, Blocks.CRAFTING_TABLE.defaultBlockState());
        home.grow(home.goal() - home.progress);
        var first = i == 0 ? Items.OAK_PLANKS : Items.STONE_BRICKS;
        var second = i == 0 ? Items.WHITE_WOOL : i == 1 ? Items.GLASS : Items.COPPER_BLOCK;
        int count = 16 << i;
        give(p, first, count);
        TownWorks.build(p, table);
        test.assertTrue(
            home.tier == i + 1 && p.getInventory().countItem(first) == count,
            "Both materials required");
        give(p, second, 4);
        if (i == 0) {
          var protectedBlock = table.west(2).north();
          w.setBlockAndUpdate(protectedBlock, Blocks.CHEST.defaultBlockState());
          TownWorks.build(p, table);
          test.assertTrue(w.getBlockState(protectedBlock).is(Blocks.CHEST), "No overwriting");
          w.setBlockAndUpdate(protectedBlock, Blocks.AIR.defaultBlockState());
          var veto = new Veto(p);
          MinecraftForge.EVENT_BUS.register(veto);
          try {
            TownWorks.build(p, table);
            TownWorks.build(p, table);
          } finally {
            MinecraftForge.EVENT_BUS.unregister(veto);
          }
          test.assertTrue(
              w.isEmptyBlock(protectedBlock)
                  && w.isEmptyBlock(table.above(4))
                  && home.tier == 1
                  && p.getInventory().countItem(first) == count,
              "Veto rolls back blocks and price");
        }
        TownWorks.build(p, table);
        test.assertTrue(
            home.tier == i + 1 && p.getInventory().countItem(first) == count,
            "Explicit confirmation");
        var result = TownWorks.build(p, table);
        test.assertTrue(
            home.tier == i + 2
                && p.getInventory().countItem(first) == 0
                && p.getInventory().countItem(second) == 0,
            "Paid and built tier " + (i + 2) + " got " + result);
        final var job = jobs[i];
        var people =
            w.getEntitiesOfClass(
                HamletResident.class,
                new AABB(table).inflate(4),
                x -> x.occupation() == job && at.equals(x.hamlet()));
        test.assertTrue(people.size() == 1, "Exactly one new " + job);
        test.assertTrue(
            w.getBlockState(table).is(Blocks.CRAFTING_TABLE)
                && !w.isEmptyBlock(table.above(i == 0 ? 4 : i == 1 ? 7 : 8)),
            "Project surrounds table");
      }
      TownWorks.report(p, ledger, home);
      test.assertTrue(
          p.containerMenu instanceof JournalMenu menu
              && menu.data.view() == JournalMenu.View.TOWN
              && menu.data.entries().size() == 6,
          "Civic report");
      var copy = HamletLedger.load(ledger.save(new CompoundTag())).at(at);
      test.assertTrue(
          copy.tier == 4 && copy.progress == 12 && copy.refreshedStock() > 4, "Citadel persists");
      test.succeed();
    } finally {
      w.getDataStorage().set(HamletLedger.DATA_NAME, prior);
      leave(p);
      for (var resident :
          w.getEntitiesOfClass(
              HamletResident.class, new AABB(at).inflate(36), x -> at.equals(x.hamlet())))
        resident.discard();
    }
  }

  @GameTest(template = "territory", batch = "building")
  public static void tradeGrowsIntoAnEmbargoAndNegotiatedPeace(GameTestHelper test) {
    var w = test.getLevel();
    var one = DragonReputationGameTests.player(w, "Courier");
    var two = DragonReputationGameTests.player(w, "Envoy");
    var start = origin(test, 139);
    var end = start.east(112);
    plot(w, start);
    plot(w, end);
    for (var direction : Direction.Plane.HORIZONTAL) plot(w, end.relative(direction, 16));
    var first = settle(w, start, HamletOccupation.FARMER);
    var second = settle(w, end, HamletOccupation.HUNTER);
    one.setPos(first.position().add(2, 0, 0));
    two.setPos(second.position().add(2, 0, 0));
    var prior = isolate(w);
    var ledger = HamletLedger.get(w);
    var a = ledger.community(first);
    var b = ledger.community(second);
    var routes = ledger.roads;
    try {
      routes.travel(one, first);
      routes.travel(two, second);
      test.assertTrue(routes.between(a, b) == null, "Departures are personal");
      give(one, Items.BREAD, 4);
      one.setPos(second.position().add(2, 0, 0));
      routes.travel(one, second);
      var road = routes.between(a, b);
      test.assertTrue(
          road != null && a.links == 1 && b.links == 1 && a.progress == 2 && b.progress == 2,
          "Shared road and progress");
      give(two, Items.BREAD, 8);
      routes.travel(two, first);
      test.assertTrue(
          two.getInventory().countItem(Items.BREAD) == 8 && a.progress == 2,
          "No repeated payout from opposite end");
      long today = w.getGameTime();
      a.tier = 2;
      routes.tick(w, a, today + HamletLedger.DAY);
      routes.tick(w, b, today + HamletLedger.DAY);
      test.assertTrue(
          a.progress == 3 && b.progress == 3 && a.festivalUntil > today,
          "One shared daily exchange and festival");
      routes.dispute(w, a, 2);
      test.assertTrue(
          road.state() == TradeRoutes.State.EMBARGO && a.links == 0 && b.blocked == 1,
          "Trade stops");
      var reloaded = HamletLedger.load(ledger.save(new CompoundTag()));
      test.assertTrue(
          reloaded.roads.between(reloaded.at(start), reloaded.at(end)).state()
                  == TradeRoutes.State.EMBARGO
              && reloaded.at(start).blocked == 1,
          "Shared state survives reload");
      routes.tick(w, b, today + 2L * HamletLedger.DAY);
      test.assertTrue(TradeRoutes.enemies(w, start, end), "Prolonged embargo starts war");
      long due = road.nextPatrol;
      routes.tick(w, a, due);
      routes.tick(w, b, due + 1);
      test.assertTrue(
          road.nextPatrol >= due + HamletLedger.DAY,
          "An empty border cannot prevent a patrol at the other end of the road");
      var visitors =
          w.getEntitiesOfClass(
              HamletResident.class, new AABB(end).inflate(32), x -> end.equals(x.patrolTarget()));
      test.assertTrue(
          visitors.size() == 1
              && TownWorks.adversaries(second, visitors.get(0))
              && TownWorks.adversaries(visitors.get(0), second),
          "Rival hunters face each other");
      var attacker = visitors.get(0);
      attacker.setPos(second.position().add(0, 0, 2));
      int reputation = second.getPlayerReputation(one);
      int bounty = one.getInventory().countItem(Items.EMERALD);
      attacker
          .getBrain()
          .setMemory(
              MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES,
              new NearestVisibleLivingEntities(attacker, List.of(second)));
      test.assertTrue(
          attacker.hurt(w.damageSources().playerAttack(one), 200) && !attacker.isAlive(),
          "Player defends the town");
      test.assertTrue(
          one.getInventory().countItem(Items.EMERALD) == bounty + 3
              && second.getPlayerReputation(one) == reputation,
          "Locals recognise their defender instead of reporting a murder");
      give(two, Items.GOLDEN_APPLE, 1);
      routes.travel(two, first);
      test.assertTrue(
          two.getInventory().countItem(Items.GOLDEN_APPLE) == 1, "Peace offering requires consent");
      two.setShiftKeyDown(true);
      routes.travel(two, first);
      test.assertTrue(
          !TownWorks.atWar(visitors.get(0))
              && b.links == 1
              && a.blocked == 0
              && two.getInventory().countItem(Items.GOLDEN_APPLE) == 0
              && two.getInventory().countItem(Items.BREAD) == 0,
          "Agreement calls off patrol and consumes supplies once");
      test.succeed();
    } finally {
      for (var visitor :
          w.getEntitiesOfClass(
              HamletResident.class, new AABB(end).inflate(32), x -> end.equals(x.patrolTarget())))
        visitor.discard();
      w.getDataStorage().set(HamletLedger.DATA_NAME, prior);
      first.discard();
      second.discard();
      leave(one);
      leave(two);
    }
  }

  @GameTest(template = "territory", batch = "building")
  public static void settlersRequireABellTwoBedsAndConfirmation(GameTestHelper test) {
    var w = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    var bell = new BlockPos(329, 268, -503);
    // The test structure lives in the Overworld. Wait for the far side's entity index as a real
    // visitor would.
    var chunk = new ChunkPos(bell);
    w.setChunkForced(chunk.x, chunk.z, true);
    w.getChunkAt(bell);
    test.runAfterDelay(
        30,
        () -> {
          try {
            verifyCharter(test, w, bell);
          } finally {
            w.setChunkForced(chunk.x, chunk.z, false);
          }
        });
  }

  private static void verifyCharter(GameTestHelper test, ServerLevel w, BlockPos bell) {
    var p = DragonReputationGameTests.player(w, "Founder");
    var prior = isolate(w);
    var settlers = new Settlers(bell, new ArrayList<>());
    MinecraftForge.EVENT_BUS.register(settlers);
    try {
      plot(w, bell);
      p.setPos(bell.getX() + .5, bell.getY(), bell.getZ() + 2.5);
      w.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
      give(p, Items.BREAD, 12);
      give(p, Items.EMERALD, 8);
      TownWorks.charter(p, bell);
      test.assertTrue(
          HamletLedger.get(w).at(bell) == null && p.getInventory().countItem(Items.BREAD) == 12,
          "No beds");
      for (int dx : new int[] {-2, 2}) {
        var foot = bell.offset(dx, 0, 0);
        var bed = Blocks.RED_BED.defaultBlockState();
        w.setBlock(foot, bed, 2);
        w.setBlock(
            foot.relative(bed.getValue(BedBlock.FACING)),
            bed.setValue(BedBlock.PART, BedPart.HEAD),
            2);
      }
      TownWorks.charter(p, bell);
      test.assertTrue(p.getInventory().countItem(Items.EMERALD) == 8, "First use is a quote");
      var answer = TownWorks.charter(p, bell);
      var home = HamletLedger.get(w).at(bell);
      test.assertTrue(
          home != null && home.charter && p.getInventory().countItem(Items.EMERALD) == 0,
          "Settlers arrived " + answer);
      TownWorks.charter(p, bell);
      test.assertTrue(
          settlers.people().size() == 2, "Expected two settlers, got " + settlers.people().size());
      for (var r : settlers.people()) {
        test.assertTrue(
            r.isAddedToWorld()
                && r.isAlive()
                && bell.closerToCenterThan(r.position(), 6)
                && r.hamlet().equals(bell),
            "Settler added at the site " + r);
      }
      test.succeed();
    } finally {
      MinecraftForge.EVENT_BUS.unregister(settlers);
      for (var r : settlers.people()) r.discard();
      w.getDataStorage().set(HamletLedger.DATA_NAME, prior);
      leave(p);
    }
  }
}
