package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonInteractionGameTests {
  @GameTest(template = "territory", batch = "sight")
  public static void careAndOrdersRequireAnOpenPath(GameTestHelper test) {
    var level = test.getLevel();
    var feeder = DragonReputationGameTests.player(level, "FeederView");
    var keeper = DragonReputationGameTests.player(level, "RiderView");
    var d = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 11, 2, 4);
    try {
      d.setGrowthStage(5);
      d.setHunger(15);
      setTrust(d, keeper, 100);
      var rep = DragonReputation.get(level.getServer());
      var food = new ItemStack(Items.BEEF, 2);
      feeder.setItemInHand(InteractionHand.MAIN_HAND, food);
      for (var player : new net.minecraft.server.level.ServerPlayer[] {feeder, keeper}) {
        player.setPos(d.getX() - 3, d.getY(), d.getZ());
        test.assertTrue(
            player.canReach(d, 0) && player.hasLineOfSight(d), "Both players start in reach");
      }
      for (int y = 2; y <= 4; y++) test.setBlock(9, y, 4, Blocks.STONE);
      test.assertFalse(feeder.hasLineOfSight(d), "Solid wall blocks sight");
      feeder.interactOn(d, InteractionHand.MAIN_HAND);
      test.assertTrue(
          food.getCount() == 2
              && d.getHunger() == 15
              && d.trust(feeder.getUUID()) == 0
              && rep.score(feeder.getUUID()) == 0,
          "There is no food or reputation exchange through stone");
      keeper.interactOn(d, InteractionHand.MAIN_HAND);
      test.assertFalse(
          keeper.isPassenger() || d.giveOrder(keeper, DragonOrder.FOLLOW),
          "Cannot mount or issue orders through a wall");
      for (int y = 2; y <= 4; y++) test.setBlock(9, y, 4, Blocks.AIR);
      feeder.interactOn(d, InteractionHand.MAIN_HAND);
      test.assertTrue(
          food.getCount() == 1
              && d.getHunger() == 19
              && d.trust(feeder.getUUID()) > 0
              && rep.score(feeder.getUUID()) == 2,
          "Removing the wall permits feeding without a stale cooldown");
      test.assertTrue(
          d.giveOrder(keeper, DragonOrder.FOLLOW), "Visible companion accepts an order");
    } finally {
      d.discard();
      level.removePlayerImmediately(feeder, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(keeper, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }
}
