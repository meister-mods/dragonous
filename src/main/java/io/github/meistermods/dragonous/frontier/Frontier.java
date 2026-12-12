package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;

/** One landmark per cell, surrounded by a transition to ordinary Wilds terrain. */
public enum Frontier {
  BONE_WASTES(DragonSpecies.DRAKE, null, 77),
  SKY_ISLES(DragonSpecies.SKY_DRAGON, null, 146),
  CRYSTAL_RIFT(DragonSpecies.DRAKE, null, 49),
  PRIMEVAL_FOREST(DragonSpecies.WYVERN, DragonBreath.POISON, 74),
  EMBER_BASIN(DragonSpecies.DRAGON, DragonBreath.FIRE, 84),
  EVERFROST(DragonSpecies.DRAGON, DragonBreath.ICE, 80),
  FORGOTTEN_FEN(DragonSpecies.DRAGON, DragonBreath.CURSE, 67);

  static final int WIDTH = 512;
  private static final Frontier[] TYPES = values();
  private final ResourceKey<Biome> key;
  public final DragonSpecies species;
  @Nullable public final DragonBreath breath;
  public final int height;

  Frontier(DragonSpecies species, @Nullable DragonBreath breath, int height) {
    this.species = species;
    this.breath = breath;
    this.height = height;
    key =
        ResourceKey.create(
            Registries.BIOME, ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, id()));
  }

  public String id() {
    return name().toLowerCase(Locale.ROOT);
  }

  public Component title() {
    return Component.translatable("biome.dragonous." + id());
  }

  public ResourceKey<Biome> key() {
    return key;
  }

  @Nullable
  public static Frontier of(Holder<Biome> biome) {
    for (var type : TYPES) if (biome.is(type.key)) return type;
    return null;
  }

  public static Cell at(long seed, int x, int z) {
    return cell(seed, Math.floorDiv(x, WIDTH), Math.floorDiv(z, WIDTH));
  }

  // Seeded bijection over seven slots. Every 3 x 3 neighbourhood contains all seven types.
  private static Cell cell(long seed, int gx, int gz) {
    long scramble = mix(seed ^ 0x72a9e105L);
    int slot = ((scramble & 1) == 0 ? gx + 3 * gz : 3 * gx - gz);
    int index =
        Math.floorMod(
            slot * (1 + (int) ((scramble >>> 4) % 6)) + (int) (scramble >>> 34), TYPES.length);
    long salt = mix(seed ^ Mth.getSeed(gx, 987, gz));
    return new Cell(
        TYPES[index],
        gx * WIDTH + 220 + (int) (salt & 63),
        gz * WIDTH + 220 + (int) ((salt >>> 8) & 63),
        salt);
  }

  static long mix(long n) {
    n = (n ^ (n >>> 30)) * 0xbf58476d1ce4e5b9L;
    n = (n ^ (n >>> 27)) * 0x94d049bb133111ebL;
    return n ^ (n >>> 31);
  }

  /**
   * Only evaluates coordinates. In particular the atlas never asks the server to load a
   * destination.
   */
  public Cell nearest(long seed, BlockPos origin) {
    return Objects.requireNonNull(landmarks(seed, origin, pos -> true).get(this));
  }

  // A player at a border corner may have to search a full 3 x 3 group inward.
  // Scan once for the entire atlas, allowing for partial cells at both edges.
  static Map<Frontier, Cell> landmarks(long seed, BlockPos origin, Predicate<BlockPos> reachable) {
    int gx = Math.floorDiv(origin.getX(), WIDTH), gz = Math.floorDiv(origin.getZ(), WIDTH);
    var nearest = new EnumMap<Frontier, Cell>(Frontier.class);
    for (int dx = -4; dx <= 4; dx++)
      for (int dz = -4; dz <= 4; dz++) {
        var site = cell(seed, gx + dx, gz + dz);
        var center = site.center();
        if (!reachable.test(center)) continue;
        var best = nearest.get(site.region);
        if (best == null || center.distSqr(origin) < best.center().distSqr(origin))
          nearest.put(site.region, site);
      }
    return nearest;
  }

  public record Cell(Frontier region, int x, int z, long salt) {
    public BlockPos center() {
      return new BlockPos(x, region.height, z);
    }

    /** Keep a small patch of usable habitat off the main trail, centered in its own chunk. */
    public BlockPos roost() {
      int dx =
          switch (region) {
            case SKY_ISLES -> 3;
            case CRYSTAL_RIFT -> 5;
            default -> 4;
          };
      int dz =
          switch (region) {
            case SKY_ISLES -> 4;
            case CRYSTAL_RIFT -> 2;
            default -> 3 + (int) (salt >>> 38 & 1);
          };
      int y =
          switch (region) {
            case BONE_WASTES -> 77;
            case SKY_ISLES -> 132 + (int) (salt >>> 40 & 15);
            case CRYSTAL_RIFT -> 90;
            case PRIMEVAL_FOREST -> 75;
            case EMBER_BASIN -> 79;
            case EVERFROST -> 83;
            case FORGOTTEN_FEN -> 68;
          };
      return new BlockPos(
          (x & ~15) + 8 + ((salt >>> 36 & 1) == 0 ? 16 * dx : -16 * dx),
          y,
          (z & ~15) + 8 + ((salt >>> 37 & 1) == 0 ? 16 * dz : -16 * dz));
    }

    public Direction roostFacing() {
      return (salt >>> 36 & 1) == 0 ? Direction.WEST : Direction.EAST;
    }

    // Warped edge is always contained within the cell, including negative coordinates.
    public double weight(int worldX, int worldZ) {
      int u = worldX - x, v = worldZ - z;
      int r2 = u * u + v * v;
      if (r2 > 218 * 218) return 0;
      if (r2 < 112 * 112) return 1;
      double phase = (salt & 255) * 0.025;
      double edge =
          182
              + 14 * Math.sin(u * 0.043 + phase)
              + 15 * Math.sin(v * 0.035 - phase)
              + 6 * Math.cos((u - v) * 0.071);
      double t = Mth.clamp((edge - Math.sqrt(r2)) / 34, 0, 1);
      return t * t * (3 - 2 * t);
    }

    public boolean contains(int x, int z) {
      return weight(x, z) > .12;
    }
  }
}
