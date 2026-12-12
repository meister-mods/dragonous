package io.github.meistermods.dragonous.nest;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Records unresolved egg thefts across every dimension of a save. All changes run on the server
 * thread.
 */
final class NestHistory extends SavedData {
  static final int LAY_INTERVAL = 48000;

  static final class Missing {
    boolean away;
    boolean hatched;
    @Nullable GlobalPos placed;
    @Nullable UUID courier;
    long due;
    boolean delivered;

    void clearCourier() {
      courier = null;
      due = 0;
      delivered = false;
    }

    boolean assigned(long now) {
      return courier != null && away && !hatched && now < due;
    }

    // Each thief's two conditions are independent of the other players and other eggs.
    final Map<UUID, Verdict> thieves = new HashMap<>();
  }

  record Verdict(UUID incident, boolean died, boolean recovered) {}

  private static class Family {
    final Map<UUID, Missing> cases = new HashMap<>();
    int pairTicks;
    long lastSeen = -1;
  }

  private final Map<GlobalPos, Family> families = new HashMap<>();

  static NestHistory get(MinecraftServer server) {
    return server
        .overworld()
        .getDataStorage()
        .computeIfAbsent(NestHistory::load, NestHistory::new, "dragonous_nest_eggs");
  }

  private Missing caseFor(NestEgg egg) {
    return families
        .computeIfAbsent(egg.home(), k -> new Family())
        .cases
        .computeIfAbsent(egg.id(), k -> new Missing());
  }

  boolean take(NestEgg egg, UUID player) {
    var missing = caseFor(egg);
    if (missing.hatched) return false;
    Verdict old = missing.thieves.get(player);
    if (old != null && !old.recovered && missing.away && missing.placed == null) return false;
    if (player.equals(missing.courier)) missing.clearCourier();
    missing.delivered = false;
    missing.away = true;
    missing.placed = null;
    boolean newTheft = old == null || old.recovered;
    if (newTheft) missing.thieves.put(player, new Verdict(UUID.randomUUID(), false, false));
    setDirty();
    return newTheft;
  }

  void displaced(NestEgg egg, @Nullable GlobalPos pos) {
    if (!egg.wild()) return;
    var missing = caseFor(egg);
    if (missing.hatched) return;
    missing.away = true;
    missing.placed = pos;
    missing.delivered = false;
    setDirty();
  }

  Map<UUID, Missing> cases(GlobalPos home) {
    var family = families.get(home);
    return family == null ? Map.of() : family.cases;
  }

  boolean wanted(GlobalPos home, UUID player) {
    return cases(home).values().stream().anyMatch(e -> e.thieves.containsKey(player));
  }

  boolean missing(NestEgg egg) {
    var m = cases(egg.home()).get(egg.id());
    return m != null && m.away;
  }

  void hatched(NestEgg egg) {
    var family = families.get(egg.home());
    if (family == null) return;
    var entry = family.cases.get(egg.id());
    if (entry == null || !entry.away) return;
    // The egg can no longer be recovered. Keep each player's actual verdict.
    entry.hatched = true;
    entry.clearCourier();
    entry.away = false;
    entry.placed = null;
    if (entry.thieves.isEmpty()) family.cases.remove(egg.id());
    prune(egg.home(), family);
    setDirty();
  }

  void recovered(NestEgg egg) {
    var family = families.get(egg.home());
    if (family == null) return;
    var entry = family.cases.get(egg.id());
    if (entry == null || !entry.away) return;
    entry.clearCourier();
    entry.away = false;
    entry.placed = null;
    entry.thieves.values().removeIf(Verdict::died);
    entry.thieves.replaceAll((id, before) -> new Verdict(before.incident, false, true));
    if (entry.thieves.isEmpty()) family.cases.remove(egg.id());
    prune(egg.home(), family);
    setDirty();
  }

  void died(UUID player) {
    for (var family : families.values()) {
      for (var entry : family.cases.values()) {
        var previous = entry.thieves.get(player);
        if (previous == null || previous.died) continue;
        if (previous.recovered) entry.thieves.remove(player);
        else entry.thieves.put(player, new Verdict(previous.incident, true, false));
        setDirty();
      }
      family.cases.values().removeIf(e -> !e.away && e.thieves.isEmpty());
    }
    families.values().removeIf(f -> f.cases.isEmpty() && f.lastSeen < 0);
  }

  // Both adults can observe the same tick. Count elapsed cohabitation once per nest.
  boolean observePair(GlobalPos home, long now) {
    var f = families.computeIfAbsent(home, k -> new Family());
    if (now == f.lastSeen) return f.pairTicks >= LAY_INTERVAL;
    if (f.lastSeen >= 0 && now > f.lastSeen && now - f.lastSeen <= 400)
      f.pairTicks = Math.min(LAY_INTERVAL, f.pairTicks + (int) (now - f.lastSeen));
    f.lastSeen = now;
    setDirty();
    return f.pairTicks >= LAY_INTERVAL;
  }

  void resetPair(GlobalPos home) {
    var f = families.get(home);
    if (f != null && f.lastSeen >= 0) {
      f.pairTicks = 0;
      f.lastSeen = -1;
      prune(home, f);
      setDirty();
    }
  }

  private void prune(GlobalPos home, Family f) {
    if (f.cases.isEmpty() && f.lastSeen < 0) families.remove(home);
  }

  @Override
  public CompoundTag save(CompoundTag output) {
    var list = new ListTag();
    families.forEach(
        (home, f) -> {
          var tag = new CompoundTag();
          NestEgg.writePosition(tag, home);
          tag.putInt("PairTicks", f.pairTicks);
          tag.putLong("LastSeen", f.lastSeen);
          var eggs = new ListTag();
          f.cases.forEach(
              (id, m) -> {
                var egg = new CompoundTag();
                egg.putUUID("Id", id);
                egg.putBoolean("Away", m.away);
                if (m.hatched) egg.putBoolean("Hatched", true);
                if (m.placed != null) {
                  var pos = new CompoundTag();
                  NestEgg.writePosition(pos, m.placed);
                  egg.put("Placed", pos);
                }
                if (m.courier != null) {
                  egg.putUUID("Courier", m.courier);
                  egg.putLong("Due", m.due);
                  egg.putBoolean("Delivered", m.delivered);
                }
                var people = new ListTag();
                m.thieves.forEach(
                    (person, verdict) -> {
                      var p = new CompoundTag();
                      p.putUUID("Player", person);
                      p.putUUID("Incident", verdict.incident);
                      p.putBoolean("Death", verdict.died);
                      p.putBoolean("Recovered", verdict.recovered);
                      people.add(p);
                    });
                egg.put("Thieves", people);
                eggs.add(egg);
              });
          tag.put("Cases", eggs);
          list.add(tag);
        });
    output.put("Families", list);
    return output;
  }

  static NestHistory load(CompoundTag input) {
    var data = new NestHistory();
    for (var raw : input.getList("Families", Tag.TAG_COMPOUND)) {
      var tag = (CompoundTag) raw;
      var home = NestEgg.readPosition(tag);
      if (home == null) continue;
      var f = new Family();
      f.pairTicks = tag.getInt("PairTicks");
      f.lastSeen = tag.getLong("LastSeen");
      for (var rawEgg : tag.getList("Cases", Tag.TAG_COMPOUND)) {
        var e = (CompoundTag) rawEgg;
        if (!e.hasUUID("Id")) continue;
        var m = new Missing();
        m.away = e.getBoolean("Away");
        m.hatched = e.getBoolean("Hatched");
        m.placed = NestEgg.readPosition(e.getCompound("Placed"));
        if (e.hasUUID("Courier")) {
          m.courier = e.getUUID("Courier");
          m.due = e.getLong("Due");
          m.delivered = e.getBoolean("Delivered");
        }
        for (var rawP : e.getList("Thieves", Tag.TAG_COMPOUND)) {
          var p = (CompoundTag) rawP;
          if (p.hasUUID("Player"))
            m.thieves.put(
                p.getUUID("Player"),
                new Verdict(
                    p.hasUUID("Incident") ? p.getUUID("Incident") : e.getUUID("Id"),
                    p.getBoolean("Death"),
                    p.getBoolean("Recovered")));
        }
        f.cases.put(e.getUUID("Id"), m);
      }
      data.families.put(home, f);
    }
    return data;
  }
}
