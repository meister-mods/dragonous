package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** One parent pair per hatchling. The reverse index is rebuilt without touching entity chunks. */
public final class DragonLineage extends SavedData {
  private record Pair(UUID mother, UUID father) {}

  private final Map<UUID, Pair> parents = new HashMap<>();
  private final Map<UUID, List<UUID>> children = new HashMap<>();
  private final Set<UUID> exhibited = new HashSet<>();

  public static DragonLineage get(MinecraftServer server) {
    return server
        .overworld()
        .getDataStorage()
        .computeIfAbsent(DragonLineage::load, DragonLineage::new, "dragonous_lineage");
  }

  public void remember(DragonAnimal dragon) {
    var family = dragon.family();
    if (family.mother() != null
        && family.father() != null
        && record(dragon.getUUID(), family.mother(), family.father())) setDirty();
  }

  private boolean record(UUID child, UUID mother, UUID father) {
    if (mother.equals(father)
        || child.equals(mother)
        || child.equals(father)
        || parents.putIfAbsent(child, new Pair(mother, father)) != null) return false;
    children.computeIfAbsent(mother, id -> new ArrayList<>()).add(child);
    children.computeIfAbsent(father, id -> new ArrayList<>()).add(child);
    return true;
  }

  @Nullable
  public UUID parent(@Nullable UUID id, boolean mother) {
    var pair = parents.get(id);
    return pair == null ? null : (mother ? pair.mother : pair.father);
  }

  public List<UUID> children(UUID id) {
    return List.copyOf(children.getOrDefault(id, List.of()));
  }

  public boolean exhibited(UUID child) {
    return exhibited.contains(child);
  }

  public boolean exhibit(DragonAnimal child) {
    remember(child);
    if (!parents.containsKey(child.getUUID()) || !exhibited.add(child.getUUID())) return false;
    setDirty();
    return true;
  }

  @Override
  public CompoundTag save(CompoundTag tag) {
    var list = new ListTag();
    parents.forEach(
        (child, pair) -> {
          var entry = new CompoundTag();
          entry.putUUID("Id", child);
          entry.putUUID("Mother", pair.mother);
          entry.putUUID("Father", pair.father);
          if (exhibited.contains(child)) entry.putBoolean("Exhibited", true);
          list.add(entry);
        });
    tag.put("Births", list);
    return tag;
  }

  static DragonLineage load(CompoundTag tag) {
    var result = new DragonLineage();
    for (var raw : tag.getList("Births", Tag.TAG_COMPOUND)) {
      var entry = (CompoundTag) raw;
      if (entry.hasUUID("Id")
          && entry.hasUUID("Mother")
          && entry.hasUUID("Father")
          && result.record(entry.getUUID("Id"), entry.getUUID("Mother"), entry.getUUID("Father"))
          && entry.getBoolean("Exhibited")) result.exhibited.add(entry.getUUID("Id"));
    }
    return result;
  }
}
