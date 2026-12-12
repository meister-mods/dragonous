package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RecipeBookGameTests {
  @GameTest(template = "empty", batch = "recipes")
  public static void limitedCraftingCanStartInSurvival(GameTestHelper test) {
    var level = test.getLevel();
    var rule = level.getGameRules().getRule(GameRules.RULE_LIMITED_CRAFTING);
    boolean previous = rule.get();
    var player = DragonReputationGameTests.player(level, "Maker");
    var guest = DragonReputationGameTests.player(level, "Guest");
    try {
      rule.set(true, level.getServer());
      player.initInventoryMenu();
      guest.initInventoryMenu();
      test.assertTrue(atlas(guest).isEmpty(), "Recipe starts locked");
      collect(player, Items.COMPASS);
      test.assertTrue(
          atlas(player).is(ModItems.ATLAS.get()),
          "The first compass unlocks the atlas at a real crafting table");
      test.assertTrue(atlas(guest).isEmpty(), "Learning a recipe is personal");
      test.succeed();
    } finally {
      rule.set(previous, level.getServer());
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(guest, Entity.RemovalReason.DISCARDED);
    }
  }

  @GameTest(template = "empty", batch = "recipes")
  public static void allRecipesUnlockThroughMaterialDiscovery(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "Gatherer");
    try {
      player.initInventoryMenu();
      var recipes =
          level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
              .filter(r -> r.getId().getNamespace().equals(Dragonous.MOD_ID))
              .toList();
      test.assertTrue(!recipes.isEmpty(), "Loaded crafting data");
      // Take one actual ingredient for every slot without using recipe commands or external UI.
      for (var recipe : recipes) {
        for (var ingredient : recipe.getIngredients()) {
          if (!ingredient.isEmpty()) collect(player, ingredient.getItems()[0].getItem());
        }
      }
      var missing =
          recipes.stream()
              .filter(r -> !player.getRecipeBook().contains(r))
              .map(r -> r.getId().getPath())
              .sorted()
              .toList();
      test.assertTrue(missing.isEmpty(), "Survival recipe book missing " + missing);
      test.succeed();
    } finally {
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
  }

  private static void collect(ServerPlayer player, Item material) {
    player.getInventory().setItem(0, new ItemStack(material));
    player.inventoryMenu.broadcastChanges();
  }

  private static ItemStack atlas(ServerPlayer player) {
    var menu =
        new CraftingMenu(
            1,
            player.getInventory(),
            ContainerLevelAccess.create(player.level(), player.blockPosition()));
    for (int slot : new int[] {2, 4, 6, 8}) menu.getSlot(slot).set(new ItemStack(Items.PAPER));
    menu.getSlot(5).set(new ItemStack(Items.COMPASS));
    return menu.getSlot(0).getItem();
  }
}
