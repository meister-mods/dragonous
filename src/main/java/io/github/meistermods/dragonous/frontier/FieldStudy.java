package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** A personal four-species study. Only completed observations survive a break in line of sight. */
final class FieldStudy {
  private enum Behaviour {
    WALK,
    FLIGHT,
    HUNT
  }

  private static final DragonSpecies[] SPECIES = DragonSpecies.values();
  private final EnumMap<DragonSpecies, Behaviour> sightings = new EnumMap<>(DragonSpecies.class);
  private final EnumSet<DragonSpecies> submitted = EnumSet.noneOf(DragonSpecies.class);
  private boolean started;
  private long lastSample = Long.MIN_VALUE;
  @Nullable private UUID subject;
  private Vec3 from = Vec3.ZERO;
  private long since;

  private static Component text(String key, Object... args) {
    return Component.translatable("study.dragonous." + key, args);
  }

  private static Component name(DragonSpecies type) {
    return Component.translatable("entity.dragonous." + type.id);
  }

  boolean started() {
    return started;
  }

  /** The same report cannot pay twice, even at a different hamlet. */
  int visit(ServerPlayer player) {
    started = true;
    int before = submitted.size();
    submitted.addAll(sightings.keySet());
    int count = submitted.size() - before;
    if (count == 0) {
      player.displayClientMessage(
          before == SPECIES.length ? text("finished") : text("instructions", before), false);
      return 0;
    }
    ModRewards.give(player, new ItemStack(Items.EMERALD, count * 2));
    DragonReputation.get(player.server).adjust(player.getUUID(), count * 2);
    player.displayClientMessage(text("paid", count, submitted.size(), 2 * count), false);
    if (submitted.size() == SPECIES.length) {
      ModRewards.give(player, new ItemStack(ModItems.DRAGON_BOOK.get()));
      Chronicle.record(player.serverLevel(), player.blockPosition(), Chronicle.Event.RESEARCH);
      DragonProgress.award(player, "research");
    }
    return count;
  }

  /**
   * Sample at four Hz, outside the 16-block gaze trigger. Looking at a stationary mob is
   * insufficient.
   */
  boolean sample(ServerPlayer player, long now) {
    if (!started || sightings.size() == SPECIES.length) return false;
    if (lastSample == now) return false;
    var dragon = target(player);
    if (dragon == null) {
      subject = null;
      return false;
    }
    if (!dragon.getUUID().equals(subject) || now - lastSample > 5 || now < lastSample) {
      subject = dragon.getUUID();
      since = now;
      from = dragon.position();
    }
    lastSample = now;
    long ticks = now - since;
    var species = dragon.getSpecies();
    if (ticks < 40 || dragon.position().distanceToSqr(from) < 1) {
      if (ticks % 20 == 0)
        player.displayClientMessage(text("watch", name(species), Math.min(2, ticks / 20)), true);
      return false;
    }
    var behaviour =
        dragon.getTarget() != null
            ? Behaviour.HUNT
            : species != DragonSpecies.DRAKE && !dragon.onGround() && !dragon.isInWaterOrBubble()
                ? Behaviour.FLIGHT
                : Behaviour.WALK;
    sightings.put(species, behaviour);
    subject = null;
    player.displayClientMessage(
        text(
            "noted",
            name(species),
            text(behaviour.name().toLowerCase(Locale.ROOT)),
            sightings.size()),
        false);
    return true;
  }

  @Nullable
  private DragonAnimal target(ServerPlayer player) {
    var eye = player.getEyePosition();
    var ray = player.getLookAngle().scale(40);
    var level = player.serverLevel();
    var box = player.getBoundingBox().expandTowards(ray).inflate(1);
    double nearest = 40 * 40;
    DragonAnimal focused = null;
    for (var d : level.getEntitiesOfClass(DragonAnimal.class, box, DragonAnimal::freeRanging)) {
      double distance = player.distanceToSqr(d);
      if (distance < 18 * 18
          || distance > nearest
          || sightings.containsKey(d.getSpecies())
          || d.isInvisibleTo(player)
          || d.getBoundingBox().inflate(.1).clip(eye, eye.add(ray)).isEmpty()
          || !level.hasChunksAt(
              Math.min(player.getBlockX(), d.getBlockX()),
              Math.min(player.getBlockZ(), d.getBlockZ()),
              Math.max(player.getBlockX(), d.getBlockX()),
              Math.max(player.getBlockZ(), d.getBlockZ()))
          || !player.hasLineOfSight(d)) continue;
      focused = d;
      nearest = distance;
    }
    return focused;
  }

  void append(List<JournalMenu.Entry> rows, BlockPos pos) {
    rows.add(
        new JournalMenu.Entry(
            pos,
            0,
            text("title", submitted.size()),
            text(!started ? "start" : submitted.size() == SPECIES.length ? "finished" : "help")));
    if (!started) return;
    for (var species : SPECIES) {
      var seen = sightings.get(species);
      rows.add(
          new JournalMenu.Entry(
              pos,
              0,
              name(species),
              seen == null
                  ? text("habitat." + species.id)
                  : text(
                      submitted.contains(species) ? "filed" : "pending",
                      text(seen.name().toLowerCase(Locale.ROOT)))));
    }
    if (submitted.size() < SPECIES.length)
      rows.add(new JournalMenu.Entry(pos, 0, text("missing"), text("return")));
  }

  CompoundTag save() {
    var tag = new CompoundTag();
    for (var entry : sightings.entrySet()) {
      var id = entry.getKey().id;
      tag.putString(id, entry.getValue().name());
      if (submitted.contains(entry.getKey())) tag.putBoolean(id + "_filed", true);
    }
    return tag;
  }

  void read(CompoundTag tag) {
    started = true;
    for (var species : SPECIES)
      for (var behaviour : Behaviour.values()) {
        if (!tag.getString(species.id).equals(behaviour.name())) continue;
        sightings.put(species, behaviour);
        if (tag.getBoolean(species.id + "_filed")) submitted.add(species);
      }
  }
}
