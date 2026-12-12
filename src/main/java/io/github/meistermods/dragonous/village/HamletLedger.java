package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.village.HamletIncident.Kind;
import io.github.meistermods.dragonous.village.HamletIncident.Route;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;

/** Dimension-local settlements. A subject can have only one live notice, even across hamlets. */
public final class HamletLedger extends SavedData {
  static final int DAY = 24000;
  private static final int MAX_NOTICES = 12;
  private final Map<BlockPos, Hamlet> villages = new HashMap<>();
  private final Map<UUID, HamletIncident> active = new HashMap<>();

  static final class Hamlet {
    final BlockPos center;
    final HamletPolicy tradition;
    final List<HamletIncident> notices = new ArrayList<>();
    private int outlook;
    private int stores;
    private int stock = 4;
    private long restock;
    int raids;
    int deaths;
    int treaties;
    int hunts;

    Hamlet(BlockPos center, HamletPolicy tradition) {
      this.center = center;
      this.tradition = tradition;
      outlook = tradition.outlook;
    }

    HamletPolicy policy() {
      if (outlook <= -2) return HamletPolicy.HUNTERS;
      if (outlook >= 2) return HamletPolicy.HAVEN;
      return tradition;
    }

    int price() {
      return Math.max(1, policy().basePrice - stores);
    }

    int stock() {
      return stock;
    }

    long restockTime() {
      return restock;
    }

    int outlook() {
      return outlook;
    }

    private void adjust(int attitude, int provisions) {
      outlook = Mth.clamp(outlook + attitude, -4, 4);
      stores = Mth.clamp(stores + provisions, -2, 2);
    }

    private CompoundTag save() {
      var tag = new CompoundTag();
      tag.putLong("Center", center.asLong());
      tag.putString("Tradition", tradition.name());
      tag.putInt("Outlook", outlook);
      tag.putInt("Stores", stores);
      tag.putInt("Stock", stock);
      tag.putLong("Restock", restock);
      tag.putInt("Raids", raids);
      tag.putInt("Deaths", deaths);
      tag.putInt("Treaties", treaties);
      tag.putInt("Hunts", hunts);
      var list = new ListTag();
      for (var incident : notices) list.add(incident.save());
      tag.put("Notices", list);
      return tag;
    }
  }

  public static HamletLedger get(ServerLevel level) {
    return level
        .getDataStorage()
        .computeIfAbsent(HamletLedger::load, HamletLedger::new, "dragonous_hamlets");
  }

  Hamlet community(HamletResident resident) {
    BlockPos center = resident.hamlet();
    if (center == null) {
      // A resident spawned by an egg can join the closest local community.
      var neighbors =
          resident
              .level()
              .getEntitiesOfClass(
                  HamletResident.class,
                  resident.getBoundingBox().inflate(32),
                  other ->
                      other.isAlive()
                          && other.hamlet() != null
                          && other.hamlet().closerToCenterThan(resident.position(), 40));
      center =
          neighbors.stream()
              .map(HamletResident::hamlet)
              .min(
                  java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(resident.position())))
              .orElse(resident.blockPosition());
      resident.setHamlet(center);
    }
    var village = villages.get(center);
    if (village == null) {
      var level = (ServerLevel) resident.level();
      var random = RandomSource.create(level.getSeed()).forkPositional().at(center);
      var options = HamletPolicy.values();
      village = new Hamlet(center, options[random.nextInt(options.length)]);
      villages.put(center, village);
      setDirty();
    }
    return village;
  }

  @Nullable
  HamletIncident live(UUID id, long now) {
    var incident = active.get(id);
    if (incident != null && incident.expires <= now) {
      close(incident);
      return null;
    }
    return incident;
  }

  @Nullable
  HamletIncident post(Hamlet home, LivingEntity target, Kind kind, long now) {
    var old = live(target.getUUID(), now);
    if (old != null && !old.center.equals(home.center)) return null;
    boolean newAttack = kind.attack() && (old == null || !old.kind.attack());
    if (kind.attack() && old != null) old.stopGuarding();
    if (old == null) {
      home.notices.removeIf(
          notice -> {
            if (notice.expires > now) return false;
            active.remove(notice.subject);
            return true;
          });
      if (home.notices.size() >= MAX_NOTICES) {
        // An unclaimed sighting can yield its place to an actual attack.
        if (kind == Kind.BOUNDARY || kind == Kind.LEGEND) return null;
        var spare =
            home.notices.stream()
                .filter(
                    n -> n.pledges.isEmpty() && (n.kind == Kind.BOUNDARY || n.kind == Kind.LEGEND))
                .findFirst()
                .orElse(null);
        if (spare == null) return null;
        close(spare);
      }
      old = new HamletIncident(home.center, target, kind, now + 3 * DAY);
      active.put(old.subject, old);
      home.notices.add(old);
    } else {
      if (old.kind == kind
          || old.kind == Kind.VENGEANCE
          || (old.kind == Kind.LOSS && kind != Kind.VENGEANCE)
          || kind == Kind.BOUNDARY
          || kind == Kind.LEGEND
          || kind == Kind.LIVESTOCK && old.kind == Kind.RAID) return old;
      old.kind = kind;
      old.expires = now + 3 * DAY;
    }
    if (newAttack) {
      home.raids++;
      home.adjust(-1, -1);
    }
    setDirty();
    return old;
  }

  void lostResident(Hamlet home) {
    home.deaths++;
    home.adjust(-1, -1);
    setDirty();
  }

  boolean close(HamletIncident incident) {
    if (!active.remove(incident.subject, incident)) return false;
    villages.get(incident.center).notices.remove(incident);
    setDirty();
    return true;
  }

  boolean resolve(HamletIncident incident, Route route) {
    if (!close(incident)) return false;
    var home = villages.get(incident.center);
    switch (route) {
      case HUNT -> {
        home.hunts++;
        home.adjust(-1, 1);
      }
      case MOVE, DEFEND -> {
        home.treaties++;
        home.adjust(route == Route.MOVE ? 3 : 2, route == Route.MOVE ? 1 : 0);
      }
      case AID -> home.adjust(0, 1);
    }
    return true;
  }

  void expire(Hamlet home, long now) {
    for (int i = home.notices.size() - 1; i >= 0; i--) {
      var incident = home.notices.get(i);
      if (incident.expires <= now) close(incident);
    }
    if (now >= home.restock) {
      home.stock = 4 + home.stores;
      home.restock = now + DAY;
      setDirty();
    }
  }

  boolean sell(Hamlet home) {
    if (home.stock <= 0) return false;
    home.stock--;
    setDirty();
    return true;
  }

  void supply(HamletResident resident) {
    var home = community(resident);
    home.adjust(0, 1);
    setDirty();
  }

  @Override
  public CompoundTag save(CompoundTag output) {
    var list = new ListTag();
    villages.values().forEach(home -> list.add(home.save()));
    output.put("Hamlets", list);
    return output;
  }

  static HamletLedger load(CompoundTag tag) {
    var ledger = new HamletLedger();
    for (var raw : tag.getList("Hamlets", Tag.TAG_COMPOUND)) {
      var entry = (CompoundTag) raw;
      if (!entry.contains("Center", Tag.TAG_LONG)) continue;
      var center = BlockPos.of(entry.getLong("Center"));
      if (ledger.villages.containsKey(center)) continue;
      Hamlet home;
      try {
        home = new Hamlet(center, HamletPolicy.valueOf(entry.getString("Tradition")));
      } catch (IllegalArgumentException unknown) {
        home = new Hamlet(center, HamletPolicy.FARMERS);
      }
      home.outlook = Mth.clamp(entry.getInt("Outlook"), -4, 4);
      home.stores = Mth.clamp(entry.getInt("Stores"), -2, 2);
      home.stock = Mth.clamp(entry.getInt("Stock"), 0, 6);
      home.restock = entry.getLong("Restock");
      home.raids = entry.getInt("Raids");
      home.deaths = entry.getInt("Deaths");
      home.hunts = entry.getInt("Hunts");
      home.treaties = entry.getInt("Treaties");
      ledger.villages.put(center, home);
      for (var notice : entry.getList("Notices", Tag.TAG_COMPOUND)) {
        var incident = HamletIncident.read(center, (CompoundTag) notice);
        if (incident != null && ledger.active.putIfAbsent(incident.subject, incident) == null)
          home.notices.add(incident);
      }
    }
    return ledger;
  }
}
