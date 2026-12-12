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
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PartnerLandingGameTests {
  @GameTest(template = "territory", batch = "coastal")
  public static void ignoreAnOutcropThatCannotFitBothTravelers(GameTestHelper test) {
    ocean(test, true);
  }

  @GameTest(template = "territory", batch = "coastal")
  public static void legendaryDragonSharesNineDirtBlocks(GameTestHelper test) {
    ocean(test, false);
  }

  private static void ocean(GameTestHelper test, boolean shore) {
    var origin = test.getLevel();
    var world = origin.getServer().getLevel(DragonNests.DRAGON_WILDS);
    var leave = test.absolutePos(new BlockPos(5, 2, 4)).atY(257);
    var sea = leave.atY(world.getMaxBuildHeight() - 9);
    var original = new HashMap<BlockPos, BlockState>();
    int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    var p = DragonReputationGameTests.player(origin, "Coast");
    var dragon = ModAnimals.type(DragonSpecies.DRAGON).create(origin);
    var arrival =
        new Object() {
          DragonAnimal copy;

          @SubscribeEvent
          public void joined(EntityJoinLevelEvent event) {
            if (event.getLevel() == world
                && event.getEntity() instanceof DragonAnimal d
                && d.getUUID().equals(dragon.getUUID())) copy = d;
          }
        };
    MinecraftForge.EVENT_BUS.register(arrival);
    try {
      for (var at : BlockPos.betweenClosed(sea.offset(-16, 0, -16), sea.offset(16, 2, 16))) {
        original.put(at.immutable(), world.getBlockState(at));
        world.setBlock(
            at,
            at.getY() == sea.getY()
                ? Blocks.WATER.defaultBlockState()
                : Blocks.AIR.defaultBlockState(),
            flags);
      }
      if (shore) {
        world.setBlock(sea, Blocks.STONE.defaultBlockState(), flags);
        for (var at : BlockPos.betweenClosed(sea.offset(10, 0, -2), sea.offset(14, 0, 2)))
          world.setBlock(at, Blocks.GRASS_BLOCK.defaultBlockState(), flags);
      }
      p.setPos(Vec3.atBottomCenterOf(leave));
      dragon.setNoAi(true);
      dragon.setGrowthStage(shore ? 5 : 7);
      dragon.setHealth(dragon.getMaxHealth());
      dragon.setPos(Vec3.atBottomCenterOf(leave.east(2)));
      dragon.setNest(leave);
      origin.addFreshEntity(dragon);
      DragonBondGameTests.setTrust(dragon, p, 100);
      p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WILDS_CHARM.get()));
      p.setShiftKeyDown(true);
      test.assertTrue(
          dragon.giveOrder(p, DragonOrder.FOLLOW) && dragon.canTravelWith(p), "Partner ready");
      p.gameMode.useItem(p, origin, p.getMainHandItem(), InteractionHand.MAIN_HAND);
      test.assertTrue(
          p.level() == world && dragon.isRemoved() && arrival.copy != null,
          shore
              ? "Find a shared shore beyond a one-block rock"
              : "Share the small platform even at stage seven");
      var other = arrival.copy;
      var floor = shore ? Blocks.GRASS_BLOCK : Blocks.DIRT;
      test.assertTrue(
          world.getBlockState(p.blockPosition().below()).is(floor)
              && world.getBlockState(other.blockPosition().below()).is(floor)
              && !p.getBoundingBox().intersects(other.getBoundingBox())
              && !world.containsAnyLiquid(other.getBoundingBox()),
          "Dry, separate arrival spots");
      long dirt =
          original.keySet().stream().filter(at -> world.getBlockState(at).is(Blocks.DIRT)).count();
      test.assertTrue(dirt == (shore ? 0 : 9), "Build one small platform only when needed");
    } finally {
      MinecraftForge.EVENT_BUS.unregister(arrival);
      if (!dragon.isRemoved()) dragon.discard();
      if (arrival.copy != null) arrival.copy.discard();
      p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
      original.forEach((pos, state) -> world.setBlock(pos, state, flags));
    }
    test.succeed();
  }
}
