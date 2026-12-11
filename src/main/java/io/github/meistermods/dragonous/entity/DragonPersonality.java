package io.github.meistermods.dragonous.entity;

import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** A dragon keeps its temperament across unloads, dimension changes and server restarts. */
public final class DragonPersonality {
  public enum Trait {
    AGGRESSION,
    COURAGE,
    CURIOSITY,
    SOCIABILITY,
    GREED,
    LOYALTY;

    public String key() {
      return "personality.dragonous." + name().toLowerCase(Locale.ROOT);
    }
  }

  private final int[] values;

  DragonPersonality(UUID id) {
    this(new int[Trait.values().length]);
    var random =
        RandomSource.create(
            id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 17));
    for (var trait : Trait.values()) values[trait.ordinal()] = random.nextInt(101);
  }

  private DragonPersonality(int[] values) {
    this.values = values;
  }

  public static DragonPersonality inherit(
      DragonPersonality mother, DragonPersonality father, RandomSource random) {
    var child = new int[Trait.values().length];
    for (var trait : Trait.values()) {
      int weight = random.nextIntBetweenInclusive(25, 75);
      child[trait.ordinal()] =
          (mother.value(trait) * weight + father.value(trait) * (100 - weight) + 50) / 100;
    }
    return new DragonPersonality(child);
  }

  public void writeTo(CompoundTag tag) {
    tag.putIntArray("Temperament", values.clone());
  }

  @Nullable
  public static DragonPersonality read(CompoundTag tag) {
    var scores = tag.getIntArray("Temperament");
    if (scores.length != Trait.values().length) return null;
    for (int score : scores) if (score < 0 || score > 100) return null;
    return new DragonPersonality(scores.clone());
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof DragonPersonality personality
        && Arrays.equals(values, personality.values);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(values);
  }

  public int value(Trait trait) {
    return values[trait.ordinal()];
  }

  public int ridingTrust() {
    return 85 - value(Trait.COURAGE) / 10;
  }

  int trustToKeepRider() {
    return ridingTrust() - value(Trait.LOYALTY) / 5;
  }

  float impactBuckChance(float maxHealthFractionLost) {
    float minimum = 0.10F;
    float guaranteed = 0.12F + 0.0028F * value(Trait.COURAGE);
    return Mth.clamp((maxHealthFractionLost - minimum) / (guaranteed - minimum), 0, 1);
  }
}
