package io.github.meistermods.dragonous.entity;

import static io.github.meistermods.dragonous.entity.DragonBondGameTests.setTrust;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.sanctuary.Facility;
import io.github.meistermods.dragonous.sanctuary.Sanctuary;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SanctuaryGameTests {
  @GameTest(template = "territory", batch = "treatment")
  public static void interruptedTreatmentKeepsTheLastSunbloom(GameTestHelper test) {
    var world = test.getLevel();
    var owner = DragonReputationGameTests.player(world, "Orderly");
    var post = place(test, owner);
    var bed = post.getBlockPos().west(2);
    world.setBlockAndUpdate(bed, Blocks.BREWING_STAND.defaultBlockState());
    var herb = ModItems.SUNBLOOM.get().asItem();
    post.supplies().setItem(6, new ItemStack(herb));
    var d = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 10, 1, 4);
    var monitor =
        new Object() {
          boolean blocked = true;
          int attempts;

          @SubscribeEvent
          public void onHeal(LivingHealEvent event) {
            if (event.getEntity() == d) {
              attempts++;
              if (blocked) event.setCanceled(true);
            }
          }
        };
    MinecraftForge.EVENT_BUS.register(monitor);
    try {
      d.setNoAi(false);
      d.setNest(d.blockPosition());
      setTrust(d, owner, 75);
      float health = d.getMaxHealth() - 12;
      d.setHealth(health);
      var visit = new DragonWork(d);
      test.assertTrue(
          visit.invite(post, owner, post.facilities()), "A wounded dragon chooses treatment");
      for (int i = 0; i < 12; i++) visit.tick();
      test.assertTrue(
          monitor.attempts == 1 && d.getHealth() == health, "Forge canceled the actual heal");
      test.assertTrue(
          post.visits() == 0 && post.supplies().getItem(6).is(herb),
          "Denied healing must preserve the original supply slot");
      monitor.blocked = false;
      var next = new DragonWork(d);
      test.assertTrue(
          next.invite(post, owner, post.facilities()), "Subsequent treatment remains possible");
      for (int i = 0; i < 12; i++) next.tick();
      test.assertTrue(
          post.visits() == 1 && post.supplies().isEmpty() && d.getHealth() == health + 8,
          "Only successful treatment consumes a flower");
    } finally {
      MinecraftForge.EVENT_BUS.unregister(monitor);
      d.discard();
      leave(owner);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "treatment")
  public static void runwayRequiresFallProtection(GameTestHelper test) {
    var world = test.getLevel();
    var pad = test.absolutePos(new BlockPos(14, 1, 4)).atY(world.getMaxBuildHeight() - 6);
    var original = world.getBlockState(pad);
    world.setBlockAndUpdate(pad, Blocks.SMOOTH_STONE.defaultBlockState());
    test.runAfterDelay(
        6,
        () -> {
          var pilot = DragonReputationGameTests.player(world, "Pilot");
          var monitor =
              new Object() {
                boolean blocked = true;

                @SubscribeEvent
                public void onEffect(MobEffectEvent.Applicable event) {
                  if (blocked
                      && event.getEntity() == pilot
                      && event.getEffectInstance().getEffect() == MobEffects.SLOW_FALLING)
                    event.setResult(Event.Result.DENY);
                }
              };
          MinecraftForge.EVENT_BUS.register(monitor);
          try {
            pilot.setPos(pad.getX() + .5, pad.getY() + 1, pad.getZ() + .5);
            pilot.setOnGround(true);
            var previous = pilot.getDeltaMovement();
            test.assertTrue(SanctuaryLabor.readyForLaunch(pilot, pad), "A clear runway");
            test.assertTrue(
                !SanctuaryLabor.launch(pilot, pad) && previous.equals(pilot.getDeltaMovement()),
                "Do not launch a player who cannot receive Slow Falling");
            monitor.blocked = false;
            test.assertTrue(
                SanctuaryLabor.launch(pilot, pad)
                    && pilot.hasEffect(MobEffects.SLOW_FALLING)
                    && pilot.getDeltaMovement().y > 1,
                "Launch with protection after the restriction ends");
          } finally {
            MinecraftForge.EVENT_BUS.unregister(monitor);
            world.setBlockAndUpdate(pad, original);
            leave(pilot);
          }
          test.succeed();
        });
  }

  private static final BlockPos POST = new BlockPos(14, 1, 4);

  private static Sanctuary place(GameTestHelper test, ServerPlayer player) {
    var p = test.absolutePos(POST);
    var level = test.getLevel();
    // Make the path independent of the flat test world's terrain and previous structures.
    for (int x = 0; x < 24; x++)
      for (int z = 0; z < 9; z++) {
        test.setBlock(x, 0, z, Blocks.STONE);
        for (int h = 1; h <= 4; h++) test.setBlock(x, h, z, Blocks.AIR);
      }
    player.setPos(p.getX() + .5, p.getY(), p.getZ() + 2.5);
    level.setBlockAndUpdate(p, ModItems.SANCTUARY_MARKER.get().defaultBlockState());
    var post = Sanctuary.at(level, p);
    post.claim(player);
    return post;
  }

  private static void leave(ServerPlayer p) {
    p.closeContainer();
    p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
  }

  private static ItemStack horn() {
    return new ItemStack(
        ForgeRegistries.ITEMS.getValue(
            ResourceLocation.fromNamespaceAndPath("dragonous", "command_horn")));
  }

  @GameTest(template = "territory", batch = "visits", timeoutTicks = 440)
  public static void hungryResidentWalksToTrough(GameTestHelper test) {
    var world = test.getLevel();
    var owner = DragonReputationGameTests.player(world, "Rancher");
    var post = place(test, owner);
    var trough = post.getBlockPos().west(2);
    world.setBlockAndUpdate(trough, Blocks.HAY_BLOCK.defaultBlockState());
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 4, 1, 4);
    dragon.setNest(dragon.blockPosition());
    setTrust(dragon, owner, 34);
    dragon.setHunger(10);
    post.supplies().setItem(0, new ItemStack(Items.BEEF, 2));
    test.assertFalse(
        dragon.inviteTo(post, owner, post.facilities()), "Shy dragon does not volunteer");
    setTrust(dragon, owner, 70);
    test.assertTrue(dragon.inviteTo(post, owner, post.facilities()), "Eligible resident");
    test.assertTrue(
        dragon.getHunger() == 10 && post.visits() == 0, "A distant trough cannot feed by itself");
    test.succeedWhen(
        () -> {
          test.assertTrue(
              post.visits() == 1 && dragon.getHunger() == 17,
              "Waiting for dragon to actually arrive at trough: " + dragon.blockPosition());
          test.assertTrue(
              trough.closerToCenterThan(dragon.position(), 4)
                  && post.supplies().countItem(Items.BEEF) == 1,
              "One visit consumes one ration");
          leave(owner);
        });
  }

  @GameTest(template = "territory", batch = "sanctuary", timeoutTicks = 300)
  public static void anEnabledReservoirChargesAtAHungerCost(GameTestHelper test) {
    var world = test.getLevel();
    var owner = DragonReputationGameTests.player(world, "Artisan");
    var post = place(test, owner);
    world.setBlockAndUpdate(post.getBlockPos().west(2), Blocks.AMETHYST_BLOCK.defaultBlockState());
    var d = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 10, 1, 4);
    d.setGrowthStage(5);
    d.setNest(d.blockPosition());
    setTrust(d, owner, 100);
    d.setHealth(d.getMaxHealth());
    d.setHunger(20);
    test.assertFalse(d.inviteTo(post, owner, post.facilities()), "Jobs start disabled");
    post.inspect(owner, horn());
    test.assertTrue(d.inviteTo(post, owner, post.facilities()), "Volunteers when fed and trusted");
    test.succeedWhen(
        () -> {
          test.assertTrue(post.energy() > 0, "Waiting for a visit");
          test.assertTrue(post.projects() == 1 && d.getHunger() == 18, "Work costs hunger");
          var copy = post.saveWithoutMetadata();
          post.load(copy);
          var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
          int before = post.energy();
          post.inspect(owner, focus);
          test.assertTrue(
              post.energy() == 0 && focus.getOrCreateTag().getInt("Charge") == before,
              "Energy transfer is conserved");
          test.assertFalse(d.inviteTo(post, owner, post.facilities()), "Must rest after labour");
          leave(owner);
        });
  }

  @GameTest(template = "territory", batch = "sanctuary")
  public static void gearHasOneKeeperAndSurvivesReload(GameTestHelper test) {
    var world = test.getLevel();
    var a = DragonReputationGameTests.player(world, "Porter");
    var b = DragonReputationGameTests.player(world, "Stranger");
    var d = test.spawn(ModAnimals.type(DragonSpecies.SKY_DRAGON), 9, 1, 4);
    d.setGrowthStage(5);
    d.setNoAi(true);
    try {
      a.setPos(d.position().add(1.7, 0, 0));
      b.setPos(d.position().add(-1.7, 0, 0));
      var bag = new ItemStack(ModItems.PANNIERS.get());
      a.setItemInHand(InteractionHand.MAIN_HAND, bag);
      d.mobInteract(a, InteractionHand.MAIN_HAND);
      test.assertTrue(!bag.isEmpty() && !d.hasPanniers(), "No trust no pack");
      setTrust(d, a, 70);
      setTrust(d, b, 100);
      d.mobInteract(a, InteractionHand.MAIN_HAND);
      test.assertTrue(
          bag.isEmpty() && d.hasPanniers() && a.containerMenu instanceof ChestMenu,
          "A nine-slot pack can be opened on a sky dragon");
      d.cargo.setItem(2, new ItemStack(Items.IRON_INGOT, 4));
      d.cargo.setItem(8, new ItemStack(Items.IRON_INGOT, 2));
      a.closeContainer();
      var tag = new CompoundTag();
      d.addAdditionalSaveData(tag);
      d.readAdditionalSaveData(tag);
      b.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STRING));
      d.mobInteract(b, InteractionHand.MAIN_HAND);
      test.assertTrue(
          !d.cargo.stillValid(b) && b.containerMenu == b.inventoryMenu,
          "Trust alone cannot open someone else's satchels");
      test.assertTrue(
          d.cargo.stillValid(a) && d.cargo.countItem(Items.IRON_INGOT) == 6, "Cargo persists");
      test.assertTrue(
          d.cargo.getItem(2).getCount() == 4 && d.cargo.getItem(8).getCount() == 2,
          "Player's layout survives a reload");
      a.setShiftKeyDown(true);
      a.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STRING));
      d.mobInteract(a, InteractionHand.MAIN_HAND);
      test.assertTrue(d.hasPanniers(), "Unload before unbuckling");
      d.cargo.clearContent();
      d.mobInteract(a, InteractionHand.MAIN_HAND);
      test.assertTrue(
          !d.hasPanniers() && a.getInventory().countItem(ModItems.PANNIERS.get()) == 1,
          "Unbuckle once");
      test.succeed();
    } finally {
      leave(a);
      leave(b);
    }
  }

  @GameTest(template = "territory", batch = "sanctuary")
  public static void allSpeciesAndElementsCanHelpWithoutCombatOrders(GameTestHelper test) {
    var w = test.getLevel();
    var p = DragonReputationGameTests.player(w, "Artificer");
    test.killAllEntitiesOfClass(Zombie.class);
    var post = place(test, p);
    var table = post.getBlockPos().west(2);
    w.setBlockAndUpdate(table, Blocks.SMITHING_TABLE.defaultBlockState());
    var d = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 10, 1, 4);
    d.setNoAi(true);
    try {
      for (var element : DragonBreath.values()) {
        var nest = table;
        for (int i = 0; i < 96 && DragonBreath.forNest(w, nest) != element; i++) nest = nest.east();
        test.assertTrue(DragonBreath.forNest(w, nest) == element, "Fixture nest for " + element);
        d.setNest(nest);
        var supply =
            switch (element) {
              case FIRE -> Items.RAW_COPPER;
              case ICE -> Items.WATER_BUCKET;
              case POISON -> Items.GLASS_BOTTLE;
              case CURSE -> Items.AMETHYST_SHARD;
            };
        post.supplies().clearContent();
        test.assertFalse(SanctuaryLabor.available(d, p, post, table), "Wait for material");
        post.supplies().setItem(8, new ItemStack(supply));
        test.assertTrue(
            SanctuaryLabor.available(d, p, post, table)
                && SanctuaryLabor.perform(d, p, post, table),
            "Request " + element);
        test.assertTrue(post.supplies().countItem(supply) == 0, "Consumes one input");
        test.assertTrue(
            switch (element) {
              case FIRE -> post.supplies().countItem(Items.COPPER_INGOT) == 1;
              case ICE ->
                  post.supplies().countItem(Items.ICE) == 1
                      && post.supplies().countItem(Items.BUCKET) == 1;
              case POISON ->
                  post.supplies()
                      .hasAnyMatching(
                          s -> s.is(Items.POTION) && PotionUtils.getPotion(s) == Potions.POISON);
              case CURSE -> p.hasEffect(MobEffects.DAMAGE_RESISTANCE);
            },
            "Unique benefit for " + element);
      }
      var sky = test.spawn(ModAnimals.type(DragonSpecies.SKY_DRAGON), 8, 1, 4);
      test.assertTrue(
          SanctuaryLabor.perform(sky, p, post, table) && p.hasEffect(MobEffects.MOVEMENT_SPEED),
          "Scout return");
      var wyvern = test.spawn(ModAnimals.type(DragonSpecies.WYVERN), 5, 1, 5);
      var foe = test.spawn(EntityType.ZOMBIE, 5, 1, 2);
      foe.setNoAi(true);
      test.assertTrue(
          SanctuaryLabor.perform(wyvern, p, post, table) && wyvern.getTarget() == foe,
          "Wyvern selects a visible monster");
      foe.discard();
      wyvern.discard();
      sky.discard();
      d.discard();
      test.succeed();
    } finally {
      leave(p);
    }
  }

  @GameTest(template = "territory", batch = "sanctuary")
  public static void facilitiesAndTransactionsRespectOwnerAndSpace(GameTestHelper test) {
    var world = test.getLevel();
    var a = DragonReputationGameTests.player(world, "Custodian");
    var b = DragonReputationGameTests.player(world, "Neighbour");
    try {
      var post = place(test, a);
      b.setPos(a.position());
      var table = post.getBlockPos().west(2);
      world.setBlockAndUpdate(table, Blocks.SMITHING_TABLE.defaultBlockState());
      world.setBlockAndUpdate(table.above(), Blocks.OBSIDIAN.defaultBlockState());
      post.inspect(b, horn());
      test.assertFalse(
          post.working() || post.supplies().stillValid(b),
          "No cross-player toggle or supply access");
      var drake = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 10, 1, 4);
      test.assertFalse(SanctuaryLabor.perform(drake, a, post, table), "Higher tiers protected");
      world.setBlockAndUpdate(table.above(), Blocks.STONE.defaultBlockState());
      world.setBlockAndUpdate(table.above().north(), Blocks.STONE.defaultBlockState());
      test.assertTrue(
          SanctuaryLabor.perform(drake, a, post, table)
              && world.isEmptyBlock(table.above())
              && world.getBlockState(table.above().north()).is(Blocks.STONE),
          "Only designated workpiece breaks");
      for (int i = 0; i < 9; i++) post.supplies().setItem(i, new ItemStack(Items.DIRT, 64));
      post.supplies().setItem(0, new ItemStack(Items.WATER_BUCKET));
      test.assertFalse(
          SanctuaryLabor.consume(
              post,
              s -> s.is(Items.WATER_BUCKET),
              new ItemStack(Items.BUCKET),
              new ItemStack(Items.ICE)),
          "Insufficient room");
      test.assertTrue(
          post.supplies().getItem(0).is(Items.WATER_BUCKET), "Nothing consumed on full inventory");
      post.supplies().setItem(1, ItemStack.EMPTY);
      test.assertTrue(
          SanctuaryLabor.consume(
              post,
              s -> s.is(Items.WATER_BUCKET),
              new ItemStack(Items.BUCKET),
              new ItemStack(Items.ICE)),
          "Space now available");
      var copy = post.saveWithoutMetadata();
      post.load(copy);
      test.assertTrue(
          post.belongsTo(a)
              && post.supplies().countItem(Items.BUCKET) == 1
              && post.supplies().countItem(Items.ICE) == 1,
          "Storage survives reload");
      var pad = post.getBlockPos().east(2);
      world.setBlockAndUpdate(pad, Blocks.HONEYCOMB_BLOCK.defaultBlockState());
      test.assertTrue(
          Sanctuary.hatchery(world, pad.above(), a.getUUID())
              && !Sanctuary.hatchery(world, pad.above(), b.getUUID()),
          "Keeper's own hatchery");
      world.setBlockAndUpdate(pad, Blocks.SMOOTH_STONE.defaultBlockState());
      test.assertTrue(post.facilities().containsKey(Facility.RUNWAY), "Clear landing apron");
      world.setBlockAndUpdate(pad.above(), Blocks.STONE.defaultBlockState());
      test.assertFalse(post.facilities().containsKey(Facility.RUNWAY), "Obstructed apron");
      test.succeed();
    } finally {
      leave(a);
      leave(b);
    }
  }
}
