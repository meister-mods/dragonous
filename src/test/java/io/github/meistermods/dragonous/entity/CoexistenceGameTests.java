package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;
import static io.github.meistermods.dragonous.entity.DragonBondGameTests.use;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.nest.NestClutch;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CoexistenceGameTests {
  @GameTest(template = "territory", batch = "coexistence")
  public static void moltFeedsThePeacefulCraftingRoute(GameTestHelper test) {
    var level = test.getLevel();
    var keeper = DragonReputationGameTests.player(level, "BrushKeeper");
    var visitor = DragonReputationGameTests.player(level, "SecondKeeper");
    try {
      for (var species : DragonSpecies.values()) {
        var dragon = test.spawn(ModAnimals.type(species), 8, 2, 4);
        dragon.setNoAi(true);
        dragon.setNest(dragon.blockPosition());
        var tag = dragon.saveWithoutId(new CompoundTag());
        tag.putInt("MoltTicks", 23999);
        tag.putInt("Hunger", 6);
        dragon.load(tag);
        dragon.aiStep();
        test.assertFalse(dragon.hasMolt(), "Hunger pauses adult molt");
        dragon.setHunger(18);
        dragon.aiStep();
        test.assertTrue(dragon.hasMolt(), "A nourished adult molts");
        use(keeper, dragon, new ItemStack(Items.BRUSH));
        test.assertTrue(dragon.hasMolt(), "A stranger cannot take a coat");
        setTrust(dragon, keeper, 50);
        setTrust(dragon, visitor, 90);
        var brush = new ItemStack(Items.BRUSH);
        var hide = ModItems.hide(dragon.getAppearance().back()).getItem();
        int before = keeper.getInventory().countItem(hide);
        use(keeper, dragon, brush);
        test.assertTrue(
            brush.getDamageValue() == 1 && keeper.getInventory().countItem(hide) == before + 1,
            "Brush yields back color");
        if (species == DragonSpecies.WYVERN) {
          use(keeper, dragon, new ItemStack(Items.GLASS_BOTTLE, 2));
          test.assertTrue(
              keeper.getInventory().countItem(ModItems.VENOM.get()) == 1, "Bottle a single dose");
        }
        dragon.load(dragon.saveWithoutId(new CompoundTag()));
        use(visitor, dragon, new ItemStack(Items.BRUSH));
        test.assertTrue(
            visitor.getInventory().countItem(hide) == 0 && !dragon.hasMolt(),
            "Reload and a different keeper do not duplicate yields");
        dragon.discard();
      }
      test.assertTrue(
          keeper.getInventory().countItem(ModItems.BONE.get()) == 4
              && keeper.getInventory().countItem(ModItems.HORN.get()) == 4,
          "Old nests supply bone and horn");
      var grid = new TransientCraftingContainer(keeper.inventoryMenu, 3, 3);
      grid.setItem(0, new ItemStack(Items.BOOK));
      int slot = 1;
      for (var reagent :
          new net.minecraft.world.item.Item[] {
            ModItems.MANA_CRYSTAL.get(),
            ModItems.PLATE.get(),
            ModItems.VENOM.get(),
            ModItems.MEMBRANE.get()
          }) {
        test.assertTrue(
            keeper.getInventory().countItem(reagent) == 1, "Nonlethal reagent " + reagent);
        grid.setItem(slot++, new ItemStack(reagent));
      }
      var recipe =
          level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
      test.assertTrue(
          recipe.assemble(grid, level.registryAccess()).is(ModItems.DRAGON_BOOK.get())
              && recipe.getRemainingItems(grid).get(3).is(Items.GLASS_BOTTLE),
          "Four live species produce a guide and return the vial");
      for (int i = 0; i < 9; i++)
        grid.setItem(
            i,
            switch (i) {
              case 1 -> ModItems.hide(DragonAppearance.DEFAULT.back());
              case 4 -> new ItemStack(ModItems.BONE.get());
              case 7 -> new ItemStack(ModItems.MANA_CRYSTAL.get());
              default -> new ItemStack(ModItems.MEMBRANE.get());
            });
      var glider =
          level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
      test.assertTrue(
          glider.getId().getPath().equals("membrane_glider"),
          "Live dragons also supply every glider ingredient");
    } finally {
      level.removePlayerImmediately(keeper, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(visitor, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "coexistence")
  public static void feedingAnActualNestIntruderSavesItsPrey(GameTestHelper test) {
    var level = test.getLevel();
    var helper = DragonReputationGameTests.player(level, "Peacemaker");
    var invader = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 9, 2, 4);
    var victim = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 7, 2, 4);
    try {
      victim.setGrowthStage(3);
      victim.setNest(victim.blockPosition());
      invader.setNest(invader.blockPosition().east(24));
      invader.setHunger(3);
      invader.setTarget(victim);
      invader.aiStep();
      victim.invulnerableTime = 0;
      victim.hurt(level.damageSources().mobAttack(invader), 1);
      var steak = new ItemStack(Items.COOKED_BEEF, 2);
      use(helper, invader, steak);
      test.assertTrue(
          invader.getHunger() == 20
              && invader.getTarget() == null
              && victim.isAlive()
              && steak.getCount() == 1,
          "Steak diverts the current intruder");
      test.assertTrue(
          victim.trust(helper.getUUID()) == 8
              && DragonReputation.get(helper.server).score(helper.getUUID()) == 5,
          "The rescued individual remembers the player");
      use(helper, invader, steak);
      test.assertTrue(victim.trust(helper.getUUID()) == 8, "A resolved alarm cannot pay twice");
    } finally {
      victim.discard();
      invader.discard();
      level.removePlayerImmediately(helper, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "coexistence")
  public static void entrustedEggRetainsItsParentsAndOriginalKeeper(GameTestHelper test) {
    var level = test.getLevel();
    var keeper = DragonReputationGameTests.player(level, "FosterKeeper");
    var other = DragonReputationGameTests.player(level, "Transporter");
    var mother = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 7, 2, 4);
    var father = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 10, 2, 4);
    var nest = test.absolutePos(new BlockPos(8, 2, 4));
    try {
      for (var parent : new DragonAnimal[] {mother, father}) {
        parent.setNoAi(true);
        parent.setFemale(parent == mother);
        parent.setNest(nest);
        setTrust(parent, keeper, parent == mother ? 100 : 89);
      }
      keeper.setShiftKeyDown(true);
      use(keeper, mother, new ItemStack(Items.COOKED_BEEF));
      keeper.setShiftKeyDown(false);
      var comb = new ItemStack(Items.HONEYCOMB, 2);
      keeper.setItemInHand(InteractionHand.MAIN_HAND, comb);
      var hit = new BlockHitResult(Vec3.atCenterOf(nest), Direction.UP, nest, false);
      level.getBlockState(nest).use(level, keeper, InteractionHand.MAIN_HAND, hit);
      test.assertTrue(
          comb.getCount() == 2
              && !keeper.getInventory().contains(new ItemStack(ModItems.NEST_EGG.get())),
          "A parent below 90 vetoes transfer");
      setTrust(father, keeper, 90);
      level.getBlockState(nest).use(level, keeper, InteractionHand.MAIN_HAND, hit);
      test.assertTrue(
          comb.getCount() == 1 && keeper.getInventory().countItem(ModItems.NEST_EGG.get()) == 1,
          "Both parents consent");
      var egg =
          keeper.getInventory().items.stream()
              .filter(s -> s.is(ModItems.NEST_EGG.get()))
              .findFirst()
              .orElseThrow();
      var record = egg.getTag().getCompound("NestEgg");
      test.assertTrue(
          record.hasUUID("Keeper")
              && record.getUUID("Keeper").equals(keeper.getUUID())
              && record
                  .getCompound("Parents")
                  .getCompound("Mother")
                  .getUUID("Id")
                  .equals(mother.getUUID()),
          "Grant preserves genealogy");
      // The territory template only supplies a floor. Reused test worlds may have
      // solid blocks from a previous batch in the destination and hatch space.
      var second = nest.east(7);
      var ground = second.below();
      level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
      for (int dy = 0; dy < 3; dy++)
        level.setBlockAndUpdate(second.above(dy), Blocks.AIR.defaultBlockState());
      other.setPos(Vec3.atBottomCenterOf(second.east(2)));
      other.setItemInHand(InteractionHand.MAIN_HAND, egg.split(1));
      other.getMainHandItem().inventoryTick(level, other, 0, true);
      var destination =
          new BlockHitResult(Vec3.atBottomCenterOf(second), Direction.UP, ground, false);
      var placed =
          other
              .getMainHandItem()
              .useOn(new UseOnContext(other, InteractionHand.MAIN_HAND, destination));
      test.assertTrue(
          placed.consumesAction()
              && other.getMainHandItem().isEmpty()
              && level.getBlockEntity(second) instanceof NestClutch,
          "The transferred egg occupies the space above the clicked floor");
      other.setShiftKeyDown(true);
      var eggHit = new BlockHitResult(Vec3.atCenterOf(second), Direction.UP, second, false);
      level.getBlockState(second).use(level, other, InteractionHand.MAIN_HAND, eggHit);
      test.assertTrue(
          level.getBlockState(second).isAir(), "Hatching consumed the entrusted clutch");
      var babies =
          level.getEntitiesOfClass(
              DragonAnimal.class,
              new net.minecraft.world.phys.AABB(second).inflate(2),
              d ->
                  mother.getUUID().equals(d.family().mother())
                      && father.getUUID().equals(d.family().father()));
      test.assertTrue(
          babies.size() == 1
              && babies.get(0).getGrowthStage() == 1
              && babies.get(0).getNest().equals(second)
              && babies.get(0).trust(keeper.getUUID()) == 25
              && babies.get(0).trust(other.getUUID()) == 0,
          "The pair's one hatchling remembers only the original keeper: " + babies);
      babies.get(0).discard();
      test.assertTrue(
          DragonReputation.get(keeper.server).score(keeper.getUUID()) == 0
              && DragonReputation.get(keeper.server).score(other.getUUID()) == 0,
          "Consented transport is not theft");
    } finally {
      mother.discard();
      father.discard();
      level.removePlayerImmediately(keeper, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(other, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }
}
