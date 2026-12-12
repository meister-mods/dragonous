package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.village.HamletConflicts;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;

final class DragonHunger {
  static final int ROAM_RADIUS = 48;
  private static final int CHASE_RADIUS = 64;
  private static final int SEARCH_RANGE = 24;
  private static final int HUNT_THRESHOLD = 6;
  private static final int TICKS_PER_FOOD = 1200;
  private static final int TICKS_PER_HEAL = 80;
  private final DragonAnimal dragon;
  private int foodTicks;
  private int healTicks;
  @Nullable private LivingEntity prey;
  private long nextAlarm;
  @Nullable private DragonAnimal raided;

  DragonHunger(DragonAnimal dragon) {
    this.dragon = dragon;
  }

  boolean isHungry() {
    return dragon.getHunger() <= HUNT_THRESHOLD;
  }

  void tick(ServerLevel level) {
    if (raided != null && (!raided.isAlive() || dragon.getTarget() != raided || !isHunting(raided)))
      raided = null;
    if (dragon.getHunger() == DragonAnimal.MAX_HUNGER
        && dragon.getHealth() < dragon.getMaxHealth()
        && level.getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION)) {
      if (++healTicks >= TICKS_PER_HEAL) {
        float before = dragon.getHealth();
        dragon.heal(1);
        if (dragon.getHealth() > before) foodTicks += 120;
        healTicks = 0;
      }
    } else {
      healTicks = 0;
    }
    if (++foodTicks >= TICKS_PER_FOOD) {
      dragon.setHunger(dragon.getHunger() - 1);
      foodTicks -= TICKS_PER_FOOD;
    }
  }

  boolean isHunting(LivingEntity target) {
    return target == prey && isHungry();
  }

  boolean pursuePrey(ServerLevel level, DragonReputation reputation) {
    var target = dragon.getTarget();
    boolean canHunt =
        isHungry() && dragon.getNest().closerToCenterThan(dragon.position(), CHASE_RADIUS);
    if (canHunt
        && target != null
        && eligible(target, reputation)
        && (!(target instanceof HamletResident) || dragon.hasLineOfSight(target))) {
      prey = target;
      return true;
    }
    if (prey != null && target == prey) {
      dragon.setTarget(null);
      dragon.setAggressive(false);
      dragon.getNavigation().stop();
    }
    prey = null;
    if (!canHunt || dragon.getTarget() != null || (dragon.tickCount + dragon.getId()) % 10 != 0)
      return false;

    double closest = SEARCH_RANGE * SEARCH_RANGE;
    for (var candidate :
        level.getEntitiesOfClass(
            LivingEntity.class, dragon.getBoundingBox().inflate(SEARCH_RANGE))) {
      double distance = dragon.distanceToSqr(candidate);
      if (distance <= closest
          && eligible(candidate, reputation)
          && dragon.hasLineOfSight(candidate)) {
        closest = distance;
        prey = candidate;
      }
    }
    if (prey == null) return false;
    dragon.setTarget(prey);
    return true;
  }

  private boolean eligible(LivingEntity candidate, DragonReputation reputation) {
    if (candidate == dragon
        || !candidate.isAlive()
        || candidate.isRemoved()
        || candidate.level() != dragon.level()
        || candidate.isInvulnerable()
        || dragon.isAlliedTo(candidate)
        || !dragon.getNest().closerToCenterThan(candidate.position(), CHASE_RADIUS)) return false;
    if (candidate instanceof Player player) {
      int fame = reputation.score(player.getUUID());
      return dragon.canDefendAgainst(player)
          && fame < DragonAnimal.TOLERATE_ATTACK
          && (fame <= DragonAnimal.ATTACK_ON_SIGHT || dragon.trust(player.getUUID()) < 50);
    }
    if (!(candidate instanceof Mob) || !dragon.canAttack(candidate)) return false;
    if (candidate instanceof HamletResident resident && HamletConflicts.atPeace(resident, dragon))
      return false;
    if (HamletConflicts.livestock(candidate) && dragon.sparesHerd(candidate.blockPosition()))
      return false;
    return !(candidate instanceof DragonAnimal other)
        || (!other.getNest().equals(dragon.getNest())
            && !DragonLife.related(dragon, other)
            && dragon.getGrowthStage() - other.getGrowthStage() >= 2);
  }

  void fedBy(LivingEntity victim) {
    if (!isHunting(victim) || dragon.level().isClientSide) return;
    dragon.setHunger(DragonAnimal.MAX_HUNGER);
    foodTicks = 0;
    healTicks = 0;
    prey = null;
    raided = null;
  }

  /** The request is only live while this hungry intruder is actually chasing the injured dragon. */
  void alertNest(ServerLevel level, DragonAnimal victim) {
    if (!isHunting(victim)
        || dragon.getNest().equals(victim.getNest())
        || !victim.getNest().closerToCenterThan(victim.position(), 24)) return;
    raided = victim;
    if (level.getGameTime() < nextAlarm) return;
    nextAlarm = level.getGameTime() + 1200;
    var notice =
        Component.translatable(
            "nest.dragonous.intruder",
            victim.getNest().toShortString(),
            dragon.getDisplayName(),
            MenuNumbers.displayId(MenuNumbers.fieldId(dragon.getUUID())));
    for (var player : level.players()) {
      if (!player.isSpectator()
          && player.isAlive()
          && player.distanceToSqr(victim) <= 32 * 32
          && !dragon.bonds.rejects(player)
          && !victim.bonds.rejects(player)) player.displayClientMessage(notice, false);
    }
  }

  boolean divert(ServerPlayer player, ItemStack steak) {
    var victim = raided;
    if (victim == null
        || !victim.isAlive()
        || victim.level() != dragon.level()
        || !isHunting(victim)
        || dragon.getTarget() != victim
        || player.isSpectator()
        || !player.isAlive()
        || !player.canReach(dragon, 0)
        || !player.hasLineOfSight(dragon)
        || dragon.bonds.rejects(player)
        || victim.bonds.rejects(player)
        || !victim.getNest().closerToCenterThan(victim.position(), 24)
        || victim.getNest().equals(dragon.getNest())) return false;
    if (!player.getAbilities().instabuild) steak.shrink(1);
    fedBy(victim);
    dragon.setTarget(null);
    dragon.setAggressive(false);
    dragon.getNavigation().stop();
    dragon.playSound(SoundEvents.GENERIC_EAT, 1, 1);
    victim.bonds.defended(player.getUUID());
    DragonReputation.get(player.server).adjust(player.getUUID(), 5);
    DragonProgress.award(player, "defense");
    player.displayClientMessage(
        Component.translatable("nest.dragonous.defended", victim.getDisplayName()), false);
    return true;
  }

  void save(CompoundTag tag) {
    tag.putInt("Hunger", dragon.getHunger());
    tag.putInt("FoodTicks", foodTicks);
    tag.putInt("NaturalHealTicks", healTicks);
  }

  void load(CompoundTag tag) {
    raided = null;
    if (tag.contains("Hunger", Tag.TAG_ANY_NUMERIC)) dragon.setHunger(tag.getInt("Hunger"));
    foodTicks = Mth.clamp(tag.getInt("FoodTicks"), 0, TICKS_PER_FOOD - 1);
    healTicks = Mth.clamp(tag.getInt("NaturalHealTicks"), 0, TICKS_PER_HEAL - 1);
  }
}
