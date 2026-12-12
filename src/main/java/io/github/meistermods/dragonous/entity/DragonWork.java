package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.sanctuary.Facility;
import io.github.meistermods.dragonous.sanctuary.Sanctuary;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Voluntary visits yield to combat, riders, commands and returning to the nest. */
final class DragonWork extends Goal {
  private final DragonAnimal dragon;
  private long restUntil, deadline;
  @Nullable private BlockPos home, station;
  @Nullable private Facility purpose;
  @Nullable private UUID keeper;
  @Nullable private LivingEntity quarry;
  private int progress;
  private boolean preferEnergy;

  DragonWork(DragonAnimal dragon) {
    this.dragon = dragon;
    setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
  }

  boolean invite(Sanctuary post, ServerPlayer owner, Map<Facility, BlockPos> sites) {
    long now = dragon.level().getGameTime();
    if (home != null && now <= deadline || now < restUntil || !free(post, owner)) return false;
    Facility task = choose(post, owner, sites);
    if (task == null) return false;
    home = post.getBlockPos();
    keeper = owner.getUUID();
    purpose = task;
    station = sites.get(task);
    deadline = now + 360;
    progress = 0;
    return true;
  }

  private boolean free(Sanctuary post, ServerPlayer owner) {
    return !dragon.isNoAi()
        && !dragon.isLeashed()
        && !dragon.companion.assigned()
        && post.belongsTo(owner)
        && post.resident(dragon)
        && dragon.trustsForCare(owner, 35);
  }

  private boolean willing(ServerPlayer owner) {
    return dragon.getGrowthStage() >= 4
        && dragon.getHunger() >= 11
        && dragon.getHealth() >= dragon.getMaxHealth() * .65f
        && dragon.trust(owner.getUUID()) >= 70;
  }

  @Nullable
  private Facility choose(Sanctuary post, ServerPlayer owner, Map<Facility, BlockPos> sites) {
    var pantry = post.supplies();
    if (dragon.getHunger() <= 14
        && sites.containsKey(Facility.TROUGH)
        && pantry.hasAnyMatching(s -> s.is(DragonBonds.FOOD))) return Facility.TROUGH;
    if (dragon.getHealth() < dragon.getMaxHealth()
        && sites.containsKey(Facility.INFIRMARY)
        && pantry.hasAnyMatching(s -> s.is(ModItems.SUNBLOOM.get().asItem())))
      return Facility.INFIRMARY;
    if (!post.working() || !willing(owner)) return null;
    var pad = sites.get(Facility.RUNWAY);
    if (pad != null
        && dragon.getSpecies() != DragonSpecies.DRAKE
        && SanctuaryLabor.readyForLaunch(owner, pad)) return Facility.RUNWAY;
    boolean charging = post.energy() < Sanctuary.CAPACITY && sites.containsKey(Facility.RESERVOIR);
    if (charging && preferEnergy) return Facility.RESERVOIR;
    var workshop = sites.get(Facility.WORKSHOP);
    if (workshop != null && SanctuaryLabor.available(dragon, owner, post, workshop))
      return Facility.WORKSHOP;
    return charging ? Facility.RESERVOIR : null;
  }

  @Nullable
  private Sanctuary current() {
    if (home == null
        || dragon.level().getGameTime() > deadline
        || !(dragon.level() instanceof ServerLevel world)) return null;
    var post = Sanctuary.at(world, home);
    if (post == null
        || station == null
        || purpose == null
        || !world.hasChunkAt(station)
        || !world.getBlockState(station).is(purpose.block)) return null;
    var owner = post.keeper();
    if (owner == null || !owner.getUUID().equals(keeper) || !free(post, owner)) return null;
    if (isJob() && (!post.working() || !willing(owner))) return null;
    return post;
  }

  private boolean isJob() {
    return purpose != Facility.TROUGH && purpose != Facility.INFIRMARY;
  }

  @Override
  public boolean canUse() {
    return current() != null;
  }

  @Override
  public boolean canContinueToUse() {
    return canUse();
  }

  @Override
  public boolean requiresUpdateEveryTick() {
    return true;
  }

  @Override
  public void start() {
    approach();
  }

  private void approach() {
    // A heavy drake cannot climb onto a workbench or an occupied feeder. Offer all sides.
    var entries = new HashSet<BlockPos>();
    for (var direction : Direction.Plane.HORIZONTAL) {
      var edge = station.relative(direction, 2);
      if (!dragon.level().hasChunkAt(edge)) continue;
      for (int y = -1; y <= 1; y++) {
        var candidate = edge.above(y);
        if (dragon.level().getBlockState(candidate).canBeReplaced()
            && (dragon.getSpecies() == DragonSpecies.SKY_DRAGON
                || dragon.level().getBlockState(candidate.below()).isSolid())) {
          entries.add(candidate);
          break;
        }
      }
    }
    if (entries.isEmpty()) entries.add(station.above());
    var nav = dragon.getNavigation();
    nav.moveTo(nav.createPath(entries, 0), 1.0);
  }

  private boolean clear(Vec3 point) {
    var hit =
        dragon
            .level()
            .clip(
                new ClipContext(
                    dragon.getEyePosition(),
                    point,
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    dragon));
    return hit.getType() == HitResult.Type.MISS
        || station.equals(hit.getBlockPos())
        || purpose == Facility.WORKSHOP
            && dragon.getSpecies() == DragonSpecies.DRAKE
            && station.above().equals(hit.getBlockPos());
  }

  @Override
  public void tick() {
    var post = current();
    if (post == null) return;
    var owner = post.keeper();
    if (owner == null) return;
    var point = Vec3.atCenterOf(station).add(0, .49, 0);
    dragon.getLookControl().setLookAt(point.x, point.y, point.z, 25, 25);
    if (dragon.distanceToSqr(point) > 12.25 || !clear(point)) {
      if (dragon.tickCount % 20 == 0) approach();
      progress = 0;
      return;
    }
    dragon.getNavigation().stop();
    if (++progress < (isJob() ? duration(owner) : 12)) return;
    if (purpose == Facility.WORKSHOP) preferEnergy = true;
    if (purpose == Facility.RESERVOIR) preferEnergy = false;
    if (station.equals(post.facilities().get(purpose)) && perform(post, owner)) {
      int rest =
          isJob()
              ? 1200
                  - 2
                      * (dragon.trust(keeper)
                          + dragon.getPersonality().value(DragonPersonality.Trait.LOYALTY))
              : 200;
      restUntil = dragon.level().getGameTime() + rest;
      dragon.playSound(
          isJob() ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.GENERIC_EAT, .75F, .85F);
      owner
          .serverLevel()
          .sendParticles(
              isJob() ? ParticleTypes.ENCHANT : ParticleTypes.HAPPY_VILLAGER,
              point.x,
              point.y + 1,
              point.z,
              12,
              .42,
              .15,
              .42,
              .05);
    } else restUntil = dragon.level().getGameTime() + 160;
    home = null;
  }

  private int duration(ServerPlayer owner) {
    return 95
        - (dragon.trust(owner.getUUID())
                + dragon.getPersonality().value(DragonPersonality.Trait.LOYALTY)
                + dragon.getPersonality().value(DragonPersonality.Trait.CURIOSITY))
            / 4;
  }

  private boolean perform(Sanctuary post, ServerPlayer owner) {
    int charge = 0;
    switch (purpose) {
      case TROUGH -> {
        if (dragon.getHunger() > 14 || !SanctuaryLabor.consume(post, s -> s.is(DragonBonds.FOOD)))
          return false;
        dragon.setHunger(dragon.getHunger() + 7);
      }
      case INFIRMARY -> {
        float before = dragon.getHealth();
        var herb = ModItems.SUNBLOOM.get().asItem();
        if (before >= dragon.getMaxHealth() || !post.supplies().hasAnyMatching(s -> s.is(herb)))
          return false;
        dragon.heal(8);
        if (dragon.getHealth() <= before || !SanctuaryLabor.consume(post, s -> s.is(herb)))
          return false;
      }
      case RESERVOIR -> {
        if (post.energy() >= Sanctuary.CAPACITY) return false;
        charge =
            4
                + dragon.getGrowthStage()
                + dragon.getPersonality().value(DragonPersonality.Trait.LOYALTY) / 25;
      }
      case RUNWAY -> {
        if (!SanctuaryLabor.launch(owner, station)) return false;
      }
      case WORKSHOP -> {
        if (!SanctuaryLabor.perform(dragon, owner, post, station)) return false;
        if (dragon.getSpecies() == DragonSpecies.WYVERN) quarry = dragon.getTarget();
      }
      default -> {
        return false;
      }
    }
    if (isJob()) dragon.setHunger(dragon.getHunger() - 2);
    post.completed(owner, isJob(), charge);
    return true;
  }

  boolean pursuing(@Nullable LivingEntity target) {
    if (quarry == null) return false;
    if (target == quarry && target instanceof Enemy && target.isAlive() && dragon.canAttack(target))
      return true;
    quarry = null;
    return false;
  }

  @Override
  public void stop() {
    home = null;
    dragon.getNavigation().stop();
  }

  void save(CompoundTag tag) {
    if (restUntil > dragon.level().getGameTime()) tag.putLong("RestUntil", restUntil);
  }

  void load(CompoundTag tag) {
    restUntil = tag.getLong("RestUntil");
    home = null;
    quarry = null;
  }
}
