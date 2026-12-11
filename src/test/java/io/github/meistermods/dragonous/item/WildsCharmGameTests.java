package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WildsCharmGameTests {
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
