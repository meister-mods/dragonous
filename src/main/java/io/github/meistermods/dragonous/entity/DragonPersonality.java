package io.github.meistermods.dragonous.entity;

import java.util.Locale;
import java.util.UUID;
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

  private final int[] values = new int[Trait.values().length];

  DragonPersonality(UUID id) {
    var random =
        RandomSource.create(
            id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 17));
    for (var trait : Trait.values()) values[trait.ordinal()] = random.nextInt(101);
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
