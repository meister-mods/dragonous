package io.github.meistermods.dragonous.frontier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * A public, bounded dimension history. Only coarse sectors are published, never private nest or
 * base positions.
 */
public final class Chronicle extends SavedData {
  public enum Event {
    DISCOVERY,
    SANCTUARY,
    HATCH,
    RARE,
    ANCIENT,
    LEGENDARY,
    FALL,
    MIGRATION,
    CONTEST,
    EXTINCTION,
    RELEASE,
    OLD_AGE,
    RAID,
    HUNT,
    TREATY,
    RESCUE,
    VILLAGE,
    TOWN,
    CITADEL,
    TRADE,
    EMBARGO,
    WAR,
    TRUCE,
    PATROL,
    FESTIVAL,
    CHARTER,
    RESEARCH
  }

  public static final int CAPACITY = 96;

  private record Record(int day, BlockPos sector, Event event, int count) {}

  private final List<Record> log = new ArrayList<>();

  public static int day(ServerLevel level) {
    return (int) (level.getGameTime() / 24000) + 1;
  }

  public static Chronicle get(ServerLevel level) {
    return level
        .getDataStorage()
        .computeIfAbsent(Chronicle::load, Chronicle::new, "dragonous_chronicle");
  }

  public static void record(ServerLevel level, BlockPos loc, Event event) {
    // Insert once per day and sector. Busy breeding sites cannot crowd out diplomacy.
    var sector =
        new BlockPos(
            Math.floorDiv(loc.getX(), Frontier.WIDTH),
            0,
            Math.floorDiv(loc.getZ(), Frontier.WIDTH));
    get(level).add(day(level), sector, event);
  }

  void add(int day, BlockPos sector, Event event) {
    int count = 1;
    for (int i = 0; i < log.size(); i++) {
      var old = log.get(i);
      if (old.day != day) break;
      if (old.event == event && old.sector.equals(sector)) {
        count = old.count + 1;
        log.remove(i);
        break;
      }
    }
    log.add(0, new Record(day, sector.immutable(), event, count));
    if (log.size() > CAPACITY) log.remove(log.size() - 1);
    setDirty();
  }

  public List<JournalMenu.Entry> entries() {
    return log.stream()
        .map(
            e ->
                new JournalMenu.Entry(
                    e.sector,
                    e.day,
                    Component.translatable(
                        "chronicle.dragonous." + e.event.name().toLowerCase(Locale.ROOT)),
                    e.count > 1 ? Component.literal("×" + e.count) : Component.empty()))
        .toList();
  }

  @Override
  public CompoundTag save(CompoundTag tag) {
    var events = new ListTag();
    for (var record : log) {
      var e = new CompoundTag();
      e.putInt("Day", record.day);
      e.putLong("Sector", record.sector.asLong());
      e.putString("Type", record.event.name());
      e.putInt("Count", record.count);
      events.add(e);
    }
    tag.put("Events", events);
    return tag;
  }

  static Chronicle load(CompoundTag tag) {
    var data = new Chronicle();
    for (Tag t : tag.getList("Events", Tag.TAG_COMPOUND)) {
      if (data.log.size() >= CAPACITY) break;
      var e = (CompoundTag) t;
      try {
        data.log.add(
            new Record(
                e.getInt("Day"),
                BlockPos.of(e.getLong("Sector")),
                Event.valueOf(e.getString("Type")),
                Math.max(1, e.getInt("Count"))));
      } catch (IllegalArgumentException ignored) {
        /* Removed event type. */
      }
    }
    return data;
  }
}
