package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NestEggGameTests {
  @GameTest(template = "empty", batch = "nest_eggs")
  public static void deathAndRecoveryBelongToEachThiefAndEachEgg(GameTestHelper test) {
    var level = test.getLevel();
    var home = GlobalPos.of(level.dimension(), test.absolutePos(BlockPos.ZERO));
    var first =
        NestEgg.create(home, DragonSpecies.DRAKE, DragonAppearance.DEFAULT, level.random, true);
    var second =
        NestEgg.create(home, DragonSpecies.DRAKE, DragonAppearance.DEFAULT, level.random, true);
    var alice = UUID.randomUUID();
    var bob = UUID.randomUUID();
    var history = new NestHistory();
    history.take(first, alice);
    history.take(first, bob);
    history.take(second, alice);
    history = NestHistory.load(history.save(new CompoundTag()));
    test.assertTrue(
        history.wanted(home, alice) && history.wanted(home, bob), "Both thefts survive a save");
    test.assertTrue(
        !history.wanted(GlobalPos.of(Level.NETHER, home.pos()), alice),
        "Hostility belongs to a specific dimension and nest");
    history.died(alice);
    test.assertTrue(history.wanted(home, alice), "Death alone does not release an egg thief");
    history.recovered(first);
    test.assertTrue(
        history.wanted(home, alice) && history.wanted(home, bob),
        "One player's death neither clears another player's case nor an outstanding second egg");
    history.died(bob);
    test.assertTrue(
        !history.wanted(home, bob), "Recovery before death also clears a completed case");
    history = NestHistory.load(history.save(new CompoundTag()));
    history.recovered(second);
    test.assertTrue(
        !history.wanted(home, alice), "Death and recovery survive a restart in either order");
    test.succeed();
  }

  @GameTest(template = "territory", batch = "nest_eggs", timeoutTicks = 280)
  public static void ownerCarriesPlacedStolenEggBackToItsOriginalNest(GameTestHelper test) {
    var level = test.getLevel();
    var center = test.absolutePos(new BlockPos(4, 2, 4));
    var home = GlobalPos.of(level.dimension(), center);
    var egg =
        NestEgg.create(home, DragonSpecies.WYVERN, DragonAppearance.DEFAULT, level.random, true);
    test.assertTrue(NestEggs.place(level, center, egg), "Clutch placed at center");
    var guardian = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 15, 2, 4);
    guardian.setNest(center);
    var other = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 17, 2, 4);
    other.setNest(other.blockPosition());
    var player = DragonReputationGameTests.player(level, "EggCollector");
    var playerId = player.getUUID();
    var pos = Vec3.atBottomCenterOf(center.east());
    player.teleportTo(pos.x, pos.y, pos.z);
    var reputation = DragonReputation.get(level.getServer());
    reputation.adjust(playerId, 100);
    var hit = new BlockHitResult(Vec3.atCenterOf(center), Direction.UP, center, false);
    level.getBlockState(center).use(level, player, InteractionHand.MAIN_HAND, hit);
    test.assertTrue(
        egg.equals(NestEgg.fromItem(player.getMainHandItem())),
        "Picking up the real block preserves its identity and palette");
    test.assertTrue(
        reputation.score(playerId) == 60
            && guardian.getTarget() == player
            && other.getTarget() != player,
        "Only the owning nest overrides high affinity immediately");
    var elsewhere = test.absolutePos(new BlockPos(15, 2, 4));
    var floor =
        new BlockHitResult(
            Vec3.atCenterOf(elsewhere.below()), Direction.UP, elsewhere.below(), false);
    test.assertTrue(
        player
            .getMainHandItem()
            .useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, floor))
            .consumesAction(),
        "The thief can put down the egg");
    var ledger = NestHistory.get(level.getServer());
    test.assertTrue(
        ledger.missing(egg) && ledger.wanted(home, playerId),
        "Placing the egg alone does not count as recovery");
    level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    other.discard();
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    egg.equals(NestEgg.fromItem(guardian.getMainHandItem())),
                    "Guardian physically picked up the original egg"))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    level.getBlockEntity(center) instanceof NestClutch clutch
                        && clutch.eggs.contains(egg),
                    "Guardian carried the egg back to its exact center"))
        .thenExecute(
            () -> {
              test.assertTrue(
                  !ledger.missing(egg) && ledger.wanted(home, playerId),
                  "Recovery alone leaves the surviving thief hostile");
              guardian.discard();
            })
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "nest_eggs")
  public static void emptyNestNeedsTwoAdultsOfOppositeSexForTwoDays(GameTestHelper test) {
    var level = test.getLevel();
    var center = test.absolutePos(new BlockPos(8, 2, 4));
    var a = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 10, 2, 4);
    var b = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 12, 2, 4);
    a.setNest(center);
    b.setNest(center);
    sex(a, true);
    sex(b, true);
    NestEggs.observeFamily(level, a, 0);
    NestEggs.observeFamily(level, a, 48000);
    test.assertTrue(level.isEmptyBlock(center), "A same-sex pair cannot lay eggs");
    sex(b, false);
    b.setGrowthStage(4);
    NestEggs.observeFamily(level, a, 48001);
    test.assertTrue(level.isEmptyBlock(center), "A juvenile is not a breeding adult");
    b.setGrowthStage(5);
    for (int ticks = 0; ticks < NestHistory.LAY_INTERVAL; ticks += 200) {
      NestEggs.observeFamily(level, a, 50000 + ticks);
      NestEggs.observeFamily(level, b, 50000 + ticks);
    }
    test.assertTrue(level.isEmptyBlock(center), "Two adults still count as one clock");
    NestEggs.observeFamily(level, b, 50000 + NestHistory.LAY_INTERVAL);
    test.assertTrue(
        level.getBlockEntity(center) instanceof NestClutch c
            && !c.eggs.isEmpty()
            && c.eggs.size() <= 3,
        "An undisturbed adult pair lays one clutch of up to three");
    var clutch = (NestClutch) level.getBlockEntity(center);
    var home = GlobalPos.of(level.dimension(), center);
    for (int n = clutch.eggs.size(); n < 3; n++)
      test.assertTrue(
          NestEggs.place(
              level,
              center,
              NestEgg.create(home, a.getSpecies(), a.getAppearance(), level.random, true)),
          "A vacant slot accepts a matching egg");
    test.assertTrue(
        !NestEggs.place(
            level,
            center,
            NestEgg.create(home, a.getSpecies(), a.getAppearance(), level.random, true)),
        "Clutch capacity is enforced");
    a.discard();
    b.discard();
    test.succeed();
  }

  private static void sex(DragonAnimal dragon, boolean female) {
    var saved = new CompoundTag();
    dragon.addAdditionalSaveData(saved);
    saved.putBoolean("Female", female);
    dragon.readAdditionalSaveData(saved);
  }

  @GameTest(template = "territory", batch = "nest_eggs")
  public static void stolenEggOverridesAnExistingRidingBond(GameTestHelper test) {
    var level = test.getLevel();
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 6, 2, 4);
    var player = DragonReputationGameTests.player(level, "BondedThief");
    try {
      dragon.setNest(dragon.blockPosition());
      var save = new CompoundTag();
      dragon.addAdditionalSaveData(save);
      var entries = new ListTag();
      var memory = new CompoundTag();
      memory.putUUID("Player", player.getUUID());
      memory.putInt("Trust", 100);
      entries.add(memory);
      save.put("Bonds", entries);
      save.putInt("Hunger", 10);
      dragon.readAdditionalSaveData(save);
      DragonReputation.get(player.server).adjust(player.getUUID(), 100);
      player.setPos(dragon.getX() + 1, dragon.getY(), dragon.getZ());
      player.interactOn(dragon, InteractionHand.MAIN_HAND);
      test.assertTrue(player.getVehicle() == dragon, "Established bond permits riding");
      var home = GlobalPos.of(level.dimension(), dragon.getNest());
      var egg =
          NestEgg.create(home, dragon.getSpecies(), dragon.getAppearance(), level.random, true);
      NestEggs.take(player, egg);
      dragon.aiStep();
      test.assertFalse(player.isPassenger(), "The affected family rejects its rider");
      var food = new ItemStack(Items.BEEF);
      player.setItemInHand(InteractionHand.MAIN_HAND, food);
      player.interactOn(dragon, InteractionHand.MAIN_HAND);
      test.assertTrue(
          food.getCount() == 1
              && dragon.getHunger() == 10
              && DragonReputation.get(player.server).score(player.getUUID()) == 60,
          "A peace offering cannot bypass an egg grudge");
    } finally {
      dragon.discard();
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }
}
