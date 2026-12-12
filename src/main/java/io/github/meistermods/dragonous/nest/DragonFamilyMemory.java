package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;

/** Case references learned in person, kept separately from the dragon's own nest and trust. */
public final class DragonFamilyMemory {
  private record Grudge(GlobalPos home, UUID egg, UUID thief, UUID incident) {
    boolean unresolved(NestHistory history) {
      var missing = history.cases(home).get(egg);
      var verdict = missing == null ? null : missing.thieves.get(thief);
      return verdict != null && incident.equals(verdict.incident());
    }
  }

  @Nullable private GlobalPos birthFamily;
  @Nullable private UUID mother;
  @Nullable private UUID father;
  private boolean awaitingHomeFamily;
  private final Set<Grudge> learned = new HashSet<>();

  @Nullable
  public UUID mother() {
    return mother;
  }

  @Nullable
  public UUID father() {
    return father;
  }

  void bornFrom(NestEgg egg, boolean stolenAtHome) {
    birthFamily = egg.home();
    awaitingHomeFamily = stolenAtHome;
    if (egg.parents() != null) {
      mother = egg.parents().mother().id();
      father = egg.parents().father().id();
    }
  }

  boolean hasLearned() {
    return !learned.isEmpty();
  }

  public void leavingNest(ServerLevel level, DragonAnimal dragon) {
    var old = GlobalPos.of(level.dimension(), dragon.getNest());
    if (birthFamily == null) birthFamily = old;
    if (knowsHome()) {
      NestHistory.get(level.getServer())
          .cases(old)
          .forEach(
              (egg, incident) ->
                  incident.thieves.forEach(
                      (thief, verdict) ->
                          learned.add(new Grudge(old, egg, thief, verdict.incident()))));
    }
    awaitingHomeFamily = false;
  }

  boolean knowsHome() {
    return !awaitingHomeFamily;
  }

  boolean remembers(NestHistory history, UUID player) {
    return learned.stream().anyMatch(g -> g.thief.equals(player) && g.unresolved(history));
  }

  void meetFamily(ServerLevel level, DragonAnimal dragon) {
    if (birthFamily == null && learned.isEmpty()) return;
    var history = NestHistory.get(level.getServer());
    learned.removeIf(g -> !g.unresolved(history));
    if (birthFamily == null) return;
    var home = GlobalPos.of(level.dimension(), dragon.getNest());
    for (var relative :
        level.getEntitiesOfClass(
            DragonAnimal.class,
            dragon.getBoundingBox().inflate(8),
            other ->
                other != dragon
                    && other.isAlive()
                    && other.getSpecies() == dragon.getSpecies()
                    && other.distanceToSqr(dragon) <= 64)) {
      var otherHome = GlobalPos.of(level.dimension(), relative.getNest());
      var otherMemory = relative.family();
      if (!birthFamily.equals(otherHome)
          && !birthFamily.equals(otherMemory.birthFamily)
          && !relative.getUUID().equals(mother)
          && !relative.getUUID().equals(father)) continue;
      if (home.equals(otherHome)
          && !awaitingHomeFamily
          && !otherMemory.awaitingHomeFamily
          && learned.isEmpty()
          && otherMemory.learned.isEmpty()) continue;
      if (!dragon.hasLineOfSight(relative)) continue;
      if (home.equals(otherHome) && (knowsHome() || otherMemory.knowsHome())) {
        awaitingHomeFamily = false;
        otherMemory.awaitingHomeFamily = false;
      }
      learn(history, home, otherHome, otherMemory);
      otherMemory.learn(history, otherHome, home, this);
    }
  }

  private void learn(
      NestHistory history, GlobalPos home, GlobalPos otherHome, DragonFamilyMemory other) {
    if (!home.equals(otherHome) && other.knowsHome())
      history
          .cases(otherHome)
          .forEach(
              (egg, incident) ->
                  incident.thieves.forEach(
                      (thief, verdict) ->
                          learned.add(new Grudge(otherHome, egg, thief, verdict.incident()))));
    for (var grudge : other.learned)
      if (!grudge.home.equals(home) && grudge.unresolved(history)) learned.add(grudge);
  }

  public void save(CompoundTag tag) {
    if (birthFamily != null) {
      var origin = new CompoundTag();
      NestEgg.writePosition(origin, birthFamily);
      if (awaitingHomeFamily) origin.putBoolean("AwaitingFamily", true);
      if (mother != null) origin.putUUID("Mother", mother);
      if (father != null) origin.putUUID("Father", father);
      tag.put("BirthFamily", origin);
    }
    if (learned.isEmpty()) return;
    var list = new ListTag();
    for (var grudge : learned) {
      var entry = new CompoundTag();
      NestEgg.writePosition(entry, grudge.home);
      entry.putUUID("Egg", grudge.egg);
      entry.putUUID("Thief", grudge.thief);
      entry.putUUID("Incident", grudge.incident);
      list.add(entry);
    }
    tag.put("LearnedEggGrudges", list);
  }

  public void load(CompoundTag tag) {
    var origin = tag.getCompound("BirthFamily");
    birthFamily = NestEgg.readPosition(origin);
    awaitingHomeFamily = origin.getBoolean("AwaitingFamily");
    mother = origin.hasUUID("Mother") ? origin.getUUID("Mother") : null;
    father = origin.hasUUID("Father") ? origin.getUUID("Father") : null;
    learned.clear();
    for (var raw : tag.getList("LearnedEggGrudges", Tag.TAG_COMPOUND)) {
      var entry = (CompoundTag) raw;
      var home = NestEgg.readPosition(entry);
      if (home != null && entry.hasUUID("Egg") && entry.hasUUID("Thief"))
        learned.add(
            new Grudge(
                home,
                entry.getUUID("Egg"),
                entry.getUUID("Thief"),
                entry.hasUUID("Incident") ? entry.getUUID("Incident") : entry.getUUID("Egg")));
    }
  }
}
