package io.github.meistermods.dragonous.entity;

import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/** A brief, interruptible ranged attack. Melee resumes when the stream has been released. */
final class DragonBreathGoal extends Goal {
  private static final int WINDUP = 12;
  private final DragonAnimal dragon;
  @Nullable private LivingEntity target;
  private DragonBreath element;
  private int windup;

  DragonBreathGoal(DragonAnimal dragon) {
    this.dragon = dragon;
    setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
  }

  @Override
  public boolean canUse() {
    var enemy = dragon.getTarget();
    return dragon.level().getGameTime() >= dragon.nextBreath
        && !dragon.isVehicle()
        && enemy != null
        && dragon.distanceToSqr(enemy) >= 9
        && DragonBreath.canReach(dragon, enemy);
  }

  @Override
  public void start() {
    target = dragon.getTarget();
    windup = WINDUP;
    dragon.nextBreath = dragon.level().getGameTime() + WINDUP + DragonBreath.COOLDOWN;
    element = DragonBreath.forNest((ServerLevel) dragon.level(), dragon.getNest());
    dragon.getNavigation().stop();
  }

  @Override
  public boolean canContinueToUse() {
    return windup > 0
        && !dragon.isVehicle()
        && target != null
        && DragonBreath.canReach(dragon, target);
  }

  @Override
  public boolean requiresUpdateEveryTick() {
    return true;
  }

  @Override
  public void tick() {
    if (target == null || windup <= 0) return;
    dragon.getLookControl().setLookAt(target, 40, 40);
    ServerLevel level = (ServerLevel) dragon.level();
    if (--windup == 0) {
      element.release(level, dragon, target);
    } else if (windup % 3 == 0) {
      var mouth = dragon.getEyePosition();
      level.sendParticles(element.particle, mouth.x, mouth.y, mouth.z, 4, 0.12, 0.09, 0.12, 0.005);
    }
  }

  @Override
  public void stop() {
    target = null;
  }
}
