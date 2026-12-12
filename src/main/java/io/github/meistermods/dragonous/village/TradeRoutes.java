package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.frontier.Chronicle;
import io.github.meistermods.dragonous.frontier.JournalMenu;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.village.HamletIncident.Route;
import io.github.meistermods.dragonous.village.HamletLedger.Hamlet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Every road is shared by its two endpoints. A courier's departure belongs to just that player. */
final class TradeRoutes {
  static final int MAX_ROADS = 4;
  private static final int DAY = HamletLedger.DAY;

  enum State {
    TRADE,
    EMBARGO,
    WAR
  }

  static final class Road {
    final Hamlet a, b;
    int tension;
    long suspended, nextShipment, nextPatrol, exchanged;

    Road(Hamlet a, Hamlet b) {
      this.a = a;
      this.b = b;
    }

    State state() {
      return tension >= 4 ? State.WAR : tension >= 2 ? State.EMBARGO : State.TRADE;
    }

    Hamlet opposite(Hamlet h) {
      return h == a ? b : a;
    }

    void count(int delta) {
      if (state() == State.TRADE) {
        a.links += delta;
        b.links += delta;
      } else {
        a.blocked += delta;
        b.blocked += delta;
      }
    }
  }

  private final HamletLedger ledger;
  private final Map<BlockPos, List<Road>> connections = new HashMap<>();

  private record Delivery(BlockPos origin, long expires) {}

  private final Map<UUID, Delivery> departures = new HashMap<>();

  TradeRoutes(HamletLedger ledger) {
    this.ledger = ledger;
  }

  private List<Road> roads(Hamlet h) {
    return connections.getOrDefault(h.center, List.of());
  }

  @Nullable
  Road between(Hamlet a, Hamlet b) {
    for (var edge : roads(a)) if (edge.opposite(a) == b) return edge;
    return null;
  }

  private void index(Road edge) {
    connections.computeIfAbsent(edge.a.center, k -> new ArrayList<>()).add(edge);
    connections.computeIfAbsent(edge.b.center, k -> new ArrayList<>()).add(edge);
    edge.count(1);
  }

  @Nullable
  Road open(ServerLevel world, Hamlet a, Hamlet b) {
    if (a == b
        || a.center.closerThan(b.center, 80)
        || roads(a).size() >= MAX_ROADS
        || roads(b).size() >= MAX_ROADS
        || between(a, b) != null) return null;
    var edge = new Road(a, b);
    edge.exchanged = world.getGameTime();
    index(edge);
    ledger.setDirty();
    Chronicle.record(world, b.center, Chronicle.Event.TRADE);
    return edge;
  }

  void outcome(ServerLevel world, Hamlet home, Route resolution) {
    for (var edge : roads(home)) {
      var other = edge.opposite(home).policy();
      int delta =
          switch (resolution) {
            case MOVE -> -3;
            case AID -> -1;
            case HUNT -> other == HamletPolicy.HAVEN || other == HamletPolicy.SHRINE ? 2 : 1;
            case DEFEND -> other == HamletPolicy.HUNTERS ? 2 : -1;
          };
      change(world, home, edge, delta);
    }
  }

  void dispute(ServerLevel world, Hamlet home, int amount) {
    for (var edge : roads(home)) change(world, home, edge, amount);
  }

  private void change(ServerLevel world, Hamlet home, Road edge, int delta) {
    var before = edge.state();
    edge.count(-1);
    edge.tension = Mth.clamp(edge.tension + delta, 0, 5);
    edge.count(1);
    ledger.setDirty();
    var after = edge.state();
    if (after == before) return;
    long now = world.getGameTime();
    if (after == State.EMBARGO) edge.suspended = now;
    if (after == State.WAR) edge.nextPatrol = now + 200;
    if (after == State.TRADE) edge.exchanged = now;
    Chronicle.record(
        world,
        home.center,
        switch (after) {
          case TRADE -> Chronicle.Event.TRUCE;
          case EMBARGO -> Chronicle.Event.EMBARGO;
          case WAR -> Chronicle.Event.WAR;
        });
  }

  /** Called by a resident of an active town. No chunk ticket is issued for the other endpoint. */
  void tick(ServerLevel world, Hamlet home, long now) {
    for (var edge : roads(home)) {
      var other = edge.opposite(home);
      if (edge.state() == State.TRADE && now - edge.exchanged >= DAY) {
        edge.exchanged = now;
        for (var community : List.of(home, other)) {
          community.provision();
          community.grow(1);
        }
        ledger.setDirty();
      } else if (edge.state() == State.EMBARGO && now - edge.suspended >= 2L * DAY) {
        change(world, home, edge, 2);
      } else if (edge.state() == State.WAR && now >= edge.nextPatrol) {
        // The cooldown belongs to the road. Try both borders before deferring the patrol.
        boolean sent = TownWorks.patrol(world, home, other) || TownWorks.patrol(world, other, home);
        edge.nextPatrol = now + (sent ? DAY : 1200);
        ledger.setDirty();
      }
    }
    if (home.tier >= 2 && home.links > 0 && now >= home.nextFestival) {
      home.festivalUntil = now + 6000;
      home.nextFestival = now + 7L * DAY;
      home.provision();
      Chronicle.record(world, home.center, Chronicle.Event.FESTIVAL);
      ledger.setDirty();
    }
  }

  static boolean enemies(ServerLevel level, BlockPos a, BlockPos b) {
    var ledger = HamletLedger.get(level);
    var first = ledger.at(a);
    var second = ledger.at(b);
    if (first == null || second == null) return false;
    var road = ledger.roads.between(first, second);
    return road != null && road.state() == State.WAR;
  }

  Component travel(ServerPlayer p, HamletResident resident) {
    var current = ledger.community(resident);
    var level = p.serverLevel();
    long now = level.getGameTime();
    var id = p.getUUID();
    var delivery = departures.get(id);
    var start = delivery == null || now >= delivery.expires ? null : ledger.at(delivery.origin);
    if (start == null) {
      departures.put(id, new Delivery(current.center, now + 3L * DAY));
      ledger.setDirty();
      return TownWorks.text("start", current.center.getX(), current.center.getZ());
    }
    if (start == current) {
      if (p.isShiftKeyDown()) {
        departures.remove(id);
        ledger.setDirty();
        return TownWorks.text("cancel");
      }
      return TownWorks.text("away");
    }
    var edge = between(start, current);
    if (start.center.closerThan(current.center, 80)) return TownWorks.text("nearby");
    if (edge == null && (roads(start).size() >= MAX_ROADS || roads(current).size() >= MAX_ROADS))
      return TownWorks.text("full");
    boolean mediation = edge != null && edge.state() != State.TRADE;
    if (mediation) {
      if (!p.isShiftKeyDown()
          || !TownWorks.canPay(p, Items.BREAD, 8)
          || !TownWorks.canPay(p, Items.GOLDEN_APPLE, 1)) return TownWorks.text("terms");
      TownWorks.take(p, Items.BREAD, 8);
      TownWorks.take(p, Items.GOLDEN_APPLE, 1);
      change(level, current, edge, -5);
      edge.nextShipment = now + DAY;
      DragonProgress.award(p, "truce");
    } else {
      if (edge != null && now < edge.nextShipment) return TownWorks.text("paid");
      if (!TownWorks.canPay(p, Items.BREAD, 4)) return TownWorks.text("bread");
      if (edge == null) edge = open(level, start, current);
      if (edge == null) return TownWorks.text("full");
      edge.nextShipment = now + DAY;
      TownWorks.take(p, Items.BREAD, 4);
      ModRewards.give(p, start.policy().goods());
      if (current.festivalUntil > now) ModRewards.give(p, new ItemStack(Items.EMERALD, 2));
      DragonProgress.award(p, "trade");
    }
    departures.remove(id);
    start.grow(2);
    current.grow(2);
    current.provision();
    ledger.setDirty();
    level.onReputationEvent(ReputationEventType.TRADE, p, resident);
    return TownWorks.text(mediation ? "peace" : "arrived");
  }

  void describe(Hamlet home, List<JournalMenu.Entry> entries, long now) {
    for (var edge : roads(home)) {
      var other = edge.opposite(home);
      var label =
          TownWorks.text("route", other.policy().label(), other.center.getX(), other.center.getZ());
      var note =
          switch (edge.state()) {
            case TRADE ->
                TownWorks.text(
                    "open", edge.tension, Math.max(0, (edge.nextShipment - now + 1199) / 1200));
            case EMBARGO ->
                TownWorks.text(
                    "embargo", Math.max(0, (edge.suspended + 2L * DAY - now + 1199) / 1200));
            case WAR -> TownWorks.text("war");
          };
      entries.add(new JournalMenu.Entry(other.center, 0, label, note));
    }
  }

  void save(CompoundTag out) {
    var records = new ListTag();
    connections.forEach(
        (center, roads) -> {
          for (var road : roads)
            if (road.a.center.equals(center)) {
              var tag = new CompoundTag();
              tag.putLong("A", road.a.center.asLong());
              tag.putLong("B", road.b.center.asLong());
              tag.putInt("Tension", road.tension);
              tag.putLong("Suspended", road.suspended);
              tag.putLong("Delivery", road.nextShipment);
              tag.putLong("Patrol", road.nextPatrol);
              tag.putLong("Exchange", road.exchanged);
              records.add(tag);
            }
        });
    out.put("Roads", records);
    var couriers = new ListTag();
    departures.forEach(
        (id, d) -> {
          var t = new CompoundTag();
          t.putUUID("Courier", id);
          t.putLong("Origin", d.origin.asLong());
          t.putLong("Until", d.expires);
          couriers.add(t);
        });
    out.put("Departures", couriers);
  }

  void load(CompoundTag in) {
    for (Tag raw : in.getList("Roads", Tag.TAG_COMPOUND)) {
      var t = (CompoundTag) raw;
      var a = ledger.at(BlockPos.of(t.getLong("A")));
      var b = ledger.at(BlockPos.of(t.getLong("B")));
      if (a == null
          || b == null
          || a == b
          || between(a, b) != null
          || roads(a).size() >= MAX_ROADS
          || roads(b).size() >= MAX_ROADS) continue;
      var road = new Road(a, b);
      road.tension = Mth.clamp(t.getInt("Tension"), 0, 5);
      road.suspended = t.getLong("Suspended");
      road.nextShipment = t.getLong("Delivery");
      road.nextPatrol = t.getLong("Patrol");
      road.exchanged = t.getLong("Exchange");
      index(road);
    }
    for (Tag raw : in.getList("Departures", Tag.TAG_COMPOUND)) {
      var t = (CompoundTag) raw;
      if (t.hasUUID("Courier"))
        departures.put(
            t.getUUID("Courier"),
            new Delivery(BlockPos.of(t.getLong("Origin")), t.getLong("Until")));
    }
  }
}
