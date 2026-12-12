package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.reputation.DragonReputationGameTests;
import io.github.meistermods.dragonous.world.DragonNests;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExpeditionGameTests {
  @GameTest(template = "empty", batch = "expedition")
  public static void atlasRoutesStayInsideTheWorldBorder(GameTestHelper test) {
    var world = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    var player = DragonReputationGameTests.player(world, "BorderScout");
    var survey = Survey.get(world);
    var border = world.getWorldBorder();
    var original = border.createSettings();
    try {
      border.setCenter(0, 0);
      border.setSize(4096);
      player.setPos(2045, 75, -2045);
      var choices = survey.entries(player);
      test.assertTrue(
          choices.size() == 7 && choices.stream().allMatch(e -> border.isWithinBounds(e.pos())),
          "An edge player needs reachable alternatives for all seven regions");
      var first = choices.get(0);
      player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ATLAS.get()));
      test.assertTrue(survey.select(player, first), "Select an accessible landmark");
      border.setCenter(player.getX(), player.getZ());
      border.setSize(96);
      survey.tick(player);
      test.assertTrue(
          survey.entries(player).isEmpty()
              && !survey.stopGuiding(player)
              && !survey.select(player, first),
          "A border change invalidates open menus and active directions");
    } finally {
      border.applySettings(original);
      world.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "expedition")
  public static void waypointsRespectTheVerticalAxisAndTheMapCompass(GameTestHelper test) {
    var pos = new BlockPos(-81, 75, 42);
    test.assertTrue(
        Survey.directions(pos, pos.above(12))
                .equals(Component.translatable("atlas.dragonous.above", 12))
            && Survey.directions(pos, pos.below(35))
                .equals(Component.translatable("atlas.dragonous.below", 35)),
        "An island or a canyon directly overhead or below cannot be north");
    var targets =
        java.util.List.of(
            pos.north(8),
            pos.north(8).east(8),
            pos.east(8),
            pos.east(8).south(8),
            pos.south(8),
            pos.south(8).west(8),
            pos.west(8),
            pos.west(8).north(8));
    for (int i = 0; i < targets.size(); i++) {
      var expected =
          Component.translatable(
              "atlas.dragonous.trail",
              Component.translatable("atlas.dragonous.direction." + i),
              i % 2 == 0 ? 8L : 11L,
              -4);
      test.assertTrue(
          expected.equals(Survey.directions(pos, targets.get(i).below(4))),
          "Incorrect bearing or distance for heading " + i);
    }
    test.succeed();
  }

  @GameTest(template = "territory", batch = "expedition")
  public static void activeCampRemainsSelectableWhenTheMapFills(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "Trailblazer");
    var survey = Survey.get(level);
    try {
      var id = player.getUUID();
      var camp = player.blockPosition().east(200);
      survey.pin(id, Survey.Site.CAMP, camp);
      survey.guide(player, camp);
      for (int i = 1; i <= 35; i++) survey.pin(id, Survey.Site.CAMP, camp.north(8 * i));
      var saved = Survey.load(survey.save(new CompoundTag()));
      test.assertTrue(
          saved.pins(id).size() == 28
              && saved.pins(id).contains(new Survey.Pin(Survey.Site.CAMP, camp)),
          "Keep an active destination when replacing old map pins");
      test.assertTrue(
          saved.pins(id).get(0).point().equals(camp.north(280)), "Keep the newest camp");
      test.succeed();
    } finally {
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
  }

  @GameTest(template = "territory", batch = "expedition")
  public static void aTravelerCanStopGuidanceAwayFromTheOriginalRegion(GameTestHelper test) {
    var level = test.getLevel();
    var player = DragonReputationGameTests.player(level, "MapReader");
    var survey = Survey.get(level);
    try {
      var map = new ItemStack(ModItems.ATLAS.get());
      player.setItemInHand(InteractionHand.MAIN_HAND, map);
      survey.guide(player, player.blockPosition().east(1000));
      player.setShiftKeyDown(true);
      map.use(level, player, InteractionHand.MAIN_HAND);
      test.assertTrue(
          player.containerMenu == player.inventoryMenu, "Sneak-use in air cancels guidance");
      map.use(level, player, InteractionHand.MAIN_HAND);
      test.assertTrue(
          player.containerMenu instanceof JournalMenu,
          "With no active destination the atlas opens normally");
      player.closeContainer();
      test.succeed();
    } finally {
      level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
  }

  @GameTest(template = "territory", batch = "expedition", timeoutTicks = 300)
  public static void visitsArePersonalAndCannotBeFarmed(GameTestHelper test) {
    var w = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    var player = DragonReputationGameTests.player(w, "Explorer");
    var other = DragonReputationGameTests.player(w, "MapGuest");
    var atlas = Survey.get(w);
    try {
      var p = Frontier.EVERFROST.nearest(w.getSeed(), BlockPos.ZERO).center();
      player.setPos(p.getX() + .5, p.getY(), p.getZ() + .5);
      player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ATLAS.get()));
      atlas.tick(player);
      atlas.tick(player);
      atlas.pin(player.getUUID(), Survey.Site.CAMP, p);
      var copy = Survey.load(atlas.save(new CompoundTag()));
      test.assertTrue(
          copy.explored(player.getUUID()) == 1
              && player.getInventory().countItem(ModItems.MANA_CRYSTAL.get()) == 1,
          "First visit once");
      test.assertTrue(
          copy.explored(other.getUUID()) == 0 && copy.pins(other.getUUID()).isEmpty(),
          "No shared pins");
      test.assertTrue(
          copy.entries(player).size() == 8 && copy.entries(other).size() == 7,
          "Only personal locations");
      var held = player.getMainHandItem();
      held.use(w, player, InteractionHand.MAIN_HAND);
      test.assertTrue(player.containerMenu instanceof JournalMenu, "Real Forge journal");
      var menu = (JournalMenu) player.containerMenu;
      test.assertFalse(
          menu.clickMenuButton(other, 1)
              || menu.clickMenuButton(player, -1)
              || menu.clickMenuButton(player, 100),
          "No spoofed or foreign target");
      test.assertTrue(menu.clickMenuButton(player, 2), "Chooses one of the server's targets");
      test.assertFalse(
          menu.clickMenuButton(player, JournalMenu.REMOVE_PIN + 2)
              || menu.clickMenuButton(other, JournalMenu.REMOVE_PIN + 7),
          "Cannot remove waystones or other players' locations");
      atlas.pin(player.getUUID(), Survey.Site.NEST, p.east(12));
      test.assertTrue(
          menu.clickMenuButton(player, JournalMenu.REMOVE_PIN + 7)
              && atlas.pins(player.getUUID()).size() == 1
              && atlas.pins(player.getUUID()).get(0).type() == Survey.Site.NEST,
          "Delete by snapshot identity, not live list position");
      test.assertFalse(
          menu.clickMenuButton(player, JournalMenu.REMOVE_PIN + 7), "No stale deletion");
      test.assertFalse(
          menu.clickMenuButton(player, 7), "A deleted camp cannot become the destination again");
      player.closeContainer();
      test.assertFalse(menu.clickMenuButton(player, 0), "Expired menu");
      test.succeed();
    } finally {
      w.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
      w.removePlayerImmediately(other, Entity.RemovalReason.DISCARDED);
    }
  }

  @GameTest(template = "territory", batch = "expedition")
  public static void chronicleIsBoundedAndStable(GameTestHelper test) {
    Chronicle log = new Chronicle();
    for (int i = 1; i <= 200; i++) log.add(i, new BlockPos(-1, 0, -3), Chronicle.Event.TREATY);
    log.add(200, new BlockPos(-1, 0, -3), Chronicle.Event.TREATY);
    log = Chronicle.load(log.save(new CompoundTag()));
    var lines = log.entries();
    test.assertTrue(
        lines.size() == Chronicle.CAPACITY
            && lines.get(0).value() == 200
            && lines.get(0).note().getString().equals("×2"),
        "Chronicle folds matching events and retains newest");
    test.succeed();
  }

  @GameTest(template = "territory", batch = "expedition")
  public static void iceAndHeatHaveEquipmentAlternatives(GameTestHelper test) {
    var w = test.getLevel().getServer().getLevel(DragonNests.DRAGON_WILDS);
    var player = DragonReputationGameTests.player(w, "Mountaineer");
    try {
      var p = Frontier.EVERFROST.nearest(w.getSeed(), BlockPos.ZERO).center().above(6);
      w.getChunkAt(p);
      player.setPos(p.getX(), p.getY(), p.getZ());
      test.assertTrue(
          w.getBiome(p).is(Frontier.EVERFROST.key())
              && w.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) <= p.getY(),
          "Open sky over a real Everfrost shrine");
      FrontierWeather.expose(player, Frontier.EVERFROST);
      test.assertTrue(player.getTicksFrozen() > 0, "Cold without gear");
      player.setTicksFrozen(0);
      player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
      FrontierWeather.expose(player, Frontier.EVERFROST);
      test.assertTrue(player.getTicksFrozen() == 0, "Boots protect");
      player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
      var focus = new ItemStack(ModItems.DRAGON_FOCUS.get());
      focus.getOrCreateTag().putInt("School", DragonBreath.FIRE.ordinal());
      focus.getOrCreateTag().putInt("Charge", 2);
      player.setItemInHand(InteractionHand.OFF_HAND, focus);
      player.tickCount = 200;
      FrontierWeather.expose(player, Frontier.EVERFROST);
      test.assertTrue(
          player.getTicksFrozen() == 0 && focus.getTag().getInt("Charge") == 1,
          "An attuned focus pays for warmth");
      player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
      player.setOnGround(false);
      player.setDeltaMovement(.2, .4, -.1);
      player.fallDistance = 0;
      FrontierWeather.updraft(player);
      test.assertTrue(
          player.getDeltaMovement().y == .4 && !player.hasEffect(MobEffects.LEVITATION),
          "A jump or a rising gust completes its arc");
      player.fallDistance = .1f;
      player.setDeltaMovement(.2, -.1, -.1);
      FrontierWeather.updraft(player);
      test.assertTrue(
          player.getDeltaMovement().y > .7
              && player.fallDistance == 0
              && player.getDeltaMovement().x == .2
              && player.getDeltaMovement().z == -.1,
          "Vanilla elytra catch the next gust and keep horizontal movement");
      test.assertTrue(
          player.getEffect(MobEffects.LEVITATION).getDuration() == 6,
          "A gust is a short vanilla lift");
      player.setDeltaMovement(0, -.2, 0);
      player.fallDistance = .2f;
      FrontierWeather.updraft(player);
      test.assertTrue(
          player.getDeltaMovement().y < 0, "An existing levitation effect has priority");
      player.removeEffect(MobEffects.LEVITATION);
      player.setShiftKeyDown(true);
      FrontierWeather.updraft(player);
      test.assertTrue(
          player.getDeltaMovement().y < 0 && !player.hasEffect(MobEffects.LEVITATION),
          "Crouching releases the updraft");
      player.setShiftKeyDown(false);
      player.getItemBySlot(EquipmentSlot.CHEST).setDamageValue(Items.ELYTRA.getMaxDamage() - 1);
      FrontierWeather.updraft(player);
      test.assertTrue(
          player.getDeltaMovement().y < 0 && !player.hasEffect(MobEffects.LEVITATION),
          "A broken glider cannot catch the wind");
      test.succeed();
    } finally {
      w.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }
  }

  @GameTest(template = "territory", batch = "expedition")
  public static void censusMovesRealResidentsWithoutSpawningOrKillingAnything(GameTestHelper test) {
    var w = test.getLevel();
    var census = new RegionalEcology();
    var d = test.spawn(ModAnimals.type(DragonSpecies.DRAKE), 5, 2, 4);
    d.setNoAi(true);
    var p = new BlockPos(-991200, 80, 456789);
    d.setNest(p);
    census.born(w, d);
    census.observe(w, d);
    var area = census.region(w, p);
    test.assertTrue(area.total() == 1 && area.births() == 1, "Repeated samples are not births");
    census.update(500000);
    test.assertTrue(
        d.isAlive() && area.total() == 1 && area.forage() == 100 && !w.hasChunkAt(p),
        "Abstract update affects only resources");
    d.setNest(p.east(512));
    census.observe(w, d);
    census = RegionalEcology.load(census.save(new CompoundTag()));
    test.assertTrue(
        census.region(w, p).total() == 0 && census.region(w, d.getNest()).total() == 1,
        "One home after migration and reload");
    census.remove(w, d.getUUID(), true, d.getNest());
    census.remove(w, d.getUUID(), true, d.getNest());
    test.assertTrue(
        census.region(w, d.getNest()).deaths() == 1 && census.region(w, d.getNest()).total() == 0,
        "Death once per UUID");
    d.discard();
    test.succeed();
  }
}
