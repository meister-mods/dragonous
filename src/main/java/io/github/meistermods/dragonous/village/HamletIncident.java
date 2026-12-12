package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.item.ModItems;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class HamletIncident {
  public enum Kind {
    BOUNDARY,
    RAID,
    LOSS,
    RESCUE,
    LEGEND,
    LIVESTOCK,
    VENGEANCE;

    boolean attack() {
      return this == RAID || this == LOSS || this == LIVESTOCK || this == VENGEANCE;
    }

    private int bounty() {
      return switch (this) {
        case VENGEANCE -> 15;
        case LOSS -> 12;
        default -> 7;
      };
    }

    public Component label() {
      return Component.translatable("hamlet.dragonous.incident." + name().toLowerCase(Locale.ROOT));
    }

    public boolean allows(Route route) {
      if (this == RESCUE) return route == Route.AID;
      return route != Route.AID && !(this == BOUNDARY && route == Route.HUNT);
    }
  }

  public enum Route {
    HUNT(-6),
    MOVE(8),
    DEFEND(5),
    AID(0);

    public final int affinity;

    Route(int affinity) {
      this.affinity = affinity;
    }

    public String id() {
      return name().toLowerCase(Locale.ROOT);
    }

    public Component label() {
      return Component.translatable("hamlet.dragonous.route." + id());
    }

    public ItemStack reward(Kind kind, int stage) {
      return switch (this) {
        case HUNT ->
            new ItemStack(Items.EMERALD, stage >= DragonAnimal.ANCIENT_STAGE ? 20 : kind.bounty());
        case MOVE -> new ItemStack(Items.EMERALD, 10);
        case DEFEND -> new ItemStack(ModItems.MANA_CRYSTAL.get(), 2);
        case AID -> new ItemStack(Items.EMERALD, 3);
      };
    }
  }

  final UUID subject;
  final BlockPos center;
  final DragonSpecies species;
  final int stage;
  final BlockPos origin;
  final Map<UUID, Route> pledges = new HashMap<>();
  Kind kind;
  long expires;
  @Nullable UUID defender;
  @Nullable UUID bereaved;
  long lastGuard;
  int guardedTicks;

  HamletIncident(BlockPos center, LivingEntity target, Kind kind, long expires) {
    this(
        center,
        target.getUUID(),
        kind,
        target instanceof DragonAnimal dragon ? dragon.getSpecies() : DragonSpecies.DRAGON,
        target instanceof DragonAnimal dragon ? dragon.getGrowthStage() : 0,
        target instanceof DragonAnimal dragon ? dragon.getNest() : target.blockPosition(),
        expires);
  }

  private HamletIncident(
      BlockPos center,
      UUID subject,
      Kind kind,
      DragonSpecies species,
      int stage,
      BlockPos origin,
      long expires) {
    this.center = center;
    this.subject = subject;
    this.kind = kind;
    this.species = species;
    this.stage = stage;
    this.origin = origin;
    this.expires = expires;
  }

  void stopGuarding() {
    defender = null;
    guardedTicks = 0;
  }

  boolean guarding(long now) {
    // Guard progress is earned in consecutive loaded ticks. A departed dragon cannot keep
    // the player hostile to the whole settlement until a chunk is loaded again.
    if (defender != null && now - lastGuard > 20) stopGuarding();
    return defender != null;
  }

  CompoundTag save() {
    var tag = new CompoundTag();
    tag.putUUID("Subject", subject);
    tag.putString("Kind", kind.name());
    tag.putString("Species", species.name());
    tag.putInt("Stage", stage);
    tag.putLong("Origin", origin.asLong());
    tag.putLong("Expires", expires);
    if (bereaved != null) tag.putUUID("Bereaved", bereaved);
    var players = new ListTag();
    pledges.forEach(
        (id, route) -> {
          var entry = new CompoundTag();
          entry.putUUID("Player", id);
          entry.putString("Route", route.name());
          players.add(entry);
        });
    tag.put("Pledges", players);
    return tag;
  }

  @Nullable
  static HamletIncident read(BlockPos center, CompoundTag tag) {
    if (!tag.hasUUID("Subject") || !tag.contains("Origin", Tag.TAG_LONG)) return null;
    try {
      var incident =
          new HamletIncident(
              center,
              tag.getUUID("Subject"),
              Kind.valueOf(tag.getString("Kind")),
              DragonSpecies.valueOf(tag.getString("Species")),
              tag.getInt("Stage"),
              BlockPos.of(tag.getLong("Origin")),
              tag.getLong("Expires"));
      if (tag.hasUUID("Bereaved")) incident.bereaved = tag.getUUID("Bereaved");
      for (var raw : tag.getList("Pledges", Tag.TAG_COMPOUND)) {
        var entry = (CompoundTag) raw;
        if (!entry.hasUUID("Player")) continue;
        var route = Route.valueOf(entry.getString("Route"));
        if (incident.kind.allows(route)) incident.pledges.put(entry.getUUID("Player"), route);
      }
      return incident;
    } catch (IllegalArgumentException unknown) {
      return null;
    }
  }
}
