package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonBondGameTests;
import io.github.meistermods.dragonous.entity.DragonOrder;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WildsCharmGameTests {
  @GameTest(template = "territory", batch = "passage", timeoutTicks = 400)
  public static void crossingRequiresConsentAndPreservesOneLoadedPack(GameTestHelper test) {
    var source = test.getLevel();
    var wilds = source.getServer().getLevel(DragonNests.DRAGON_WILDS);
    var at = test.absolutePos(new BlockPos(7, 2, 4)).atY(264);
    var chunk = new ChunkPos(at);
    wilds.setChunkForced(chunk.x, chunk.z, true);
    for (var world : List.of(source, wilds)) {
      for (var p : BlockPos.betweenClosed(at.offset(-4, -1, -4), at.offset(4, -1, 4)))
        world.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
    }
    var p = DragonReputationGameTests.player(source, "Pilot");
    p.setPos(Vec3.atBottomCenterOf(at));
    var animal = ModAnimals.type(DragonSpecies.DRAKE).create(source);
    animal.setNoAi(true);
    animal.setGrowthStage(5);
    animal.setHealth(animal.getMaxHealth());
    animal.setPos(Vec3.atBottomCenterOf(at.east(2)));
    var nest = at.north(31);
    animal.setNest(nest);
    source.addFreshEntity(animal);
    DragonBondGameTests.setTrust(animal, p, 100);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.PANNIERS.get()));
    p.interactOn(animal, InteractionHand.MAIN_HAND);
    test.assertTrue(p.containerMenu instanceof ChestMenu, "Real pack");
    p.containerMenu.getSlot(6).set(new ItemStack(Items.DIAMOND, 3));
    p.closeContainer();
    equipCharm(p);
    p.setShiftKeyDown(true);
    travel(p);
    test.assertTrue(p.level() == source && !animal.isRemoved(), "No implicit transport");
    test.assertTrue(animal.giveOrder(p, DragonOrder.FOLLOW), "Partner volunteers");
    var veto =
        new Object() {
          @SubscribeEvent
          public void block(EntityTravelToDimensionEvent event) {
            if (event.getEntity() == p) event.setCanceled(true);
          }
        };
    MinecraftForge.EVENT_BUS.register(veto);
    try {
      travel(p);
    } finally {
      MinecraftForge.EVENT_BUS.unregister(veto);
    }
    test.assertTrue(
        p.level() == source
            && !animal.isRemoved()
            && !p.getOffhandItem().hasTag()
            && wilds.getEntity(animal.getUUID()) == null,
        "Veto leaves one dragon and the unused charm");
    var forbid =
        new Object() {
          @SubscribeEvent
          public void block(EntityJoinLevelEvent event) {
            if (event.getEntity().getUUID().equals(animal.getUUID()) && event.getLevel() == wilds)
              event.setCanceled(true);
          }
        };
    MinecraftForge.EVENT_BUS.register(forbid);
    try {
      travel(p);
    } finally {
      MinecraftForge.EVENT_BUS.unregister(forbid);
    }
    test.assertTrue(
        p.level() == source && !animal.isRemoved() && !p.getOffhandItem().hasTag(),
        "Destination may refuse the dragon");
    test.runAfterDelay(
        25,
        () -> {
          p.setShiftKeyDown(true);
          travel(p);
          test.assertTrue(
              p.level() == wilds
                  && animal.isRemoved()
                  && animal.getRemovalReason() == Entity.RemovalReason.CHANGED_DIMENSION,
              "Cross together");
        });
    // The destination's chunk can be ticking before its asynchronous entity section is visible.
    // Still enforce a finite deadline and run the original cargo and return assertions exactly
    // once.
    test.startSequence()
        .thenIdle(52)
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    wilds.getEntity(animal.getUUID()) != null || test.getTick() >= 380,
                    "Waiting for the destination entity section"))
        .thenExecute(
            () -> {
              try {
                var moved = (DragonAnimal) wilds.getEntity(animal.getUUID());
                test.assertTrue(
                    moved != null
                        && moved.hasPanniers()
                        && moved.getNest().closerThan(moved.blockPosition(), 3)
                        && moved.trust(p.getUUID()) == 100,
                    "Same bonded dragon at temporary home. Moved="
                        + moved
                        + " at "
                        + p.position()
                        + " status="
                        + wilds.getChunkAt(p.blockPosition()).getFullStatus()
                        + " nearby="
                        + wilds.getEntitiesOfClass(
                            DragonAnimal.class, p.getBoundingBox().inflate(10))
                        + (moved == null
                            ? ""
                            : " pack "
                                + moved.hasPanniers()
                                + " nest "
                                + moved.getNest()
                                + " trust "
                                + moved.trust(p.getUUID())));
                p.setShiftKeyDown(true);
                travel(p);
                test.assertTrue(p.level() == source && moved.isRemoved(), "Cross back");
                var returned = (DragonAnimal) source.getEntity(animal.getUUID());
                test.assertTrue(
                    returned != null && returned.getNest().equals(nest) && returned.hasPanniers(),
                    "Original nest restored");
                p.setShiftKeyDown(false);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STRING));
                p.interactOn(returned, InteractionHand.MAIN_HAND);
                test.assertTrue(
                    p.containerMenu instanceof ChestMenu m
                        && m.getSlot(6).getItem().getCount() == 3,
                    "No lost or duplicated cargo");
                p.closeContainer();
                returned.discard();
              } finally {
                p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
                wilds.setChunkForced(chunk.x, chunk.z, false);
              }
            })
        .thenSucceed();
  }

  @GameTest(template = "territory")
  public static void firstVisitUsesTheUnloadedWildsSurface(GameTestHelper test) {
    var origin = test.getLevel();
    var wilds = origin.getServer().getLevel(DragonNests.DRAGON_WILDS);
    var departure = test.absolutePos(BlockPos.ZERO).offset(2048, 0, 2048).atY(200);
    while (wilds.hasChunkAt(departure)) departure = departure.east(32);
    var player = DragonReputationGameTests.player(origin, "FirstVisit");
    try {
      player.setPos(Vec3.atBottomCenterOf(departure));
      equipCharm(player);
      travel(player);
      test.assertTrue(player.level() == wilds, "First use enters the Wilds");
      var arrival = player.blockPosition();
      test.assertTrue(
          Math.abs(arrival.getX() - departure.getX()) <= 16
              && Math.abs(arrival.getZ() - departure.getZ()) <= 16
              && !wilds.containsAnyLiquid(player.getBoundingBox())
              && !wilds
                  .getBlockState(BlockPos.containing(player.position().add(0, -0.001, 0)))
                  .isAir(),
          "Arrived on nearby terrain");
      // A new seed can have trees or water at the anchor. If the column is clear and dry,
      // the very first use must have read its real height before moving to another column.
      var surface = wilds.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, departure);
      var floor = wilds.getBlockState(surface.below());
      if (floor.isFaceSturdy(wilds, surface.below(), Direction.UP)
          && !EntityType.PLAYER.isBlockDangerous(floor)
          && wilds.isEmptyBlock(surface)
          && wilds.isEmptyBlock(surface.above())) {
        test.assertTrue(
            arrival.equals(surface),
            "Expected first available surface " + surface + ", got " + arrival);
      }
    } finally {
      player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory")
  public static void oceanArrivalPrefersShoreAndCanReturn(GameTestHelper test) {
    var origin = test.getLevel();
    var wilds = origin.getServer().getLevel(DragonNests.DRAGON_WILDS);
    var departure = test.absolutePos(new BlockPos(4, 2, 4));
    var top = departure.atY(wilds.getMaxBuildHeight() - 8);
    var shore = top.east(12);
    int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    var original = new HashMap<BlockPos, BlockState>();
    var player = DragonReputationGameTests.player(origin, "OceanTraveller");
    var visitor = DragonReputationGameTests.player(origin, "SecondTraveller");
    try {
      for (var p : BlockPos.betweenClosed(top.offset(-16, -1, -16), top.offset(16, 7, 16))) {
        original.put(p.immutable(), wilds.getBlockState(p));
        wilds.setBlock(
            p,
            p.getY() > top.getY()
                ? Blocks.AIR.defaultBlockState()
                : Blocks.WATER.defaultBlockState(),
            flags);
      }
      wilds.setBlock(shore, Blocks.STONE.defaultBlockState(), flags);
      test.setBlock(new BlockPos(4, 1, 4), Blocks.STONE);
      player.setPos(Vec3.atBottomCenterOf(departure));
      equipCharm(player);
      travel(player);
      test.assertTrue(
          player.level() == wilds && player.blockPosition().equals(shore.above()),
          "Expected dry shore at "
              + shore.above()
              + ", reached "
              + player.level().dimension().location()
              + " "
              + player.blockPosition()
              + ", terrain above shore "
              + wilds.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, shore));
      test.assertTrue(wilds.isEmptyBlock(top.above()), "A reachable shore needs no dirt platform");
      travel(player);
      test.assertTrue(
          player.level() == origin && player.blockPosition().equals(departure),
          "Return trip reaches the saved departure point");
      wilds.setBlock(shore, Blocks.WATER.defaultBlockState(), flags);
      var veto =
          new Object() {
            @SubscribeEvent
            public void cancel(EntityTravelToDimensionEvent event) {
              if (event.getEntity() == player) event.setCanceled(true);
            }
          };
      MinecraftForge.EVENT_BUS.register(veto);
      try {
        travel(player);
        test.assertTrue(
            player.level() == origin && !player.getOffhandItem().hasTag(),
            "Canceled travel leaves the player and charm at home");
        for (var pos : BlockPos.betweenClosed(top.offset(-1, 1, -1), top.offset(1, 1, 1))) {
          test.assertTrue(wilds.isEmptyBlock(pos), "Canceled travel rolls back the dirt");
        }
      } finally {
        MinecraftForge.EVENT_BUS.unregister(veto);
      }
      travel(player);
      test.assertTrue(
          player.level() == wilds && player.blockPosition().equals(top.above(2)),
          "Open ocean allows arrival at the center of a raised platform");
      for (var pos : BlockPos.betweenClosed(top.offset(-2, 1, -2), top.offset(2, 1, 2))) {
        boolean inside =
            Math.abs(pos.getX() - top.getX()) <= 1 && Math.abs(pos.getZ() - top.getZ()) <= 1;
        test.assertTrue(
            wilds.getBlockState(pos).is(inside ? Blocks.DIRT : Blocks.AIR)
                && wilds.getBlockState(pos.below()).is(Blocks.WATER),
            "Exactly nine dirt blocks above undisturbed water");
      }
      test.assertTrue(!wilds.containsAnyLiquid(player.getBoundingBox()), "The player starts dry");
      travel(player);
      test.assertTrue(
          player.level() == origin && player.blockPosition().equals(departure),
          "The same charm returns from an all-water destination");
      var secondDeparture = departure.above(6);
      test.setBlock(new BlockPos(4, 7, 4), Blocks.STONE);
      visitor.setPos(Vec3.atBottomCenterOf(secondDeparture));
      equipCharm(visitor);
      travel(visitor);
      test.assertTrue(
          visitor.level() == wilds
              && visitor.blockPosition().equals(top.above(2))
              && wilds.isEmptyBlock(top.above(3)),
          "A second player reuses the existing platform");
      travel(visitor);
      test.assertTrue(
          visitor.level() == origin
              && visitor.blockPosition().equals(secondDeparture)
              && player.blockPosition().equals(departure),
          "Each charm returns its player to their own departure");
    } finally {
      player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
      visitor.serverLevel().removePlayerImmediately(visitor, Entity.RemovalReason.DISCARDED);
      original.forEach((pos, state) -> wilds.setBlock(pos, state, flags));
    }
    test.succeed();
  }

  private static void equipCharm(ServerPlayer player) {
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.WILDS_CHARM.get()));
  }

  private static void travel(ServerPlayer player) {
    var charm = player.getOffhandItem();
    player.getCooldowns().removeCooldown(charm.getItem());
    player.gameMode.useItem(player, player.serverLevel(), charm, InteractionHand.OFF_HAND);
  }

  private WildsCharmGameTests() {}
}
