package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.frontier.Survey;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.sanctuary.Sanctuary;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlacementGameTests {
  public static final class Deny {
    private final BlockPos pos;
    int calls;

    Deny(BlockPos pos) {
      this.pos = pos;
    }

    @SubscribeEvent
    public void check(BlockEvent.EntityPlaceEvent event) {
      if (event.getPos().equals(pos)) {
        ++calls;
        event.setCanceled(true);
      }
    }
  }

  private static InteractionResult use(ServerPlayer player, BlockPos at) {
    var level = player.serverLevel();
    var support = level.isEmptyBlock(at) ? at.below() : at;
    var hit = new BlockHitResult(support.getCenter().add(0, .5, 0), Direction.UP, support, false);
    return player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
  }

  private static void deny(GameTestHelper test, ServerPlayer player, BlockPos pos) {
    var copy = player.getMainHandItem().copy();
    var veto = new Deny(pos);
    MinecraftForge.EVENT_BUS.register(veto);
    try {
      test.assertTrue(
          use(player, pos) == InteractionResult.FAIL && veto.calls == 1,
          "The place listener rejected this placement");
      test.assertTrue(
          ItemStack.matches(copy, player.getMainHandItem()),
          "Keep a single item in hand when denied");
    } finally {
      MinecraftForge.EVENT_BUS.unregister(veto);
    }
  }

  @GameTest(template = "territory", batch = "placement")
  public static void rejectedEggCannotDuplicateOrLeaveAFalseTrail(GameTestHelper test) {
    var level = test.getLevel();
    var pos = test.absolutePos(new BlockPos(5, 3, 4));
    level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
    var player = DragonReputationGameTests.player(level, "EggParcel");
    var nest = GlobalPos.of(level.dimension(), pos.east(3));
    var at = GlobalPos.of(level.dimension(), pos);
    var egg =
        NestEgg.create(nest, DragonSpecies.WYVERN, DragonAppearance.DEFAULT, level.random, true);
    var history = NestHistory.get(level.getServer());
    var hand = InteractionHand.MAIN_HAND;
    try {
      player.setPos(Vec3.atBottomCenterOf(pos.south(2)));
      player.setItemInHand(hand, egg.item());
      NestEggs.take(player, egg);
      deny(test, player, pos);
      test.assertTrue(
          level.isEmptyBlock(pos)
              && level
                  .getEntitiesOfClass(
                      ItemEntity.class,
                      new AABB(pos).inflate(1),
                      e -> e.getItem().is(ModItems.NEST_EGG.get()))
                  .isEmpty(),
          "A rejected placement must not also drop the egg");
      test.assertTrue(
          history.cases(nest).get(egg.id()).placed == null,
          "No stale recovery trail for a rejected placement");
      test.assertTrue(
          use(player, pos).consumesAction()
              && player.getMainHandItem().isEmpty()
              && at.equals(history.cases(nest).get(egg.id()).placed),
          "Only an accepted placement updates the trail");
      var next =
          NestEgg.create(nest, DragonSpecies.WYVERN, DragonAppearance.DEFAULT, level.random, true);
      var second =
          new NestEgg(next.id(), nest, next.species(), egg.shell(), egg.bands(), true, null);
      player.setItemInHand(hand, second.item());
      NestEggs.take(player, second);
      deny(test, player, pos);
      var clutch = (NestClutch) level.getBlockEntity(pos);
      test.assertTrue(
          clutch != null
              && clutch.eggs.size() == 1
              && clutch.eggs.get(0).id().equals(egg.id())
              && history.cases(nest).get(second.id()).placed == null,
          "Stacking rollback restores the original clutch and keeps the second trail clear");
      test.assertTrue(
          use(player, pos).consumesAction()
              && at.equals(history.cases(nest).get(second.id()).placed),
          "A subsequent valid stacking updates the right egg");
      test.succeed();
    } finally {
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
  }

  @GameTest(template = "territory", batch = "placement")
  public static void cancelledSanctuaryNeverCreatesAnAtlasPin(GameTestHelper test) {
    var level = test.getLevel();
    var pos = test.absolutePos(new BlockPos(6, 3, 4));
    level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
    var player = DragonReputationGameTests.player(level, "Architect");
    var survey = Survey.get(level);
    try {
      player.setPos(Vec3.atBottomCenterOf(pos.south(2)));
      player.setItemInHand(
          InteractionHand.MAIN_HAND, new ItemStack(ModItems.SANCTUARY_MARKER.get()));
      deny(test, player, pos);
      test.assertTrue(
          level.isEmptyBlock(pos) && survey.pins(player.getUUID()).isEmpty(),
          "A vetoed sanctuary must leave no map pin or ownership");
      test.assertTrue(
          use(player, pos).consumesAction()
              && player.getMainHandItem().isEmpty()
              && level.getBlockEntity(pos) instanceof Sanctuary post
              && post.belongsTo(player)
              && survey.pins(player.getUUID()).size() == 1,
          "A successful placement assigns the builder and marks the atlas exactly once");
      test.succeed();
    } finally {
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
  }
}
