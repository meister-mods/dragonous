package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Census of real animals by home, including those currently unloaded. Only forage and competition
 * are advanced in the background. Population changes come from an actual birth, movement or loss.
 */
@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class RegionalEcology extends SavedData {
  private static final DragonSpecies[] SPECIES = DragonSpecies.values();

  private record Member(long sector, DragonSpecies species, int stage, boolean female) {}

  private final Map<UUID, Member> residents = new HashMap<>();
  private final Map<Long, Region> regions = new HashMap<>();
  private final ArrayDeque<Long> queue = new ArrayDeque<>();

  public static final class Region {
    private final int[] bySpecies = new int[SPECIES.length];
    private int total, adults, mothers, demand;
    private int births, deaths, migrations, restorations;
    private int forage = 80;
    private int day, capacity;

    private Region(int day, int capacity) {
      this.day = day;
      this.capacity = capacity;
    }

    public int forage() {
      return forage;
    }

    public int capacity() {
      return capacity;
    }

    public int total() {
      return total;
    }

    public int count(DragonSpecies species) {
      return bySpecies[species.ordinal()];
    }

    public int births() {
      return births;
    }

    public int deaths() {
      return deaths;
    }

    public boolean crowded() {
      return demand > capacity * 5 || forage < 25;
    }

    public boolean canFeed(int stage) {
      return !crowded() && forage >= (stage >= DragonAnimal.ADULT_STAGE ? 70 : 60);
    }

    private void change(Member m, int sign) {
      total += sign;
      bySpecies[m.species.ordinal()] += sign;
      demand += sign * Math.min(7, m.stage + 1);
      if (m.stage >= DragonAnimal.ADULT_STAGE) {
        adults += sign;
        if (m.female) mothers += sign;
      }
    }

    private boolean advance(int today) {
      if (today <= day) return false;
      // Catch up in constant time, even after a very long absence.
      int rate = Mth.clamp(9 - 2 * demand / capacity, -18, 8);
      forage = Mth.clamp(forage + Math.min(100, today - day) * rate, 0, 100);
      day = today;
      return true;
    }
  }

  public static RegionalEcology get(ServerLevel world) {
    return world
        .getDataStorage()
        .computeIfAbsent(RegionalEcology::load, RegionalEcology::new, "dragonous_ecology");
  }

  private static long sector(BlockPos p) {
    return ChunkPos.asLong(
        Math.floorDiv(p.getX(), Frontier.WIDTH), Math.floorDiv(p.getZ(), Frontier.WIDTH));
  }

  public Region region(ServerLevel w, BlockPos pos) {
    long id = sector(pos);
    var region = regions.get(id);
    if (region == null) {
      int capacity =
          switch (Frontier.at(w.getSeed(), pos.getX(), pos.getZ()).region()) {
            case PRIMEVAL_FOREST -> 56;
            case SKY_ISLES, FORGOTTEN_FEN -> 46;
            case CRYSTAL_RIFT, EVERFROST -> 36;
            case BONE_WASTES, EMBER_BASIN -> 28;
          };
      region = new Region(Chronicle.day(w), capacity);
      regions.put(id, region);
      queue.addLast(id);
      setDirty();
    } else if (region.advance(Chronicle.day(w))) setDirty();
    return region;
  }

  /** Adults can only draw from surplus, leaving the last ten shares for juveniles. */
  public boolean takeWildMeal(ServerLevel w, BlockPos home, int stage) {
    var local = region(w, home);
    if (!local.canFeed(stage)) return false;
    local.forage--;
    setDirty();
    return true;
  }

  public Region observe(ServerLevel w, DragonAnimal d) {
    var p = d.getNest();
    var target = region(w, p);
    var next = new Member(sector(p), d.getSpecies(), d.getGrowthStage(), d.isFemale());
    var prior = residents.get(d.getUUID());
    if (!next.equals(prior)) {
      if (prior != null) {
        var old = regions.get(prior.sector);
        old.advance(Chronicle.day(w));
        old.change(prior, -1);
        if (prior.sector != next.sector) target.migrations++;
      }
      residents.put(d.getUUID(), next);
      target.change(next, 1);
      setDirty();
    }
    return target;
  }

  public void born(ServerLevel w, DragonAnimal d) {
    if (residents.containsKey(d.getUUID())) return;
    observe(w, d).births++;
  }

  public void release(ServerLevel w, DragonAnimal d) {
    observe(w, d).restorations++;
    setDirty();
    Chronicle.record(w, d.getNest(), Chronicle.Event.RELEASE);
  }

  void remove(ServerLevel w, UUID id, boolean death, BlockPos last) {
    var m = residents.remove(id);
    if (m == null) return;
    var region = regions.get(m.sector);
    region.advance(Chronicle.day(w));
    region.change(m, -1);
    if (death) {
      region.deaths++;
      if (region.count(m.species) == 0) Chronicle.record(w, last, Chronicle.Event.EXTINCTION);
    }
    setDirty();
  }

  @SubscribeEvent
  public static void leave(EntityLeaveLevelEvent event) {
    if (!(event.getLevel() instanceof ServerLevel w)
        || !w.dimension().equals(DragonNests.DRAGON_WILDS)
        || !(event.getEntity() instanceof DragonAnimal d)
        || !w.getServer().isSameThread()) return;
    var reason = d.getRemovalReason();
    if (reason == Entity.RemovalReason.KILLED
        || reason == Entity.RemovalReason.DISCARDED
        || reason == Entity.RemovalReason.CHANGED_DIMENSION) {
      get(w).remove(w, d.getUUID(), reason == Entity.RemovalReason.KILLED, d.getNest());
      if (reason == Entity.RemovalReason.KILLED && d.getGrowthStage() >= DragonAnimal.ANCIENT_STAGE)
        Chronicle.record(w, d.blockPosition(), Chronicle.Event.FALL);
    }
  }

  @SubscribeEvent
  public static void tick(TickEvent.LevelTickEvent event) {
    if (event.phase != TickEvent.Phase.END
        || !(event.level instanceof ServerLevel w)
        || !w.dimension().equals(DragonNests.DRAGON_WILDS)
        || w.getGameTime() % 200 != 0) return;
    get(w).update(Chronicle.day(w));
  }

  void update(int day) {
    int budget = Math.min(8, queue.size());
    for (int i = 0; i < budget; i++) {
      long id = queue.removeFirst();
      if (regions.get(id).advance(day)) setDirty();
      queue.addLast(id);
    }
  }

  public List<JournalMenu.Entry> report(ServerLevel w, BlockPos p) {
    var r = region(w, p);
    var rows = new ArrayList<JournalMenu.Entry>();
    var cell = Frontier.at(w.getSeed(), p.getX(), p.getZ());
    rows.add(
        new JournalMenu.Entry(
            p,
            0,
            text("region", cell.region().title(), r.total, r.capacity),
            text("forage", r.forage, r.adults, r.mothers)));
    for (var species : SPECIES) {
      var name = Component.translatable("entity.dragonous." + species.id);
      var status =
          r.count(species) == 0
              ? "absent"
              : species == cell.region().species ? "suited" : "present";
      rows.add(new JournalMenu.Entry(p, 0, text("count", name, r.count(species)), text(status)));
    }
    rows.add(
        new JournalMenu.Entry(
            p,
            0,
            text("changes", r.births, r.deaths),
            text("flows", r.migrations, r.restorations)));
    return rows;
  }

  public static Component text(String id, Object... args) {
    return Component.translatable("ecology.dragonous." + id, args);
  }

  @Override
  public CompoundTag save(CompoundTag tag) {
    var areas = new ListTag();
    regions.forEach(
        (id, r) -> {
          var t = new CompoundTag();
          t.putLong("Cell", id);
          t.putInt("Capacity", r.capacity);
          t.putInt("Day", r.day);
          t.putInt("Forage", r.forage);
          t.putInt("Births", r.births);
          t.putInt("Deaths", r.deaths);
          t.putInt("Arrivals", r.migrations);
          t.putInt("Releases", r.restorations);
          areas.add(t);
        });
    tag.put("Regions", areas);
    var members = new ListTag();
    residents.forEach(
        (id, m) -> {
          var t = new CompoundTag();
          t.putUUID("Id", id);
          t.putLong("Cell", m.sector);
          t.putString("Species", m.species.name());
          t.putByte("Stage", (byte) m.stage);
          t.putBoolean("Female", m.female);
          members.add(t);
        });
    tag.put("Residents", members);
    return tag;
  }

  static RegionalEcology load(CompoundTag tag) {
    var data = new RegionalEcology();
    for (Tag e : tag.getList("Regions", Tag.TAG_COMPOUND)) {
      var t = (CompoundTag) e;
      long key = t.getLong("Cell");
      var r = new Region(t.getInt("Day"), Mth.clamp(t.getInt("Capacity"), 1, 1000));
      r.forage = Mth.clamp(t.getInt("Forage"), 0, 100);
      r.births = t.getInt("Births");
      r.deaths = t.getInt("Deaths");
      r.migrations = t.getInt("Arrivals");
      r.restorations = t.getInt("Releases");
      if (data.regions.putIfAbsent(key, r) == null) data.queue.addLast(key);
    }
    for (Tag e : tag.getList("Residents", Tag.TAG_COMPOUND)) {
      var t = (CompoundTag) e;
      long key = t.getLong("Cell");
      if (!t.hasUUID("Id") || !data.regions.containsKey(key)) continue;
      try {
        var m =
            new Member(
                key,
                DragonSpecies.valueOf(t.getString("Species")),
                Mth.clamp(t.getByte("Stage"), 1, DragonAnimal.LEGENDARY_STAGE),
                t.getBoolean("Female"));
        if (data.residents.putIfAbsent(t.getUUID("Id"), m) == null)
          data.regions.get(key).change(m, 1);
      } catch (IllegalArgumentException ignored) {
        /* Removed species. */
      }
    }
    return data;
  }
}
