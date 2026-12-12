package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;
import static io.github.meistermods.dragonous.entity.DragonBondGameTests.use;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.DragonBook;
import io.github.meistermods.dragonous.item.DragonBookMenu;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BloodlineGameTests {
  @GameTest(template = "territory", batch = "lineage")
  public static void aLostTrailIsPersonalAndReopensOnTheCorrectDragon(GameTestHelper test) {
    var level = test.getLevel();
    var observer = DragonReputationGameTests.player(level, "Observer");
    var visitor = DragonReputationGameTests.player(level, "Visitor");
    var marked = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 8, 2, 4);
    var sibling = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 11, 2, 4);
    var book = new ItemStack(ModItems.DRAGON_BOOK.get());
    try {
      use(observer, marked, book);
      var menu = (DragonBookMenu) observer.containerMenu;
      test.assertTrue(
          menu.clickMenuButton(observer, DragonBookMenu.PIN), "Observer pins the subject");
      observer.closeContainer();
      var note = book.getTag().getCompound("Sighting");
      long now = observer.server.overworld().getGameTime();
      note.putLong("Time", now - 23999);
      book.use(level, observer, InteractionHand.MAIN_HAND);
      test.assertFalse(note.getBoolean("Searching"), "A recent sighting does not open a search");
      note.putLong("Time", now - 24000);
      visitor.setItemInHand(InteractionHand.MAIN_HAND, book.copy());
      test.assertFalse(
          visitor
              .getMainHandItem()
              .use(level, visitor, InteractionHand.MAIN_HAND)
              .getResult()
              .consumesAction(),
          "Another reader cannot track the original observer's partner");
      book.use(level, observer, InteractionHand.MAIN_HAND);
      test.assertTrue(note.getBoolean("Searching"), "A full day unlocks a search");
      use(observer, sibling, book);
      observer.closeContainer();
      test.assertTrue(
          book.getTag().getCompound("Sighting").getBoolean("Searching"),
          "A sibling cannot complete the search");
      use(observer, marked, book);
      observer.closeContainer();
      var goal =
          observer
              .server
              .getAdvancements()
              .getAdvancement(
                  net.minecraft.resources.ResourceLocation.parse("dragonous:wilds/search"));
      test.assertTrue(
          !book.getTag().getCompound("Sighting").getBoolean("Searching")
              && observer.getAdvancements().getOrStartProgress(goal).isDone()
              && !visitor.getAdvancements().getOrStartProgress(goal).isDone(),
          "Seeing the actual dragon updates only its observer's record and goal");
    } finally {
      marked.discard();
      sibling.discard();
      level.removePlayerImmediately(observer, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(visitor, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "lineage")
  public static void chooseOneOfTwoEligibleSires(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "Breeder");
    var mother = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 7, 2, 4);
    var father = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 11, 2, 4);
    var other = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 14, 2, 4);
    var home = test.absolutePos(new BlockPos(9, 2, 4));
    var book = new ItemStack(ModItems.DRAGON_BOOK.get());
    try {
      for (var animal : new DragonAnimal[] {mother, father, other}) {
        animal.setNoAi(true);
        animal.setNest(home);
        animal.setFemale(animal == mother);
        setTrust(animal, player, 100);
      }
      use(player, father, book);
      var menu = (DragonBookMenu) player.containerMenu;
      test.assertTrue(
          menu.clickMenuButton(player, DragonBookMenu.PIN)
              && menu.pinned()
              && father.getUUID().equals(DragonBook.selectedMate(book)),
          "Select a specific sire in the guide");
      player.closeContainer();
      player.setItemInHand(InteractionHand.OFF_HAND, book);
      player.setShiftKeyDown(true);
      var beef = new ItemStack(Items.COOKED_BEEF, 3);
      father.setNest(home.east(1));
      use(player, mother, beef);
      test.assertTrue(
          beef.getCount() == 3 && level.isEmptyBlock(home),
          "No random substitute from another nest");
      father.setNest(home);
      setTrust(father, player, 40);
      use(player, mother, beef);
      test.assertTrue(
          beef.getCount() == 3 && level.isEmptyBlock(home),
          "Selected sire must still trust the keeper");
      setTrust(father, player, 100);
      use(player, mother, beef);
      var eggs = level.getBlockEntity(home).saveWithoutMetadata().getList("Eggs", Tag.TAG_COMPOUND);
      test.assertTrue(
          beef.getCount() == 2
              && eggs.getCompound(0)
                  .getCompound("Parents")
                  .getCompound("Father")
                  .getUUID("Id")
                  .equals(father.getUUID()),
          "The selected father supplies the egg snapshot");
      player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
      var hit =
          new BlockHitResult(Vec3.atCenterOf(home), net.minecraft.core.Direction.UP, home, false);
      level.getBlockState(home).use(level, player, InteractionHand.MAIN_HAND, hit);
      player.setShiftKeyDown(false);
      var child =
          level
              .getEntitiesOfClass(
                  DragonAnimal.class,
                  new net.minecraft.world.phys.AABB(home).inflate(2),
                  a -> a.getGrowthStage() == 1)
              .get(0);
      use(player, child, book);
      var family = (DragonBookMenu) player.containerMenu;
      test.assertTrue(
          family.ancestor(0).endsWith(mother.getUUID().toString().substring(0, 8))
              && family.ancestor(1).endsWith(father.getUUID().toString().substring(0, 8))
              && !family.clickMenuButton(player, DragonBookMenu.PIN),
          "Child sees both parents but cannot be pinned");
      player.closeContainer();
      String id = family.fieldId();
      child.discard();
      use(player, father, book);
      family = (DragonBookMenu) player.containerMenu;
      test.assertTrue(
          family.childCount() == 1 && family.childId().equals(id),
          "A parent can read an unloaded child's record");
    } finally {
      player.closeContainer();
      mother.discard();
      father.discard();
      other.discard();
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "empty", batch = "lineage")
  public static void rareTraitsPersistAndMutationsTradePoints(GameTestHelper test) {
    var random = RandomSource.create(4824L);
    var tag = new CompoundTag();
    tag.putIntArray("CombatTraits", new int[] {50, 50, 50, 50, 50, 50, 50, 50, 50});
    var id = UUID.randomUUID();
    var changed = DragonCombatTraits.read(tag, id).mutate(random);
    int total = 0, gain = 0, loss = 0;
    for (var trait : DragonCombatTraits.Trait.values()) {
      total += changed.score(trait);
      if (changed.mutation(trait) == 1 && changed.score(trait) == 70) gain++;
      if (changed.mutation(trait) == -1 && changed.score(trait) == 30) loss++;
    }
    changed.writeTo(tag);
    test.assertTrue(
        total == 450 && gain == 1 && loss == 1 && DragonCombatTraits.read(tag, id).equals(changed),
        "Balanced mutation and metadata");
    var inherited = java.util.EnumSet.noneOf(DragonMorph.class);
    for (int i = 0; i < 4096; i++)
      inherited.add(DragonMorph.inherit(DragonMorph.COMMON, DragonMorph.COMMON, random));
    test.assertTrue(inherited.size() == 4, "All three rare forms occur from common parents");
    for (var morph : inherited) {
      var coat =
          new DragonAppearance(
              DragonPalette.TIDE,
              DragonPalette.AMBER,
              DragonPalette.JADE,
              DragonPattern.FERN,
              morph);
      test.assertTrue(DragonAppearance.fromTag(coat.toTag()).equals(coat), "Morph round trip");
    }
    test.succeed();
  }
}
