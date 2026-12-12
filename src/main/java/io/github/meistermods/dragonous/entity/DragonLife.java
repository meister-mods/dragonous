package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.frontier.Chronicle;
import io.github.meistermods.dragonous.frontier.Frontier;
import io.github.meistermods.dragonous.frontier.RegionalEcology;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Tracks only simulated time. A keeper's dragon can never be lost to a population estimate. */
final class DragonLife {
  static final int DAY = 24000;
  private int lived, adultTicks, review;
  private boolean protectedLife, independent, old;
  @Nullable private BlockPos observed;
  private int lastStage;

  void protect() {
    protectedLife = true;
  }

  void release(ServerLevel world, DragonAnimal dragon) {
    protect();
    independent = true;
    RegionalEcology.get(world).release(world, dragon);
  }

  void tick(ServerLevel world, DragonAnimal dragon) {
    var home = dragon.getNest();
    if (!home.equals(observed) || dragon.getGrowthStage() != lastStage) {
      RegionalEcology.get(world).observe(world, dragon);
      lastStage = dragon.getGrowthStage();
      observed = home;
    }
    if (dragon.isNoAi()) return;
    if (lived < Integer.MAX_VALUE) lived++;
    if (dragon.getGrowthStage() >= DragonAnimal.ADULT_STAGE && adultTicks < Integer.MAX_VALUE)
      adultTicks++;
    if ((dragon.tickCount + dragon.getId()) % 1200 != 0) return;
    consider(world, dragon);
  }

  private static boolean caredFor(DragonAnimal d) {
    return d.hasCustomName()
        || d.bonds.hasTrust()
        || d.hasPanniers()
        || d.companion.assigned()
        || d.isLeashed()
        || d.isPassenger()
        || d.isVehicle();
  }

  void consider(ServerLevel world, DragonAnimal d) {
    if (caredFor(d)) protect();
    if (protectedLife || !d.isAlive() || d.isNoAi()) return;
    if (lived >= (180 + Math.floorMod(d.getUUID().hashCode(), 61)) * DAY
        && d.getTarget() == null
        && !old) {
      d.kill();
      if (!d.isAlive()) {
        old = true;
        Chronicle.record(world, d.getNest(), Chronicle.Event.OLD_AGE);
      }
      return;
    }
    var home = d.getNest();
    if (!world.hasChunkAt(home)) return;
    var ecology = RegionalEcology.get(world);
    var local = ecology.observe(world, d);
    var f = Frontier.of(world.getBiome(home));
    boolean nativeHabitat = f != null && f.species == d.getSpecies();
    // An empty nursery can otherwise stall indefinitely in a simulated chunk
    // with no new prey. A small meal allows half-speed growth and keeps hunting active.
    if (nativeHabitat
        && d.getGrowthStage() < DragonAnimal.ADULT_STAGE
        && d.getHunger() <= 1
        && d.getTarget() == null
        && home.closerToCenterThan(d.position(), 24)
        && ecology.feedYoung(world, home)) {
      d.setHunger(d.getHunger() + 4);
      return;
    }
    // Well-matched residents forage more efficiently. Poor conditions cost an extra ration.
    if (local.forage() >= 60 && nativeHabitat && d.getRandom().nextInt(3) == 0)
      d.setHunger(d.getHunger() + 1);
    else if (local.forage() < 25 && !nativeHabitat && d.getRandom().nextBoolean())
      d.setHunger(d.getHunger() - 1);
    if (lived < review
        || d.getTarget() != null
        || d.getGrowthStage() < DragonAnimal.ADULT_STAGE
        || !home.closerToCenterThan(d.position(), 24)
        || d.getHealth() < d.getMaxHealth() * .5) return;
    review = lived + DAY;
    var neighbors =
        world.getEntitiesOfClass(
            DragonAnimal.class, new AABB(home).inflate(64), a -> a.isAlive() && a != d);
    int siblings = 0;
    boolean contested = false;
    for (var other : neighbors) {
      if (other.getNest().equals(home)) siblings++;
      else if (other.getNest().closerThan(home, 30)
          && other.getGrowthStage() >= DragonAnimal.ADULT_STAGE
          && strength(other) > strength(d)
          && !related(d, other)) contested = true;
    }
    boolean grown = !independent && adultTicks >= DAY && d.family().mother() != null;
    boolean scarce = local.crowded() || d.getHunger() <= 3;
    if (!grown && !contested && !scarce && siblings < 5) return;
    if (!grown && adultTicks < DAY) return;
    var next = destination(world, d, neighbors);
    if (next == null) {
      review = lived + DAY / 4;
      return;
    }
    d.family().leavingNest(world, d);
    d.setNest(next);
    independent = true;
    RegionalEcology.get(world).observe(world, d);
    Chronicle.record(world, next, contested ? Chronicle.Event.CONTEST : Chronicle.Event.MIGRATION);
  }

  private static int strength(DragonAnimal d) {
    return 100 * d.getGrowthStage()
        + d.getPersonality().value(DragonPersonality.Trait.COURAGE)
        + d.getPersonality().value(DragonPersonality.Trait.AGGRESSION) / 2;
  }

  static boolean related(DragonAnimal a, DragonAnimal b) {
    var x = a.family();
    var y = b.family();
    return a.getUUID().equals(y.mother())
        || a.getUUID().equals(y.father())
        || b.getUUID().equals(x.mother())
        || b.getUUID().equals(x.father())
        || (x.mother() != null && x.mother().equals(y.mother()))
        || (x.father() != null && x.father().equals(y.father()));
  }

  /** Prefer an unrelated mate, then sample dry clearings within already loaded terrain. */
  @Nullable
  private static BlockPos destination(ServerLevel w, DragonAnimal d, List<DragonAnimal> neighbors) {
    for (var a : neighbors) {
      var candidate = a.getNest();
      if (a.getSpecies() == d.getSpecies()
          && a.isFemale() != d.isFemale()
          && !related(a, d)
          && a.getGrowthStage() >= DragonAnimal.ADULT_STAGE
          && !caredFor(a)
          && !a.life.protectedLife
          && !candidate.closerThan(d.getNest(), 32)
          && candidate.closerThan(d.getNest(), 68)
          && w.hasChunkAt(candidate)
          && a.getTarget() == null
          && candidate.closerToCenterThan(a.position(), 16)
          && neighbors.stream().filter(q -> q.getNest().equals(candidate)).limit(3).count() < 3)
        return candidate;
    }
    BlockPos best = null;
    int score = Integer.MIN_VALUE;
    var random = d.getRandom();
    for (int i = 0; i < 18; i++) {
      float angle = random.nextFloat() * Mth.TWO_PI;
      int distance = 36 + random.nextInt(30);
      var column =
          d.getNest()
              .offset(
                  Mth.floor(Mth.cos(angle) * distance), 0, Mth.floor(Mth.sin(angle) * distance));
      if (!w.hasChunksAt(column.offset(-3, 0, -3), column.offset(3, 0, 3))
          || !w.getWorldBorder().isWithinBounds(column)) continue;
      var p = w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
      if (Math.abs(p.getY() - d.getNest().getY())
          > (d.getSpecies() == DragonSpecies.DRAKE ? 10 : 40)) continue;
      var floor = w.getBlockState(p.below());
      if (!(floor.is(BlockTags.DIRT)
              || floor.is(BlockTags.SAND)
              || floor.is(BlockTags.BASE_STONE_OVERWORLD)
              || floor.is(Blocks.SNOW_BLOCK)
              || floor.is(Blocks.BASALT)
              || floor.is(Blocks.PACKED_ICE))
          || !floor.getFluidState().isEmpty()
          || !w.getBlockState(p).canBeReplaced()) continue;
      var bounds =
          d.getBoundingBox()
              .move(p.getX() + .5 - d.getX(), p.getY() - d.getY(), p.getZ() + .5 - d.getZ());
      if (!w.noCollision(d, bounds) || w.containsAnyLiquid(bounds)) continue;
      if (neighbors.stream().anyMatch(a -> a.getNest().closerThan(p, 32))) continue;
      var region = Frontier.of(w.getBiome(p));
      int local =
          (region != null && region.species == d.getSpecies() ? 25 : 0)
              - Math.abs(p.getY() - d.getNest().getY());
      if (local > score) {
        score = local;
        best = p;
      }
    }
    return best;
  }

  void save(CompoundTag tag) {
    if (lived > 0) tag.putInt("LifeTicks", lived);
    if (adultTicks > 0) tag.putInt("MatureTicks", adultTicks);
    if (review > 0) tag.putInt("NextDispersal", review);
    if (protectedLife) tag.putBoolean("ProtectedLife", true);
    if (independent) tag.putBoolean("Independent", true);
  }

  void load(CompoundTag tag) {
    lived = Math.max(0, tag.getInt("LifeTicks"));
    adultTicks = Mth.clamp(tag.getInt("MatureTicks"), 0, lived);
    review = tag.getInt("NextDispersal");
    protectedLife = tag.getBoolean("ProtectedLife");
    independent = tag.getBoolean("Independent");
    observed = null;
  }
}
