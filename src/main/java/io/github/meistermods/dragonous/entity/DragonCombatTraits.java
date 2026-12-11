package io.github.meistermods.dragonous.entity;

import java.util.Arrays;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

/** Heritable combat scores, independent of stage, wounds, equipment and effects. */
public final class DragonCombatTraits {
  // Ordinals identify traits in saved eggs and dragons.
  public enum Trait {
    HEALTH,
    MELEE,
    MAGIC,
    ARMOR,
    KNOCKBACK,
    PHYSICAL_RESISTANCE,
    MAGIC_RESISTANCE,
    FIRE_RESISTANCE,
    FROST_RESISTANCE
  }

  private final int[] scores;

  private DragonCombatTraits(int[] scores) {
    this.scores = scores;
  }

  static DragonCombatTraits founder(UUID id) {
    var random =
        RandomSource.create(
            id.getLeastSignificantBits() ^ Long.rotateLeft(id.getMostSignificantBits(), 29));
    var scores = new int[Trait.values().length];
    for (int i = 0; i < scores.length; i++) scores[i] = random.nextInt(51) + random.nextInt(51);
    return new DragonCombatTraits(scores);
  }

  public static DragonCombatTraits inherit(
      DragonCombatTraits first, DragonCombatTraits second, RandomSource random) {
    return new DragonCombatTraits(DragonInheritance.inherit(first.scores, second.scores, random));
  }

  double adjustment(Trait trait, double maximum) {
    return (scores[trait.ordinal()] - 50) / 50.0 * maximum;
  }

  public void writeTo(CompoundTag tag) {
    tag.putIntArray("CombatTraits", scores.clone());
  }

  public static DragonCombatTraits read(CompoundTag tag, UUID id) {
    int[] scores = tag.getIntArray("CombatTraits");
    if (scores.length != Trait.values().length) return founder(id);
    for (int score : scores) if (score < 0 || score > 100) return founder(id);
    return new DragonCombatTraits(scores.clone());
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof DragonCombatTraits traits && Arrays.equals(scores, traits.scores);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(scores);
  }
}
