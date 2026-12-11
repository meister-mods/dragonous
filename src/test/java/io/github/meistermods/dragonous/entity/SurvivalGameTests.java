package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;
import static io.github.meistermods.dragonous.entity.DragonBondGameTests.use;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurvivalGameTests {
  private static ResourceLocation id(String path) {
    return ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, path);
  }

  private static ItemStack item(String path) {
    return new ItemStack(ForgeRegistries.ITEMS.getValue(id(path)));
  }

  @GameTest(template = "territory", batch = "survival")
  public static void craftingAndUsingTrophyGear(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "GearMaker");
    try {
      var recipes = level.getRecipeManager();
      for (String name :
          new String[] {
            "dragon_hide_helmet",
            "dragon_hide_chestplate",
            "dragon_hide_leggings",
            "dragon_hide_boots",
            "dragon_bone_sword",
            "dragon_bone_pickaxe",
            "dragon_bone_axe",
            "dragon_bone_shovel",
            "dragon_bone_hoe",
            "drake_plate_shield",
            "venom_fang",
            "membrane_glider",
            "command_horn",
            "hide_saddle"
          }) {
        var recipe = recipes.byKey(id(name)).orElseThrow();
        test.assertTrue(
            recipe
                .getResultItem(level.registryAccess())
                .is(name.equals("hide_saddle") ? Items.SADDLE : item(name).getItem()),
            "Craftable " + name);
      }
      var grid = new TransientCraftingContainer(player.inventoryMenu, 3, 3);
      for (int slot : new int[] {0, 1, 2, 3, 5})
        grid.setItem(
            slot,
            item(
                new String[] {"tide_dragon_hide", "amber_dragon_hide", "jade_dragon_hide"}
                    [slot % 3]));
      var hood =
          recipes
              .getRecipeFor(RecipeType.CRAFTING, grid, level)
              .orElseThrow()
              .assemble(grid, level.registryAccess());
      test.assertTrue(
          hood.is(item("dragon_hide_helmet").getItem())
              && hood.getItem().isValidRepairItem(hood, item("jade_dragon_hide")),
          "Mix hides at a real crafting grid and repair armor");
      var pick = item("dragon_bone_pickaxe");
      test.assertTrue(
          pick.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState())
              && !pick.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()),
          "Bone tools harvest at iron tier");
      var knife = item("venom_fang");
      player.setItemInHand(InteractionHand.MAIN_HAND, knife);
      var cow = test.spawn(EntityType.COW, 7, 2, 4);
      player.attack(cow);
      test.assertTrue(
          cow.hasEffect(MobEffects.POISON) && knife.getDamageValue() == 1,
          "A landed knife strike applies venom and wears the blade");
      var shield = item("drake_plate_shield");
      player.setItemInHand(InteractionHand.OFF_HAND, shield);
      shield.use(level, player, InteractionHand.OFF_HAND);
      test.assertTrue(
          player.getUseItem() == shield && shield.canPerformAction(ToolActions.SHIELD_BLOCK),
          "Shield enters blocking stance");
      var glider = item("membrane_glider");
      test.assertTrue(
          glider.canElytraFly(player)
              && glider.getItem().isValidRepairItem(glider, item("sky_dragon_membrane")),
          "Working and repairable glider");
      glider.setDamageValue(glider.getMaxDamage() - 1);
      test.assertFalse(glider.canElytraFly(player), "Broken glider cannot fly");
    } finally {
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "survival")
  public static void nutritionAndBondedBreeding(GameTestHelper test) {
    var level = test.getLevel();
    var keeper = DragonReputationGameTests.player(level, "StockKeeper");
    var home = test.absolutePos(new BlockPos(8, 2, 4));
    var mother = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 6, 2, 4);
    var father = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 7, 2, 4);
    try {
      mother.setNoAi(true);
      mother.setGrowthStage(1);
      mother.setHunger(0);
      mother.aiStep();
      test.assertTrue(
          mother.saveWithoutId(new CompoundTag()).getInt("StageTicks") == 0,
          "An unfed hatchling pauses growth");
      mother.setHunger(4);
      for (int i = 0; i < 20; i++) {
        mother.tickCount++;
        mother.aiStep();
      }
      test.assertTrue(
          mother.saveWithoutId(new CompoundTag()).getInt("StageTicks") == 10,
          "Hunger halves progress");
      use(keeper, mother, new ItemStack(Items.BEEF));
      test.assertTrue(mother.getHunger() == 12, "One meal restores eight points to a hatchling");
      mother.aiStep();
      test.assertTrue(
          mother.saveWithoutId(new CompoundTag()).getInt("StageTicks") == 11,
          "Normal growth resumes after feeding");
      mother.setGrowthStage(5);
      mother.setNest(home);
      father.setNest(home);
      mother.setFemale(true);
      father.setFemale(false);
      mother.setHunger(20);
      father.setHunger(20);
      setTrust(mother, keeper, 100);
      keeper.setShiftKeyDown(true);
      var beef = new ItemStack(Items.COOKED_BEEF, 2);
      use(keeper, mother, beef);
      test.assertTrue(
          beef.getCount() == 2 && level.isEmptyBlock(home), "Both parents must trust this keeper");
      setTrust(father, keeper, 100);
      use(keeper, mother, beef);
      test.assertTrue(
          beef.getCount() == 1
              && level.getBlockEntity(home) != null
              && mother.getAge() > 0
              && father.getAge() > 0,
          "A bonded pair lays a real clutch and both rest");
      level.removeBlock(home, false);
      use(keeper, mother, beef);
      test.assertTrue(
          beef.getCount() == 1 && level.isEmptyBlock(home),
          "Clearing the nest does not bypass breeding rest");
    } finally {
      mother.discard();
      father.discard();
      level.removePlayerImmediately(keeper, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "survival")
  public static void hornOrdersRespectTheKeeperAndNest(GameTestHelper test) {
    var level = test.getLevel();
    var owner = DragonReputationGameTests.player(level, "HornKeeper");
    var visitor = DragonReputationGameTests.player(level, "RivalKeeper");
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 7, 2, 4);
    var foe = test.spawn(EntityType.HUSK, 12, 2, 4);
    try {
      var home = dragon.blockPosition().east(4);
      dragon.setNest(home);
      setTrust(dragon, owner, 100);
      setTrust(dragon, visitor, 100);
      var horn = item("command_horn");
      use(owner, dragon, horn);
      test.assertTrue(
          dragon.companion.follows(owner.getUUID()) && !owner.isPassenger(),
          "A rider species can be led on foot");
      owner.tickCount++;
      owner.setLastHurtMob(foe);
      dragon.aiStep();
      test.assertTrue(dragon.getTarget() == null, "Follow does not assist in attacks");
      horn.use(level, owner, InteractionHand.MAIN_HAND);
      use(owner, dragon, horn);
      var post = dragon.blockPosition();
      var saved = dragon.saveWithoutId(new CompoundTag());
      test.assertTrue(
          saved.getString("CompanionOrder").equals("stay")
              && saved.getLong("CompanionPost") == post.asLong(),
          "Wait saves the chosen spot");
      var displaced = saved.copy();
      displaced.putString("CompanionDimension", "minecraft:the_nether");
      dragon.load(displaced);
      test.assertFalse(dragon.companion.assigned(), "A wait post belongs to its own dimension");
      dragon.load(saved);
      use(visitor, dragon, item("command_horn"));
      test.assertTrue(
          dragon.companion.follows(owner.getUUID()) && dragon.companion.destination().equals(post),
          "A second trusted player cannot overwrite Wait");
      dragon.load(saved);
      dragon.aiStep();
      test.assertTrue(
          dragon.companion.follows(owner.getUUID()) && dragon.getRestrictCenter().equals(post),
          "Wait survives reload and a second player cannot take over");
      horn.use(level, owner, InteractionHand.MAIN_HAND);
      use(owner, dragon, horn);
      test.assertTrue(
          dragon.companion.destination().equals(home), "Return targets the original nest");
      horn.use(level, owner, InteractionHand.MAIN_HAND);
      use(owner, dragon, horn);
      owner.tickCount++;
      owner.setLastHurtByMob(foe);
      dragon.aiStep();
      test.assertTrue(dragon.getTarget() == foe, "Guard reacts to an attack on its keeper");
      foe.discard();
      dragon.aiStep();
      var hay = post.east(2).below();
      level.setBlockAndUpdate(hay, Blocks.HAY_BLOCK.defaultBlockState());
      owner.setShiftKeyDown(true);
      horn.useOn(
          new UseOnContext(
              owner,
              InteractionHand.MAIN_HAND,
              new BlockHitResult(Vec3.atCenterOf(hay), Direction.UP, hay, false)));
      test.assertTrue(
          dragon.getNest().equals(hay.above()), "One bonded partner adopts the settlement site");
    } finally {
      dragon.discard();
      foe.discard();
      level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
      level.removePlayerImmediately(visitor, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "survival_commands", timeoutTicks = 300)
  public static void waitingDragonStaysBehindAndReturnsHomeOnFoot(GameTestHelper test) {
    var level = test.getLevel();
    var owner = DragonReputationGameTests.player(level, "DrakeGuide");
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 6, 2, 4);
    var post = dragon.blockPosition();
    var home = post.east(8);
    for (int x = -1; x <= 10; x++)
      for (int z = -2; z <= 2; z++) {
        level.setBlockAndUpdate(post.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        level.removeBlock(post.offset(x, 0, z), false);
        level.removeBlock(post.offset(x, 1, z), false);
      }
    dragon.setNest(home);
    setTrust(dragon, owner, 100);
    var horn = item("command_horn");
    owner.setItemInHand(InteractionHand.MAIN_HAND, horn);
    horn.use(level, owner, InteractionHand.MAIN_HAND);
    use(owner, dragon, horn);
    owner.setPos(Vec3.atCenterOf(home));
    test.startSequence()
        .thenIdle(45)
        .thenExecute(
            () -> {
              test.assertTrue(
                  dragon.companion.active() && post.closerToCenterThan(dragon.position(), 2),
                  "Wait holds position after its keeper leaves");
              horn.use(level, owner, InteractionHand.MAIN_HAND);
              use(owner, dragon, horn);
              owner.setPos(Vec3.atCenterOf(post.west(3)));
            })
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    !dragon.companion.assigned() && home.closerToCenterThan(dragon.position(), 2.3),
                    "Return walks home and releases the order"))
        .thenExecute(
            () -> {
              dragon.discard();
              level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            })
        .thenSucceed();
  }

  private SurvivalGameTests() {}
}
