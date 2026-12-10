package io.github.meistermods.dragonous.reputation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Dragon reputation for each player across all dimensions of one server save. */
public final class DragonReputation extends SavedData {
  private final Map<UUID, Integer> scores = new HashMap<>();

  private DragonReputation() {}

  public static DragonReputation get(MinecraftServer server) {
    return server
        .overworld()
        .getDataStorage()
        .computeIfAbsent(DragonReputation::load, DragonReputation::new, "dragonous_reputation");
  }

  public int score(UUID playerId) {
    return scores.getOrDefault(playerId, 0);
  }

  /** Apply a reward or penalty on the server thread and return the resulting reputation. */
  public int adjust(UUID playerId, int delta) {
    int previous = score(playerId);
    int next = clamp((long) previous + delta);
    if (next != previous) {
      if (next == 0) scores.remove(playerId);
      else scores.put(playerId, next);
      setDirty();
    }
    return next;
  }

  private static int clamp(long score) {
    return (int) Math.max(-100, Math.min(100, score));
  }

  private static DragonReputation load(CompoundTag tag) {
    var data = new DragonReputation();
    for (Tag element : tag.getList("Players", Tag.TAG_COMPOUND)) {
      CompoundTag entry = (CompoundTag) element;
      if (!entry.hasUUID("Player")) continue;
      int value = clamp(entry.getLong("Score"));
      if (value != 0) data.scores.put(entry.getUUID("Player"), value);
    }
    return data;
  }

  @Override
  public CompoundTag save(CompoundTag tag) {
    ListTag players = new ListTag();
    scores.forEach(
        (player, score) -> {
          CompoundTag entry = new CompoundTag();
          entry.putUUID("Player", player);
          entry.putInt("Score", score);
          players.add(entry);
        });
    tag.put("Players", players);
    return tag;
  }
}
