package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.frontier.Chronicle;
import io.github.meistermods.dragonous.frontier.JournalMenu;
import io.github.meistermods.dragonous.frontier.Survey;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.village.HamletLedger.Hamlet;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class TownWorks {
  private TownWorks() {}

  static Component text(String key, Object... args) {
    return Component.translatable("town.dragonous." + key, args);
  }

  @SubscribeEvent
  public static void visit(PlayerInteractEvent.EntityInteract event) {
    var p = event.getEntity();
    var stack = event.getItemStack();
    if (event.getHand() != InteractionHand.MAIN_HAND
        || !(event.getTarget() instanceof HamletResident resident)
        || p.isSpectator()
        || !p.isAlive()
        || !p.canReach(resident, 0)
        || !p.hasLineOfSight(resident)) return;
    if (resident.patrolTarget() == null
        && !stack.is(ModItems.ATLAS.get())
        && !stack.is(ModItems.CHRONICLE.get())) return;
    if (p instanceof ServerPlayer player) {
      if (!resident.canDiscussIncident(player) || resident.isTrading())
        player.displayClientMessage(text("busy"), true);
      else {
        var world = player.serverLevel();
        var ledger = HamletLedger.get(world);
        var home = ledger.community(resident);
        if (!home.center.closerToCenterThan(player.position(), 56))
          player.displayClientMessage(text("away_home"), true);
        else if (stack.is(ModItems.CHRONICLE.get())
            && player.isShiftKeyDown()
            && world.dimension().equals(DragonNests.DRAGON_WILDS)
            && (resident.occupation() == HamletOccupation.SHEPHERD
                || resident.occupation() == HamletOccupation.CARTOGRAPHER)) {
          if (!resident.canGiveWork(player)) player.displayClientMessage(text("busy"), true);
          else {
            int reports = Survey.get(world).studyVisit(player);
            if (reports > 0) {
              home.grow(reports);
              ledger.setDirty();
              world.onReputationEvent(ReputationEventType.TRADE, player, resident);
            }
          }
        } else if (stack.is(ModItems.CHRONICLE.get())) report(player, ledger, home);
        else if (!resident.canGiveWork(player) && !player.isShiftKeyDown())
          player.displayClientMessage(text("busy"), true);
        else {
          Survey.get(world).pin(player.getUUID(), Survey.Site.HAMLET, home.center);
          player.displayClientMessage(ledger.roads.travel(player, resident), false);
        }
      }
    }
    event.setCancellationResult(InteractionResult.sidedSuccess(p.level().isClientSide));
    event.setCanceled(true);
  }

  static void report(ServerPlayer player, HamletLedger ledger, Hamlet home) {
    var entries = new ArrayList<JournalMenu.Entry>();
    var world = player.serverLevel();
    long now = world.getGameTime();
    var p = home.center;
    int residents =
        world
            .getEntitiesOfClass(
                HamletResident.class,
                new AABB(p).inflate(48),
                r -> p.equals(r.hamlet()) && r.isAlive() && r.patrolTarget() == null)
            .size();
    entries.add(
        new JournalMenu.Entry(
            p,
            0,
            text("name", text("tier" + home.tier), home.policy().label()),
            text(home.charter ? "settlers" : "locals", residents, home.progress)));
    entries.add(
        new JournalMenu.Entry(
            p, 0, text("build" + home.tier, home.goal()), text("materials" + home.tier)));
    entries.add(new JournalMenu.Entry(p, 0, text("site"), text("plot")));
    entries.add(
        new JournalMenu.Entry(p, 0, text("links", home.links, home.blocked), text("courier")));
    entries.add(new JournalMenu.Entry(p, 0, text("diplomacy"), text("offering")));
    entries.add(
        new JournalMenu.Entry(
            p, 0, text("festival"), home.festivalUntil > now ? text("celebrate") : text("feast")));
    ledger.roads.describe(home, entries, now);
    JournalMenu.open(player, JournalMenu.View.TOWN, p, text("title"), entries);
  }

  @SubscribeEvent
  public static void plan(PlayerInteractEvent.RightClickBlock event) {
    var player = event.getEntity();
    var pos = event.getPos();
    var level = event.getLevel();
    if (!player.isShiftKeyDown()
        || !player.isAlive()
        || player.isSpectator()
        || event.getHand() != InteractionHand.MAIN_HAND
        || !event.getItemStack().is(ModItems.CHRONICLE.get())
        || !player.canReach(pos, 0)) return;
    var state = level.getBlockState(pos);
    if (!state.is(Blocks.CRAFTING_TABLE) && !state.is(Blocks.BELL)) return;
    if (player instanceof ServerPlayer builder
        && level.mayInteract(player, pos)
        && player.mayBuild()) {
      var feedback = state.is(Blocks.BELL) ? charter(builder, pos) : build(builder, pos);
      builder.displayClientMessage(feedback, false);
    }
    event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    event.setCanceled(true);
  }

  // Reconfirm the same plot, price tier, anchor and dimension. A stale proposal never consumes
  // items.
  private static boolean confirmed(ServerPlayer player, BlockPos pos, BlockPos home, int tier) {
    var persistent = player.getPersistentData();
    String key = "dragonous:proposal";
    long now = player.level().getGameTime();
    String dim = player.level().dimension().location().toString();
    var data = persistent.getCompound(key);
    if (data.getLong("Site") == pos.asLong()
        && data.getLong("Town") == home.asLong()
        && data.getInt("Tier") == tier
        && dim.equals(data.getString("World"))
        && now < data.getLong("Until")) {
      persistent.remove(key);
      return true;
    }
    var next = new CompoundTag();
    next.putLong("Site", pos.asLong());
    next.putLong("Town", home.asLong());
    next.putString("World", dim);
    next.putInt("Tier", tier);
    next.putLong("Until", now + 200);
    persistent.put(key, next);
    return false;
  }

  static Component build(ServerPlayer p, BlockPos table) {
    var world = p.serverLevel();
    if (!world.getBlockState(table).is(Blocks.CRAFTING_TABLE)) return text("plot");
    var ledger = HamletLedger.get(world);
    var home = ledger.nearby(table, 40);
    if (home == null
        || world
            .getEntitiesOfClass(
                HamletResident.class,
                new AABB(table).inflate(48),
                r -> home.center.equals(r.hamlet()) && r.canGiveWork(p))
            .isEmpty()) return text("no_town");
    if (home.tier >= 4) return text("complete");
    if (home.progress < home.goal()) return text("required", home.progress, home.goal());
    var plan = new TownPlan(table, home);
    if (!plan.clear(p)) return text("no_space", plan.width(), plan.height());
    if (!plan.affordable(p)) return text("materials" + home.tier);
    if (!confirmed(p, table, home.center, home.tier))
      return text("confirm", text("materials" + home.tier));
    var job =
        switch (home.tier + 1) {
          case 2 -> HamletOccupation.MASON;
          case 3 -> HamletOccupation.CARTOGRAPHER;
          default -> HamletOccupation.APOTHECARY;
        };
    if (!plan.raise(
        p,
        () -> {
          for (var spot :
              List.of(table.south(), table.south(2), table.west(), table.east(), table.north())) {
            if (!world.isEmptyBlock(spot)
                || !world.isEmptyBlock(spot.above())
                || !world.mayInteract(p, spot)) continue;
            var citizen = spawn(world, spot, home.center, job);
            if (citizen != null) {
              citizen.setHousehold("works" + (home.tier + 1));
              return true;
            }
          }
          return false;
        })) return text("blocked");
    home.tier++;
    home.provision();
    ledger.setDirty();
    Chronicle.record(
        world,
        table,
        switch (home.tier) {
          case 2 -> Chronicle.Event.VILLAGE;
          case 3 -> Chronicle.Event.TOWN;
          default -> Chronicle.Event.CITADEL;
        });
    DragonProgress.award(p, home.tier == 4 ? "citadel" : "builder");
    return text("built", text("tier" + home.tier));
  }

  static Component charter(ServerPlayer p, BlockPos bell) {
    var world = p.serverLevel();
    if (!world.dimension().equals(DragonNests.DRAGON_WILDS)
        || !world.getBlockState(bell).is(Blocks.BELL)) return text("wilds");
    var ledger = HamletLedger.get(world);
    if (ledger.nearby(bell, 96) != null
        || !world
            .getEntitiesOfClass(
                HamletResident.class,
                new AABB(bell).inflate(64),
                d -> d.isAlive() && d.patrolTarget() == null)
            .isEmpty()) return text("settled");
    var beds = new ArrayList<BlockPos>();
    for (var spot : BlockPos.withinManhattan(bell, 6, 2, 6)) {
      if (!world.hasChunkAt(spot)) continue;
      var state = world.getBlockState(spot);
      if (state.getBlock() instanceof BedBlock
          && state.getValue(BedBlock.PART) == BedPart.FOOT
          && !state.getValue(BedBlock.OCCUPIED)
          && world.isEmptyBlock(spot.above())
          && world.isEmptyBlock(spot.above(2))
          && world.mayInteract(p, spot)
          && world.getWorldBorder().isWithinBounds(spot)) beds.add(spot.immutable());
      if (beds.size() == 2) break;
    }
    if (beds.size() < 2 || !canPay(p, Items.BREAD, 12) || !canPay(p, Items.EMERALD, 8))
      return text("charter");
    if (!confirmed(p, bell, bell, 0)) return text("confirm", text("charter"));
    var first = spawn(world, beds.get(0).above(), bell, HamletOccupation.FARMER);
    if (first == null) return text("blocked");
    var second = spawn(world, beds.get(1).above(), bell, HamletOccupation.BAKER);
    if (second == null) {
      first.discard();
      return text("blocked");
    }
    take(p, Items.BREAD, 12);
    take(p, Items.EMERALD, 8);
    var community = ledger.community(first);
    community.charter = true;
    ledger.setDirty();
    Survey.get(world).pin(p.getUUID(), Survey.Site.HAMLET, bell);
    Chronicle.record(world, bell, Chronicle.Event.CHARTER);
    DragonProgress.award(p, "charter");
    return text("founded");
  }

  @Nullable
  private static HamletResident spawn(
      ServerLevel w, BlockPos at, BlockPos home, HamletOccupation role) {
    if (!w.getServer().areNpcsEnabled()
        || !w.hasChunkAt(at)
        || !w.getWorldBorder().isWithinBounds(at)
        || !w.isInWorldBounds(at)) return null;
    var r = ModResidents.RESIDENT.get().create(w);
    if (r == null) return null;
    r.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, w.random.nextFloat() * 360, 0);
    if (!w.noCollision(r, r.getBoundingBox()) || w.containsAnyLiquid(r.getBoundingBox()))
      return null;
    ForgeEventFactory.onFinalizeSpawn(
        r, w, w.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null, null);
    r.setOccupation(role);
    r.setHome(at);
    r.setHamlet(home);
    r.setPersistenceRequired();
    return w.addFreshEntity(r) ? r : null;
  }

  static boolean canPay(ServerPlayer player, Item item, int count) {
    return player.getAbilities().instabuild || player.getInventory().countItem(item) >= count;
  }

  static void take(ServerPlayer player, Item item, int count) {
    if (player.getAbilities().instabuild) return;
    var inv = player.getInventory();
    for (int i = 0; i < inv.getContainerSize() && count > 0; i++) {
      var stack = inv.getItem(i);
      if (stack.is(item)) count -= stack.split(count).getCount();
    }
    inv.setChanged();
  }

  static boolean patrol(ServerLevel w, Hamlet home, Hamlet foreign) {
    if (w.getDifficulty() == Difficulty.PEACEFUL
        || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
        || !w.getServer().areNpcsEnabled()
        || !w.hasChunkAt(home.center)
        || w.getNearestPlayer(home.center.getX(), home.center.getY(), home.center.getZ(), 64, false)
            == null) return false;
    var nearby = w.getEntitiesOfClass(HamletResident.class, new AABB(home.center).inflate(40));
    if (nearby.stream().anyMatch(r -> home.center.equals(r.patrolTarget()))
        || nearby.stream()
            .noneMatch(
                r ->
                    home.center.equals(r.hamlet())
                        && r.isHunter()
                        && r.isAlive()
                        && r.patrolTarget() == null)) return false;
    for (var face : Direction.Plane.HORIZONTAL) {
      var edge = home.center.relative(face, 16);
      if (!w.hasChunksAt(edge.offset(-1, 0, -1), edge.offset(1, 0, 1))) continue;
      var at = w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, edge);
      if (Math.abs(at.getY() - home.center.getY()) > 4 || !w.getBlockState(at.below()).isSolid())
        continue;
      var visitor = spawn(w, at, foreign.center, HamletOccupation.HUNTER);
      if (visitor != null) {
        visitor.dispatch(home.center, w.getGameTime() + 2400);
        visitor.setCustomName(text("visitor"));
        Chronicle.record(w, home.center, Chronicle.Event.PATROL);
        return true;
      }
    }
    return false;
  }

  public static boolean atWar(HamletResident visitor) {
    return visitor.level() instanceof ServerLevel server
        && visitor.hamlet() != null
        && visitor.patrolTarget() != null
        && TradeRoutes.enemies(server, visitor.hamlet(), visitor.patrolTarget());
  }

  public static boolean adversaries(HamletResident first, HamletResident other) {
    if (first.hamlet() == null || other.hamlet() == null) return false;
    if (first.patrolTarget() != null)
      return other.patrolTarget() == null
          && other.isHunter()
          && first.patrolTarget().equals(other.hamlet())
          && atWar(first);
    return other.patrolTarget() != null
        && other.patrolTarget().equals(first.hamlet())
        && atWar(other);
  }

  static void defended(ServerLevel w, HamletResident invader, @Nullable Entity actor) {
    if (!atWar(invader)
        || !(actor instanceof ServerPlayer player)
        || player.isSpectator()
        || !invader.patrolTarget().closerToCenterThan(player.position(), 48)) return;
    var ledger = HamletLedger.get(w);
    ledger.at(invader.patrolTarget()).grow(1);
    ledger.setDirty();
    ModRewards.give(player, new ItemStack(Items.EMERALD, 3));
    player.displayClientMessage(text("defended"), false);
  }
}
