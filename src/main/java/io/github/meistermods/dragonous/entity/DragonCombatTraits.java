package io.github.meistermods.dragonous.entity;

import java.util.Arrays;
import java.util.UUID;
import javax.annotation.Nullable;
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
  @Nullable private final Trait gain;
  @Nullable private final Trait loss;

  private DragonCombatTraits(int[] scores) {
    this(scores, null, null);
  }

  private DragonCombatTraits(int[] scores, @Nullable Trait gain, @Nullable Trait loss) {
    this.scores = scores;
    this.gain = gain;
    this.loss = loss;
  }

  public int score(Trait trait) {
    return scores[trait.ordinal()];
  }

  public int mutation(Trait trait) {
    return trait == gain ? 1 : trait == loss ? -1 : 0;
  }

  /** Trade equal points between distinct traits. A saturated set with no valid pair stays fixed. */
  public DragonCombatTraits mutate(RandomSource random) {
    int start = random.nextInt(scores.length);
    int other = random.nextInt(scores.length);
    for (int i = 0; i < scores.length; i++) {
      int up = (start + i) % scores.length;
      if (scores[up] > 80) continue;
      for (int j = 0; j < scores.length; j++) {
        int down = (other + j) % scores.length;
        if (up == down || scores[down] < 20) continue;
        var mutated = scores.clone();
        mutated[up] += 20;
        mutated[down] -= 20;
        return new DragonCombatTraits(mutated, Trait.values()[up], Trait.values()[down]);
      }
    }
    return this;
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
    if (gain != null && loss != null)
      tag.putIntArray("Mutation", new int[] {gain.ordinal(), loss.ordinal()});
    else tag.remove("Mutation");
  }

  public static DragonCombatTraits read(CompoundTag tag, UUID id) {
    int[] scores = tag.getIntArray("CombatTraits");
    if (scores.length != Trait.values().length) return founder(id);
    for (int score : scores) if (score < 0 || score > 100) return founder(id);
    int[] change = tag.getIntArray("Mutation");
    if (change.length == 2
        && change[0] != change[1]
        && change[0] >= 0
        && change[1] >= 0
        && change[0] < scores.length
        && change[1] < scores.length)
      return new DragonCombatTraits(
          scores.clone(), Trait.values()[change[0]], Trait.values()[change[1]]);
    return new DragonCombatTraits(scores.clone());
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof DragonCombatTraits traits
        && Arrays.equals(scores, traits.scores)
        && gain == traits.gain
        && loss == traits.loss;
  }

  @Override
  public int hashCode() {
    return java.util.Objects.hash(Arrays.hashCode(scores), gain, loss);
  }
}
