package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.entity.DragonPattern;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DragonItemGameTests {
  @GameTest(template = "territory")
  public static void dragonDeathDropsMatchSpeciesAndBack(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "DragonHunter");
    var mobLoot = level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT);
    boolean previous = mobLoot.get();
    try {
      mobLoot.set(true, level.getServer());
      var palettes = DragonPalette.values();
      for (var species : DragonSpecies.values()) {
        String special =
            switch (species) {
              case DRAGON -> "dragon_heart";
              case DRAKE -> "drake_bone_plate";
              case WYVERN -> "wyvern_venom_gland";
              case SKY_DRAGON -> "sky_dragon_membrane";
            };
        for (int i = 0; i < palettes.length; i++) {
          var back = palettes[i];
          var dragon = test.spawn(ModAnimals.type(species), 6, 2, 4);
          dragon.setAppearance(
              new DragonAppearance(
                  palettes[(i + 1) % palettes.length],
                  back,
                  palettes[(i + 2) % palettes.length],
                  DragonPattern.MACKEREL));
          var area = dragon.getBoundingBox().inflate(1);
          dragon.hurt(
              i == 0
                  ? level.damageSources().playerAttack(player)
                  : level.damageSources().genericKill(),
              Float.MAX_VALUE);
          var expected =
              new HashSet<>(
                  Set.of("dragon_horn", "dragon_bone", special, back.id() + "_dragon_hide"));
          for (var drop : level.getEntitiesOfClass(ItemEntity.class, area)) {
            var stack = drop.getItem();
            var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
            test.assertTrue(
                stack.getCount() == 1
                    && id.getNamespace().equals(Dragonous.MOD_ID)
                    && expected.remove(id.getPath()),
                "Unexpected or duplicate drop " + stack + " from " + species + "/" + back);
            drop.discard();
          }
          test.assertTrue(
              expected.isEmpty(), "Missing drops " + expected + " from " + species + "/" + back);
          dragon.discard();
        }
      }
      mobLoot.set(false, level.getServer());
      var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 6, 2, 4);
      var area = dragon.getBoundingBox().inflate(1);
      dragon.hurt(level.damageSources().playerAttack(player), Float.MAX_VALUE);
      test.assertTrue(
          dragon.isDeadOrDying() && level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(),
          "Dragon materials respect doMobLoot");
    } finally {
      mobLoot.set(previous, level.getServer());
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory")
  public static void bookTracksOnlyTheInspectedDragon(GameTestHelper test) {
    var level = test.getLevel();
    var alice = DragonReputationGameTests.player(level, "ReaderOne");
    var bob = DragonReputationGameTests.player(level, "ReaderTwo");
    var first = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 6, 2, 4);
    var second = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 18, 2, 4);
    try {
      first.setGrowthStage(3);
      first.setHealth(24);
      alice.setPos(first.getX() + 1, first.getY(), first.getZ());
      bob.setPos(second.getX() + 1, second.getY(), second.getZ());
      alice.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DRAGON_BOOK.get()));
      bob.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.DRAGON_BOOK.get()));
      alice.interactOn(first, InteractionHand.MAIN_HAND);
      bob.interactOn(second, InteractionHand.OFF_HAND);
      test.assertTrue(
          alice.containerMenu instanceof DragonBookMenu
              && bob.containerMenu instanceof DragonBookMenu,
          "Both books opened");
      var a = (DragonBookMenu) alice.containerMenu;
      var b = (DragonBookMenu) bob.containerMenu;
      test.assertTrue(
          a.species() == DragonSpecies.DRAKE
              && a.stage() == 3
              && a.health() == 24
              && a.maxHealth() == Math.round(first.getMaxHealth() * 10) / 10.0
              && a.value(DragonBookMenu.Stat.ARMOR)
                  == Math.round(first.getAttributeValue(Attributes.ARMOR) * 10) / 10.0
              && a.female() == first.isFemale()
              && a.hunger() == first.getHunger(),
          "The book reflects the chosen Drake's current stats");
      first.setHealth(16);
      a.broadcastChanges();
      b.broadcastChanges();
      test.assertTrue(
          a.health() == 16
              && b.health() == Math.round(second.getHealth() * 10) / 10.0
              && b.species() == DragonSpecies.DRAGON
              && b.breath() != null
              && a.breath() == null,
          "Readers see their own animal's changes");
      test.assertTrue(
          a.stillValid(alice) && !a.stillValid(bob), "Only the reader owns the open menu");
      alice.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      test.assertFalse(a.stillValid(alice), "Putting the book away closes inspection");
    } finally {
      first.discard();
      second.discard();
      level.removePlayerImmediately(alice, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(bob, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory")
  public static void normalAndHunterEggsSpawnDistinctResidents(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "EggKeeper");
    try {
      for (boolean hunter : new boolean[] {false, true}) {
        var type = hunter ? ModResidents.HUNTER.get() : ModResidents.RESIDENT.get();
        var egg = ForgeSpawnEggItem.fromEntityType(type);
        var pos = test.absolutePos(new BlockPos(hunter ? 12 : 6, 1, 4));
        player.setPos(pos.getX(), pos.getY() + 1, pos.getZ() + 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(egg));
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos.above()), Direction.UP, pos, false);
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        egg.useOn(context);
        var spawned =
            level.getEntities(
                type,
                type.getAABB(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5).inflate(1),
                e -> true);
        test.assertTrue(spawned.size() == 1, "Exactly one resident spawned");
        var resident = spawned.get(0);
        test.assertTrue(
            resident.isHunter() == hunter && resident.getMainHandItem().is(Items.BOW) == hunter,
            "Only the hunter spawns with the hunter role and bow");
        test.assertTrue(
            resident.getPickResult().is(egg), "Creative pick returns the matching role's egg");
        resident.discard();
      }
    } finally {
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }
}
