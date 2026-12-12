package io.github.meistermods.dragonous.nest;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonCombatTraits;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.entity.DragonPart;
import io.github.meistermods.dragonous.entity.DragonPattern;
import io.github.meistermods.dragonous.entity.DragonPersonality;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.item.DragonBookMenu;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.sanctuary.Sanctuary;
import java.util.BitSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NestEggGameTests {
  @GameTest(template = "territory", batch = "nest_eggs")
  public static void aReturnedEggWaitsForFamilyWithoutDelayingItsSiblings(GameTestHelper test) {
    var level = test.getLevel();
    var pos = test.absolutePos(new BlockPos(8, 2, 4));
    // Check the block tick before the newly hatched family member can confirm the delivery.
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    Math.floorMod(level.getGameTime() + pos.asLong(), 20) == 0,
                    "Waiting for the incubation tick"))
        .thenExecute(
            () -> {
              var home = GlobalPos.of(level.dimension(), pos);
              var first =
                  NestEgg.create(
                      home, DragonSpecies.DRAKE, DragonAppearance.DEFAULT, level.random, true);
              var returned =
                  new NestEgg(
                      first.id(),
                      home,
                      first.species(),
                      first.shell(),
                      first.bands(),
                      true,
                      null,
                      NestEgg.HATCH_SECONDS,
                      null);
              var sibling =
                  new NestEgg(
                      UUID.randomUUID(),
                      home,
                      first.species(),
                      first.shell(),
                      first.bands(),
                      true,
                      null,
                      NestEgg.HATCH_SECONDS - 1,
                      null);
              var history = NestHistory.get(level.getServer());
              history.take(returned, UUID.randomUUID());
              history.displaced(returned, home);
              var delivery = history.cases(home).get(returned.id());
              delivery.courier = UUID.randomUUID();
              delivery.delivered = true;
              delivery.due = level.getGameTime() + 24000;
              test.assertTrue(
                  NestEggs.place(level, pos, returned) && NestEggs.place(level, pos, sibling),
                  "Two eggs at the home nest");
              var clutch = (NestClutch) level.getBlockEntity(pos);
              NestClutch.tick(level, pos, clutch.getBlockState(), clutch);
              var children =
                  level.getEntitiesOfClass(
                      DragonAnimal.class, new AABB(pos).inflate(5), d -> d.getNest().equals(pos));
              test.assertTrue(
                  children.size() == 1
                      && clutch.eggs.size() == 1
                      && clutch.eggs.get(0).id().equals(returned.id()),
                  "Only the courier's egg waits for family");
              test.assertTrue(
                  NestRecovery.awaitingFamily(level, returned),
                  "Its sibling hatching does not confirm the delivery");
              children.forEach(Entity::discard);
            })
        .thenSucceed();
  }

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
            () -> {
              var carried = NestEgg.fromItem(guardian.getMainHandItem());
              test.assertTrue(
                  carried != null && egg.id().equals(carried.id()),
                  "Guardian physically picked up the original egg");
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    level.getBlockEntity(center) instanceof NestClutch clutch
                        && clutch.eggs.stream()
                            .anyMatch(returned -> returned.id().equals(egg.id())),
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

  @GameTest(template = "territory", batch = "nest_eggs", timeoutTicks = 150)
  public static void hatcheryHelpsOnlyAnEggEntrustedToItsKeeper(GameTestHelper test) {
    var w = test.getLevel();
    var owner = DragonReputationGameTests.player(w, "BroodKeeper");
    var pos = test.absolutePos(new BlockPos(10, 2, 4));
    var station = pos.below().east(2);
    w.setBlockAndUpdate(station, ModItems.SANCTUARY_MARKER.get().defaultBlockState());
    Sanctuary.at(w, station).claim(owner);
    w.setBlockAndUpdate(pos.below(), Blocks.HONEYCOMB_BLOCK.defaultBlockState());
    var home = GlobalPos.of(w.dimension(), pos);
    var ward =
        NestEgg.create(home, DragonSpecies.DRAKE, DragonAppearance.DEFAULT, w.random, true)
            .entrustedTo(owner.getUUID());
    var visitor =
        NestEgg.create(home, DragonSpecies.DRAKE, DragonAppearance.DEFAULT, w.random, true)
            .entrustedTo(UUID.randomUUID());
    var wild = NestEgg.create(home, DragonSpecies.DRAKE, DragonAppearance.DEFAULT, w.random, true);
    for (var egg : List.of(ward, visitor))
      test.assertTrue(NestEggs.place(w, pos, egg), "Egg placement");
    var other = pos.east(4);
    w.setBlockAndUpdate(other.below(), Blocks.HONEYCOMB_BLOCK.defaultBlockState());
    test.assertTrue(
        NestEggs.place(w, other, wild), "Wild and entrusted eggs occupy separate clutches");
    var unmanaged = (NestClutch) w.getBlockEntity(other);
    var clutch = (NestClutch) w.getBlockEntity(pos);
    clutch.load(clutch.saveWithoutMetadata());
    test.succeedWhen(
        () -> {
          test.assertTrue(clutch.eggs.get(0).incubationSeconds() == 2, "Accelerated incubation");
          test.assertTrue(
              clutch.eggs.get(1).incubationSeconds() == 1
                  && unmanaged.eggs.get(0).incubationSeconds() == 1,
              "Normal rate for another keeper's and wild eggs");
          w.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
        });
  }

  @GameTest(template = "territory", batch = "nest_eggs", timeoutTicks = 150)
  public static void placedEggsIncubateSeparatelyAndHatchWithoutAPlayer(GameTestHelper test) {
    var level = test.getLevel();
    var pos = test.absolutePos(new BlockPos(8, 2, 4));
    var home = GlobalPos.of(level.dimension(), pos.west(32));
    var egg =
        NestEgg.create(home, DragonSpecies.DRAKE, DragonAppearance.DEFAULT, level.random, true);
    var data = egg.save();
    data.putInt("IncubationSeconds", NestEgg.HATCH_SECONDS - 1);
    var older = NestEgg.fromItem(ItemStack.of(NestEgg.read(data).item().save(new CompoundTag())));
    var younger = NestEgg.create(home, egg.species(), DragonAppearance.DEFAULT, level.random, true);
    var thief = UUID.randomUUID();
    var history = NestHistory.get(level.getServer());
    history.take(older, thief);
    NestEggs.place(level, pos, older);
    history.displaced(older, GlobalPos.of(level.dimension(), pos));
    NestEggs.place(level, pos, younger);
    level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
    var clutch = (NestClutch) level.getBlockEntity(pos);
    test.startSequence()
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    clutch.eggs.get(0).incubationSeconds() == NestEgg.HATCH_SECONDS,
                    "Loaded block ticker incubates the eggs"))
        .thenExecute(
            () -> {
              test.assertTrue(
                  clutch.eggs.size() == 2 && clutch.eggs.get(1).incubationSeconds() == 1,
                  "Blocked egg keeps its progress independently of the fresh egg");
              clutch.load(clutch.saveWithoutMetadata());
              level.removeBlock(pos.above(), false);
            })
        .thenWaitUntil(
            () -> test.assertTrue(clutch.eggs.size() == 1, "Mature egg hatches as space clears"))
        .thenExecute(
            () -> {
              var babies = level.getEntitiesOfClass(DragonAnimal.class, new AABB(pos).inflate(3));
              test.assertTrue(
                  babies.size() == 1
                      && babies.get(0).getGrowthStage() == 1
                      && babies.get(0).getSpecies() == egg.species()
                      && babies.get(0).getNest().equals(pos),
                  "One stage-one Drake is born at the new home");
              test.assertTrue(clutch.eggs.get(0).id().equals(younger.id()), "Younger egg remains");
              history.died(thief);
              test.assertTrue(
                  !history.missing(older) && history.wanted(home, thief),
                  "Natural hatching retains the theft grudge");
              babies.get(0).discard();
            })
        .thenSucceed();
  }

  @GameTest(template = "territory", batch = "nest_eggs")
  public static void crowdedNestWaitsBeforeLayingAndFillsOnlyItsVacancies(GameTestHelper test) {
    var level = test.getLevel();
    var center = test.absolutePos(new BlockPos(8, 2, 4));
    var family = new DragonAnimal[8];
    for (int i = 0; i < family.length; i++) {
      var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 5 + i, 2, 4);
      dragon.setNest(center);
      dragon.setFemale(i == 0);
      dragon.setGrowthStage(i < 2 ? DragonAnimal.ADULT_STAGE : 1);
      family[i] = dragon;
    }
    for (int tick = 0; tick <= NestHistory.LAY_INTERVAL; tick += 200)
      NestEggs.observeFamily(level, family[0], tick);
    test.assertTrue(level.getBlockEntity(center) == null, "A full nest waits");
    family[7].discard();
    for (int tick = 0; tick <= NestHistory.LAY_INTERVAL; tick += 200)
      NestEggs.observeFamily(level, family[0], NestHistory.LAY_INTERVAL + 200 + tick);
    test.assertTrue(
        level.getBlockEntity(center) instanceof NestClutch c && c.eggs.size() == 1,
        "One vacancy allows one new egg");
    for (var dragon : family) dragon.discard();
    test.succeed();
  }

  private static DragonPersonality temperament(int... scores) {
    var tag = new CompoundTag();
    tag.putIntArray("Temperament", scores);
    return DragonPersonality.read(tag);
  }

  @GameTest(template = "empty", batch = "nest_eggs")
  public static void offspringRollEveryWholeScoreWithinTenPercentOfTheParentRange(
      GameTestHelper test) {
    var mother = temperament(50, 70, 1, 99, 47, 28);
    var father = temperament(70, 50, 31, 69, 47, 9);
    int[] lower = {48, 48, 0, 66, 47, 8};
    int[] upper = {72, 72, 34, 100, 47, 29};
    var traits = DragonPersonality.Trait.values();
    var seen = new BitSet[traits.length];
    for (var trait : traits) seen[trait.ordinal()] = new BitSet();
    var random = RandomSource.create(4126L);
    for (int i = 0; i < 1024; i++) {
      var child = DragonPersonality.inherit(mother, father, random);
      for (var trait : traits) seen[trait.ordinal()].set(child.value(trait));
    }
    for (var trait : traits) {
      int index = trait.ordinal();
      var expected = new BitSet();
      expected.set(lower[index], upper[index] + 1);
      test.assertTrue(seen[index].equals(expected), "Expected every score in range for " + trait);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "nest_eggs")
  public static void laidEggCarriesBothParentsThroughInventoryAndHatching(GameTestHelper test) {
    var level = test.getLevel();
    var center = test.absolutePos(new BlockPos(4, 2, 4));
    var hatch = test.absolutePos(new BlockPos(16, 2, 4));
    var mother = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 5, 2, 4);
    var father = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 6, 2, 4);
    mother.setFemale(true);
    father.setFemale(false);
    mother.setNest(center);
    father.setNest(center);
    var a =
        new DragonAppearance(
            DragonPalette.TIDE, DragonPalette.JADE, DragonPalette.AMBER, DragonPattern.JAGUAR);
    var b =
        new DragonAppearance(
            DragonPalette.AMBER, DragonPalette.TIDE, DragonPalette.JADE, DragonPattern.FERN);
    mother.setAppearance(a);
    father.setAppearance(b);
    mother.setPersonality(temperament(50, 70, 50, 70, 50, 70));
    father.setPersonality(temperament(70, 50, 70, 50, 70, 50));
    var traits = new CompoundTag();
    traits.putIntArray("CombatTraits", new int[] {50, 70, 47, 99, 1, 50, 70, 50, 70});
    mother.setCombatTraits(DragonCombatTraits.read(traits, mother.getUUID()));
    traits.putIntArray("CombatTraits", new int[] {70, 50, 47, 69, 31, 70, 50, 70, 50});
    father.setCombatTraits(DragonCombatTraits.read(traits, father.getUUID()));
    for (int tick = 0; tick <= NestHistory.LAY_INTERVAL; tick += 200)
      NestEggs.observeFamily(level, father, tick);
    var player = DragonReputationGameTests.player(level, "HatchKeeper");
    try {
      var clutch = (NestClutch) level.getBlockEntity(center);
      var laid = clutch.eggs.get(clutch.eggs.size() - 1);
      test.assertTrue(
          laid.parents().mother().id().equals(mother.getUUID())
              && laid.parents().father().id().equals(father.getUUID()),
          "Actual mother and father of this egg");
      test.assertTrue(
          laid.parents().mother().appearance().equals(a)
              && laid.parents().father().appearance().equals(b)
              && laid.parents().mother().temperament().equals(mother.getPersonality())
              && laid.parents().father().temperament().equals(father.getPersonality())
              && laid.parents().mother().combat().equals(mother.getCombatTraits())
              && laid.parents().father().combat().equals(father.getCombatTraits()),
          "Both complete snapshots are frozen at laying");
      var registry = DragonReputation.get(level.getServer());
      registry.adjust(player.getUUID(), 100);
      player.setPos(Vec3.atBottomCenterOf(center.east()));
      clickEgg(level, center, player);
      var stack = ItemStack.of(player.getMainHandItem().save(new CompoundTag()));
      test.assertTrue(
          laid.equals(NestEgg.fromItem(stack)),
          "The egg retains its identity and parents through pickup and inventory serialization");
      player.setItemInHand(InteractionHand.MAIN_HAND, stack);
      level.setBlockAndUpdate(hatch.below(), Blocks.STONE.defaultBlockState());
      var floor =
          new BlockHitResult(Vec3.atCenterOf(hatch.below()), Direction.UP, hatch.below(), false);
      player.setPos(Vec3.atBottomCenterOf(hatch.east()));
      stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, floor));
      var moved = (NestClutch) level.getBlockEntity(hatch);
      moved.load(moved.saveWithoutMetadata());
      test.assertTrue(moved.eggs.get(0).equals(laid), "Block entity round-trip preserves the egg");
      // A parent can change or leave the loaded area after laying.
      father.discard();
      mother.setAppearance(b);
      level.setBlockAndUpdate(hatch.above(), Blocks.STONE.defaultBlockState());
      player.setShiftKeyDown(true);
      clickEgg(level, hatch, player);
      test.assertTrue(moved.eggs.size() == 1, "Blocked hatch keeps the egg intact");
      level.removeBlock(hatch.above(), false);
      clickEgg(level, hatch, player);
      clickEgg(level, hatch, player);
      var babies = level.getEntitiesOfClass(DragonAnimal.class, new AABB(hatch).inflate(2));
      test.assertTrue(
          babies.size() == 1 && level.isEmptyBlock(hatch),
          "Exactly one hatchling consumes exactly one egg");
      var child = babies.get(0);
      test.assertTrue(
          child.getGrowthStage() == 1
              && child.getSpecies() == DragonSpecies.WYVERN
              && child.getNest().equals(hatch),
          "A stage-one Wyvern settles where it hatched");
      for (var part : DragonPart.values())
        test.assertTrue(
            child.getAppearance().palette(part) == a.palette(part)
                || child.getAppearance().palette(part) == b.palette(part),
            "The child's palette comes from a parent");
      test.assertTrue(
          child.getAppearance().pattern() == a.pattern()
              || child.getAppearance().pattern() == b.pattern(),
          "Pattern inherited");
      for (var trait : DragonPersonality.Trait.values()) {
        int value = child.getPersonality().value(trait);
        test.assertTrue(
            value >= 48 && value <= 72, "Hatchling inherits the egg's range for " + trait);
      }
      child.getCombatTraits().writeTo(traits);
      int[] scores = traits.getIntArray("CombatTraits");
      int[] lows = {48, 48, 47, 66, 0, 48, 48, 48, 48};
      int[] highs = {72, 72, 47, 100, 34, 72, 72, 72, 72};
      for (int i = 0; i < scores.length; i++)
        test.assertTrue(
            scores[i] >= lows[i] && scores[i] <= highs[i],
            "Combat score inherited from the stored parents");
      test.assertTrue(
          NestEggs.isWanted(mother, player) && !NestEggs.isWanted(child, player),
          "Before meeting only the family remembers the theft");
      child.family().meetFamily(level, child);
      test.assertFalse(NestEggs.isWanted(child, player), "No remote transmission");
      var visitor = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 16, 2, 5);
      visitor.setNest(hatch.south(20));
      child.family().meetFamily(level, child);
      test.assertFalse(
          NestEggs.isWanted(child, player), "A nearby stranger cannot reveal the family grudge");
      visitor.discard();
      var history = NestHistory.get(level.getServer());
      history.died(player.getUUID());
      history.recovered(laid);
      test.assertTrue(
          NestEggs.isWanted(mother, player) && !history.missing(laid),
          "Hatching a stolen egg leaves a permanent grudge but ends egg searches");
      mother.moveTo(child.getX() + 2, child.getY(), child.getZ());
      var thirdParty = UUID.randomUUID();
      var local =
          NestEgg.create(
              GlobalPos.of(level.dimension(), hatch),
              child.getSpecies(),
              child.getAppearance(),
              level.random,
              true);
      history.take(local, thirdParty);
      child.family().meetFamily(level, child);
      test.assertTrue(
          NestEggs.isWanted(child, player) && mother.family().remembers(history, thirdParty),
          "The meeting shares actual unresolved thefts both ways");
      test.assertTrue(
          registry.score(player.getUUID()) == 60 && child.trust(player.getUUID()) == 0,
          "Meeting changes neither global affinity nor individual trust");
      var reloaded = ModAnimals.type(child.getSpecies()).create(level);
      reloaded.load(child.saveWithoutId(new CompoundTag()));
      test.assertTrue(
          reloaded.getAppearance().equals(child.getAppearance())
              && reloaded.getPersonality().equals(child.getPersonality())
              && NestEggs.isWanted(reloaded, player)
              && reloaded.getNest().equals(hatch),
          "Inherited traits, home and learned case survive reloading");
      history.recovered(local);
      history.died(thirdParty);
      test.assertFalse(
          mother.family().remembers(history, thirdParty),
          "An ordinary case still resolves normally after it is shared");
      history.take(local, thirdParty);
      test.assertFalse(
          mother.family().remembers(history, thirdParty),
          "A new theft of the same egg needs a new encounter");
      child.discard();
    } finally {
      mother.discard();
      father.discard();
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "nest_eggs")
  public static void unrecoveredEggAtHomeStillNeedsAVisibleReunion(GameTestHelper test) {
    var level = test.getLevel();
    var pos = test.absolutePos(new BlockPos(4, 2, 4));
    var home = GlobalPos.of(level.dimension(), pos);
    var egg =
        NestEgg.create(home, DragonSpecies.DRAKE, DragonAppearance.DEFAULT, level.random, true);
    var guardian = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 8, 2, 4);
    guardian.setNest(pos);
    var player = DragonReputationGameTests.player(level, "SecondKeeper");
    try {
      var history = NestHistory.get(level.getServer());
      history.take(egg, player.getUUID());
      history.displaced(egg, home);
      NestEggs.place(level, pos, egg);
      test.assertTrue(
          NestEggs.hatch(level, pos, (NestClutch) level.getBlockEntity(pos), egg),
          "An egg without legacy parent data can hatch");
      var child = level.getEntitiesOfClass(DragonAnimal.class, new AABB(pos).inflate(2)).get(0);
      test.assertTrue(
          child.getAppearance().base() == egg.shell()
              && child.getAppearance().back() == egg.bands(),
          "Older eggs preserve their recorded colors");
      test.assertFalse(
          NestEggs.isWanted(child, player), "A matching nest coordinate is not a meeting");
      for (int y = 2; y <= 5; y++) test.setBlock(6, y, 4, Blocks.STONE);
      var secondEgg =
          NestEgg.create(home, DragonSpecies.DRAKE, DragonAppearance.DEFAULT, level.random, true);
      NestEggs.take(player, secondEgg);
      test.assertTrue(
          guardian.getTarget() == player && child.getTarget() == null,
          "Only the family that knows the nest immediately targets a new thief");
      child.family().meetFamily(level, child);
      test.assertFalse(NestEggs.isWanted(child, player), "A wall prevents the exchange");
      for (int y = 2; y <= 5; y++) test.setBlock(6, y, 4, Blocks.AIR);
      child.family().meetFamily(level, child);
      test.assertTrue(
          NestEggs.isWanted(child, player),
          "The child learns its family's outstanding case by sight");
      child.discard();
    } finally {
      guardian.discard();
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "nest_eggs")
  public static void aCommissionOnlyProtectsOneCourierUntilTheReunion(GameTestHelper test) {
    var level = test.getLevel();
    var history = NestHistory.get(level.getServer());
    var helper = DragonReputationGameTests.player(level, "EggCourier");
    var rival = DragonReputationGameTests.player(level, "RivalCourier");
    var thief = UUID.randomUUID();
    var guardian = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 5, 2, 4);
    var home = GlobalPos.of(level.dimension(), guardian.blockPosition().west());
    var away = GlobalPos.of(level.dimension(), home.pos().east(10));
    var egg =
        NestEgg.create(home, DragonSpecies.WYVERN, DragonAppearance.DEFAULT, level.random, true);
    try {
      guardian.setNest(home.pos());
      guardian.setNoAi(true);
      history.take(egg, thief);
      test.assertTrue(NestEggs.place(level, away.pos(), egg), "A stolen egg is displaced");
      history.displaced(egg, away);
      test.assertTrue(
          NestRecovery.request(guardian, helper).status() == NestRecovery.Status.WARY,
          "Untrusted volunteer refused");
      for (var volunteer : new ServerPlayer[] {helper, rival}) {
        setTrust(guardian, volunteer, 50);
        volunteer.setPos(Vec3.atBottomCenterOf(home.pos().east(2)));
        volunteer.setItemInHand(
            InteractionHand.MAIN_HAND, new ItemStack(ModItems.DRAGON_BOOK.get()));
        volunteer.interactOn(guardian, InteractionHand.MAIN_HAND);
      }
      var menu = (DragonBookMenu) helper.containerMenu;
      var other = (DragonBookMenu) rival.containerMenu;
      test.assertTrue(
          menu.report() == NestRecovery.Status.OPEN
              && menu.clickMenuButton(helper, DragonBookMenu.RECOVER)
              && menu.report() == NestRecovery.Status.CARRY
              && menu.eggTrail() != null,
          "The book assigns a specific egg with a trail");
      test.assertFalse(
          other.clickMenuButton(rival, DragonBookMenu.RECOVER),
          "A stale book cannot steal the assignment");
      helper.closeContainer();
      rival.closeContainer();
      var saved = NestHistory.load(history.save(new CompoundTag())).cases(home).get(egg.id());
      test.assertTrue(
          helper.getUUID().equals(saved.courier)
              && saved.assigned(saved.due - 1)
              && !saved.assigned(saved.due),
          "Authorization is persistent and has a deadline");
      helper.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      helper.setPos(Vec3.atBottomCenterOf(away.pos().east()));
      clickEgg(level, away.pos(), helper);
      var eggStack = helper.getMainHandItem();
      test.assertTrue(
          eggStack.is(ModItems.NEST_EGG.get()) && !history.wanted(home, helper.getUUID()),
          "The courier can carry this egg");
      var wrong =
          new BlockHitResult(
              Vec3.atCenterOf(away.pos().below()), Direction.UP, away.pos().below(), false);
      test.assertFalse(
          eggStack
              .useOn(new UseOnContext(helper, InteractionHand.MAIN_HAND, wrong))
              .consumesAction(),
          "A courier cannot divert an egg to another nest");
      helper.setPos(Vec3.atBottomCenterOf(home.pos().west()));
      var target =
          new BlockHitResult(
              Vec3.atCenterOf(home.pos().below()), Direction.UP, home.pos().below(), false);
      test.assertTrue(
          eggStack
                  .useOn(new UseOnContext(helper, InteractionHand.MAIN_HAND, target))
                  .consumesAction()
              && history.missing(egg)
              && NestRecovery.awaitingFamily(level, egg),
          "Placement must be verified by kin");
      test.assertFalse(
          NestEggs.hatch(level, home.pos(), (NestClutch) level.getBlockEntity(home.pos()), egg),
          "The courier cannot substitute hatching for recovery");
      var goal = new RecoverNestEggGoal(guardian);
      test.assertTrue(goal.canUse(), "A family member sees the delivery");
      goal.start();
      goal.tick();
      test.assertTrue(
          !history.missing(egg)
              && history.wanted(home, thief)
              && !history.wanted(home, helper.getUUID()),
          "Delivery does not clear the thief's death requirement");
      test.assertTrue(
          DragonReputation.get(helper.server).score(helper.getUUID()) == 8
              && helper.getInventory().countItem(ModItems.MANA_CRYSTAL.get()) == 1
              && rival.getInventory().countItem(ModItems.MANA_CRYSTAL.get()) == 0,
          "Only the courier is paid");
      history.died(thief);
    } finally {
      guardian.discard();
      level.removePlayerImmediately(helper, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(rival, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  private static void clickEgg(ServerLevel level, BlockPos pos, ServerPlayer player) {
    var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, hit);
  }

  @GameTest(template = "territory", batch = "nest_eggs")
  public static void relocatingFamilyMemberKeepsOutstandingTheft(GameTestHelper test) {
    var level = test.getLevel();
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 8, 2, 4);
    var thief = DragonReputationGameTests.player(level, "FormerNestThief");
    var home = GlobalPos.of(level.dimension(), dragon.blockPosition());
    dragon.setNest(home.pos());
    var egg = NestEgg.create(home, dragon.getSpecies(), dragon.getAppearance(), level.random, true);
    var history = NestHistory.get(level.getServer());
    try {
      history.take(egg, thief.getUUID());
      dragon.family().leavingNest(level, dragon);
      dragon.setNest(home.pos().east(48));
      var reloaded = ModAnimals.type(dragon.getSpecies()).create(level);
      reloaded.load(dragon.saveWithoutId(new CompoundTag()));
      test.assertTrue(
          NestEggs.isWanted(reloaded, thief), "Changing nests and reloading retains the case");
      history.recovered(egg);
      history.died(thief.getUUID());
      test.assertFalse(
          NestEggs.isWanted(reloaded, thief),
          "Resolution at the former nest still clears the remembered case");
    } finally {
      dragon.discard();
      level.removePlayerImmediately(thief, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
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
