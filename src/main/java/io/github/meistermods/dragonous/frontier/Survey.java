package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The player owns their survey. Swapping a map with another player does not exchange any locations.
 */
public final class Survey extends SavedData {
  private static final Frontier[] REGIONS = Frontier.values();
  private static final int PIN_LIMIT = 28;

  public enum Site {
    NEST,
    HAMLET,
    RUIN,
    SANCTUARY,
    CAMP
  }

  public record Pin(Site type, BlockPos point) {
    boolean matches(JournalMenu.Entry entry) {
      return point.equals(entry.pos()) && 2 + type.ordinal() == entry.value();
    }
  }

  private static final class Log {
    final EnumSet<Frontier> visited = EnumSet.noneOf(Frontier.class);
    final FieldStudy study = new FieldStudy();
    final List<Pin> pins = new ArrayList<>();
    @Nullable BlockPos waypoint;
  }

  private final Map<UUID, Log> logs = new HashMap<>();

  public static Survey get(ServerLevel level) {
    return level.getDataStorage().computeIfAbsent(Survey::load, Survey::new, "dragonous_surveys");
  }

  private Log log(UUID id) {
    return logs.computeIfAbsent(id, k -> new Log());
  }

  public int explored(UUID id) {
    return logs.containsKey(id) ? logs.get(id).visited.size() : 0;
  }

  public int studyVisit(ServerPlayer player) {
    var study = log(player.getUUID()).study;
    boolean first = !study.started();
    int delivered = study.visit(player);
    if (first || delivered > 0) setDirty();
    return delivered;
  }

  void study(ServerPlayer player) {
    if (player.isAlive()
        && !player.isSpectator()
        && player.isShiftKeyDown()
        && player.isHolding(ModItems.ATLAS.get())
        && player.level().dimension().equals(DragonNests.DRAGON_WILDS)
        && log(player.getUUID()).study.sample(player, player.serverLevel().getGameTime()))
      setDirty();
  }

  List<JournalMenu.Entry> localReport(ServerPlayer player) {
    var world = player.serverLevel();
    var rows = RegionalEcology.get(world).report(world, player.blockPosition());
    log(player.getUUID()).study.append(rows, player.blockPosition());
    return rows;
  }

  public boolean pin(UUID owner, Site site, BlockPos pos) {
    var log = log(owner);
    var pins = log.pins;
    if (pins.stream().anyMatch(p -> p.type == site && p.point.closerThan(pos, 6))) return false;
    pins.add(0, new Pin(site, pos.immutable()));
    if (pins.size() > PIN_LIMIT) {
      for (int i = pins.size() - 1; i >= 0; i--) {
        if (!pins.get(i).point.equals(log.waypoint)) {
          pins.remove(i);
          break;
        }
      }
    }
    setDirty();
    return true;
  }

  public List<Pin> pins(UUID id) {
    return logs.containsKey(id) ? List.copyOf(logs.get(id).pins) : List.of();
  }

  /** Survey only local, already simulated entities. Never scan for remote private nests. */
  void observe(ServerPlayer player) {
    var level = player.serverLevel();
    var box = player.getBoundingBox().inflate(15);
    var id = player.getUUID();
    for (var d : level.getEntitiesOfClass(DragonAnimal.class, box))
      if (d.getNest().closerToCenterThan(player.position(), 15)) pin(id, Site.NEST, d.getNest());
    for (var r : level.getEntitiesOfClass(HamletResident.class, box))
      if (r.hamlet() != null && r.hamlet().closerToCenterThan(player.position(), 42))
        pin(id, Site.HAMLET, r.hamlet());
  }

  public List<JournalMenu.Entry> entries(ServerPlayer player) {
    var log = log(player.getUUID());
    var result = new ArrayList<JournalMenu.Entry>();
    if (player.serverLevel().dimension().equals(DragonNests.DRAGON_WILDS)
        && player.serverLevel().getChunkSource().getGenerator().getBiomeSource()
            instanceof FrontierSource) {
      var level = player.serverLevel();
      for (var site :
          Frontier.landmarks(
                  level.getSeed(), player.blockPosition(), level.getWorldBorder()::isWithinBounds)
              .values()) {
        var region = site.region();
        result.add(
            new JournalMenu.Entry(
                site.center(),
                log.visited.contains(region) ? 1 : 0,
                region.title(),
                Component.translatable("atlas.dragonous." + region.id())));
      }
    }
    for (var pin : log.pins)
      result.add(
          new JournalMenu.Entry(
              pin.point,
              2 + pin.type.ordinal(),
              Component.translatable(
                  "atlas.dragonous.pin." + pin.type.name().toLowerCase(Locale.ROOT)),
              Component.translatable("atlas.dragonous.remembered")));
    return result;
  }

  boolean forget(ServerPlayer player, JournalMenu.Entry target) {
    var log = log(player.getUUID());
    if (target.value() < 2 || !log.pins.removeIf(p -> p.matches(target))) return false;
    if (target.pos().equals(log.waypoint)) log.waypoint = null;
    setDirty();
    player.displayClientMessage(Component.translatable("atlas.dragonous.removed"), true);
    return true;
  }

  boolean select(ServerPlayer player, JournalMenu.Entry target) {
    if (target.value() >= 2
        && log(player.getUUID()).pins.stream().noneMatch(p -> p.matches(target))) return false;
    if (!player.serverLevel().getWorldBorder().isWithinBounds(target.pos())) {
      player.displayClientMessage(Component.translatable("atlas.dragonous.outside"), true);
      return false;
    }
    guide(player, target.pos());
    return true;
  }

  boolean stopGuiding(ServerPlayer player) {
    var log = log(player.getUUID());
    if (log.waypoint == null) return false;
    log.waypoint = null;
    setDirty();
    player.displayClientMessage(Component.translatable("atlas.dragonous.cleared"), true);
    return true;
  }

  void guide(ServerPlayer player, BlockPos target) {
    var log = log(player.getUUID());
    if (target.equals(log.waypoint)) {
      stopGuiding(player);
      return;
    }
    log.waypoint = target.immutable();
    setDirty();
    player.displayClientMessage(Component.translatable("atlas.dragonous.guiding"), true);
  }

  public void tick(ServerPlayer player) {
    if (player.isSpectator() || !player.isAlive() || !player.isHolding(ModItems.ATLAS.get()))
      return;
    var level = player.serverLevel();
    var pos = player.blockPosition();
    var log = log(player.getUUID());
    if (level.dimension().equals(DragonNests.DRAGON_WILDS)) {
      var site = Frontier.at(level.getSeed(), pos.getX(), pos.getZ());
      if (!log.visited.contains(site.region())
          && site.center().closerThan(pos, 7)
          && level.getBiome(pos).is(site.region().key())) {
        log.visited.add(site.region());
        setDirty();
        ModRewards.give(player, new ItemStack(ModItems.MANA_CRYSTAL.get()));
        Chronicle.record(level, pos, Chronicle.Event.DISCOVERY);
        DragonProgress.award(player, "survey", site.region().id());
        player.displayClientMessage(
            Component.translatable(
                "atlas.dragonous.found", site.region().title(), log.visited.size()),
            false);
      }
    }
    var dest = log.waypoint;
    if (dest == null) return;
    if (!level.getWorldBorder().isWithinBounds(dest)) {
      log.waypoint = null;
      setDirty();
      player.displayClientMessage(Component.translatable("atlas.dragonous.outside"), true);
      return;
    }
    if (dest.closerThan(pos, 6)) {
      log.waypoint = null;
      setDirty();
      player.displayClientMessage(Component.translatable("atlas.dragonous.arrived"), true);
      return;
    }
    player.displayClientMessage(directions(pos, dest), true);
  }

  static Component directions(BlockPos pos, BlockPos dest) {
    int dx = dest.getX() - pos.getX(), dz = dest.getZ() - pos.getZ(), dy = dest.getY() - pos.getY();
    if (dx == 0 && dz == 0)
      return Component.translatable(
          dy > 0 ? "atlas.dragonous.above" : "atlas.dragonous.below", Math.abs(dy));
    int bearing = Math.floorMod((int) Math.round(Math.atan2(dx, -dz) * 4 / Math.PI), 8);
    return Component.translatable(
        "atlas.dragonous.trail",
        Component.translatable("atlas.dragonous.direction." + bearing),
        Math.round(Math.hypot(dx, dz)),
        dy);
  }

  @Override
  public CompoundTag save(CompoundTag tag) {
    var people = new ListTag();
    logs.forEach(
        (id, log) -> {
          if (log.visited.isEmpty()
              && log.pins.isEmpty()
              && log.waypoint == null
              && !log.study.started()) return;
          var t = new CompoundTag();
          t.putUUID("Player", id);
          if (log.study.started()) t.put("Study", log.study.save());
          for (var f : log.visited) t.putBoolean(f.id(), true);
          if (log.waypoint != null) t.putLong("Waypoint", log.waypoint.asLong());
          var pins = new ListTag();
          for (var pin : log.pins) {
            var p = new CompoundTag();
            p.putString("Site", pin.type.name());
            p.putLong("Point", pin.point.asLong());
            pins.add(p);
          }
          t.put("Pins", pins);
          people.add(t);
        });
    tag.put("Players", people);
    return tag;
  }

  static Survey load(CompoundTag tag) {
    var data = new Survey();
    for (Tag element : tag.getList("Players", Tag.TAG_COMPOUND)) {
      var t = (CompoundTag) element;
      if (!t.hasUUID("Player")) continue;
      var log = data.log(t.getUUID("Player"));
      if (t.contains("Study", Tag.TAG_COMPOUND)) log.study.read(t.getCompound("Study"));
      for (var f : REGIONS) if (t.getBoolean(f.id())) log.visited.add(f);
      if (t.contains("Waypoint", Tag.TAG_LONG)) log.waypoint = BlockPos.of(t.getLong("Waypoint"));
      for (Tag pt : t.getList("Pins", Tag.TAG_COMPOUND)) {
        if (log.pins.size() >= PIN_LIMIT) break;
        var p = (CompoundTag) pt;
        try {
          log.pins.add(new Pin(Site.valueOf(p.getString("Site")), BlockPos.of(p.getLong("Point"))));
        } catch (IllegalArgumentException ignored) {
          /* Removed site. */
        }
      }
    }
    return data;
  }
}
