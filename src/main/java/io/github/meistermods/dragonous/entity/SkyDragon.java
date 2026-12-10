package io.github.meistermods.dragonous.entity;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class SkyDragon extends DragonAnimal {
  SkyDragon(EntityType<? extends DragonAnimal> type, Level level) {
    super(type, level, DragonSpecies.SKY_DRAGON);
    moveControl = new FlyingMoveControl(this, 12, true);
  }

  @Override
  public boolean isNoGravity() {
    return true;
  }

  @Override
  protected RandomStrollGoal createWanderGoal() {
    return new WaterAvoidingRandomFlyingGoal(this, 1.0);
  }

  @Override
  protected float getFlyingSpeed() {
    // Give a pursuing dragon enough air acceleration to recover from knockback.
    return isAggressive() ? 0.06F : super.getFlyingSpeed();
  }

  @Override
  protected PathNavigation createNavigation(Level level) {
    var navigation = new FlyingPathNavigation(this, level);
    navigation.setCanFloat(true);
    return navigation;
  }

  @Override
  public void travel(Vec3 input) {
    super.travel(input);
    if (isEffectiveAi() && !isInWaterOrBubble() && !isInLava()) {
      // Bleed off vertical momentum when the flight controller reaches its target.
      setDeltaMovement(getDeltaMovement().multiply(1.0, 0.8, 1.0));
    }
  }

  @Override
  public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
    return false;
  }
}
