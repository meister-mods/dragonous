package io.github.meistermods.dragonous.entity;

import net.minecraft.util.RandomSource;

final class DragonInheritance {
  static int[] inherit(int[] first, int[] second, RandomSource random) {
    var child = new int[first.length];
    for (int i = 0; i < child.length; i++) {
      int lower = Math.min(first[i], second[i]);
      int upper = Math.max(first[i], second[i]);
      int margin = (upper - lower) / 10;
      child[i] =
          random.nextIntBetweenInclusive(
              Math.max(0, lower - margin), Math.min(100, upper + margin));
    }
    return child;
  }

  private DragonInheritance() {}
}
