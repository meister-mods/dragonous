package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.village.HamletConflicts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public enum DragonBreath {
  FIRE(ParticleTypes.FLAME, SoundEvents.BLAZE_SHOOT),
  ICE(ParticleTypes.SNOWFLAKE, SoundEvents.GLASS_BREAK),
  POISON(
      new DustParticleOptions(new Vector3f(0.40F, 0.72F, 0.15F), 1.1F),
      SoundEvents.BREWING_STAND_BREW),
  CURSE(ParticleTypes.DRAGON_BREATH, SoundEvents.EVOKER_CAST_SPELL);

  static final double RANGE = 12;
  private static final DragonBreath[] ELEMENTS = values();
  final ParticleOptions particle;
  private final SoundEvent sound;

  DragonBreath(ParticleOptions particle, SoundEvent sound) {
    this.particle = particle;
    this.sound = sound;
  }

  /** The saved nest determines the element for the whole family, including after a world reload. */
  public static DragonBreath forNest(ServerLevel level, BlockPos nest) {
    long seed =
        level.getSeed()
            ^ (0x9E3779B97F4A7C15L * level.dimension().location().toString().hashCode());
    var family = RandomSource.create(seed).forkPositional().at(nest);
    return ELEMENTS[family.nextInt(ELEMENTS.length)];
  }

  static boolean canReach(DragonAnimal dragon, LivingEntity target) {
    if (dragon.getTarget() != target
        || !target.isAlive()
        || target.level() != dragon.level()
        || (target instanceof DragonAnimal && !dragon.isHunting(target))
        || (target instanceof HamletResident resident && HamletConflicts.atPeace(resident, dragon))
        || dragon.isAlliedTo(target)
        || !dragon.canAttack(target)
        || target.isInvulnerable()
        || target.isSpectator()) return false;
    Vec3 from = dragon.getEyePosition();
    Vec3 to = target.getBoundingBox().getCenter();
    return from.distanceToSqr(to) <= RANGE * RANGE
        && dragon
                .level()
                .clip(
                    new ClipContext(
                        from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, dragon))
                .getType()
            == HitResult.Type.MISS;
  }

  void release(ServerLevel level, DragonAnimal dragon, LivingEntity target) {
    if (dragon.getSpecies() != DragonSpecies.DRAGON || !canReach(dragon, target)) return;
    Vec3 from = dragon.getEyePosition();
    Vec3 to = target.getBoundingBox().getCenter();
    int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) / 0.65));
    for (int i = 1; i <= steps; i++) {
      double progress = (double) i / steps;
      Vec3 point = from.lerp(to, progress);
      double width = 0.04 + 0.12 * progress;
      level.sendParticles(particle, point.x, point.y, point.z, 3, width, width, width, 0.012);
    }
    dragon.playSound(sound, 0.85F, 0.9F + dragon.getRandom().nextFloat() * 0.15F);

    if (!target.hurt(
            dragon.damageSources().indirectMagic(dragon, dragon), (float) dragon.getMagicDamage())
        || !target.isAlive()) return;
    afflict(dragon, target);
  }

  public ParticleOptions particle() {
    return particle;
  }

  public SoundEvent sound() {
    return sound;
  }

  public void afflict(LivingEntity caster, LivingEntity target) {
    switch (this) {
      case FIRE -> {
        if (!target.fireImmune()) target.setSecondsOnFire(3);
      }
      case ICE -> {
        if (target.canFreeze()) {
          target.setTicksFrozen(
              Math.max(target.getTicksFrozen(), target.getTicksRequiredToFreeze() + 60));
          target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60), caster);
        }
      }
      case POISON -> target.addEffect(new MobEffectInstance(MobEffects.POISON, 60), caster);
      case CURSE -> {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60), caster);
        target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60), caster);
      }
    }
  }
}
