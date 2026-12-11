package io.github.meistermods.dragonous.entity;

import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.Vec3;

/** Walks and fights on the ground, with flying navigation for patrols and elevated prey. */
final class WingedDragon extends DragonAnimal {
  private static final EntityDataAccessor<Boolean> IN_FLIGHT =
      SynchedEntityData.defineId(WingedDragon.class, EntityDataSerializers.BOOLEAN);
  private final PathNavigation groundNavigation;
  private final MoveControl groundControl;
  private final FlyingPathNavigation airNavigation;
  private final FlyingMoveControl airControl;
  private int groundedTicks;
  private int flightTicks;
  private float previousWingPose;
  private float wingPose;
  private float groundWaterCost;

  WingedDragon(EntityType<? extends DragonAnimal> type, Level level, DragonSpecies species) {
    super(type, level, species);
    groundNavigation = navigation;
    groundControl = moveControl;
    airNavigation = new FlyingPathNavigation(this, level);
    airControl = new FlyingMoveControl(this, 18, true);
    groundedTicks = nextPatrolDelay();
    goalSelector.addGoal(2, new PatrolFlightGoal());
  }

  @Override
  protected void defineSynchedData() {
    super.defineSynchedData();
    entityData.define(IN_FLIGHT, false);
  }

  private int nextPatrolDelay() {
    return 240 + random.nextInt(241);
  }

  boolean inFlight() {
    return entityData.get(IN_FLIGHT);
  }

  @Override
  boolean flyingWithRider() {
    return inFlight();
  }

  private void changeFlight(boolean flying) {
    if (inFlight() == flying) return;
    navigation.stop();
    navigation = flying ? airNavigation : groundNavigation;
    moveControl = flying ? airControl : groundControl;
    if (flying) groundWaterCost = getPathfindingMalus(BlockPathTypes.WATER);
    setPathfindingMalus(BlockPathTypes.WATER, flying ? -1 : groundWaterCost);
    entityData.set(IN_FLIGHT, flying);
    setNoGravity(flying);
    fallDistance = 0;
    flightTicks = 0;
    if (!flying) {
      groundedTicks = nextPatrolDelay();
      setXRot(0);
    }
  }

  @Override
  public void aiStep() {
    if (level() instanceof ServerLevel && isAlive() && !isNoAi()) {
      if (inFlight()) {
        fallDistance = 0;
        if (++flightTicks > 10 && (onGround() || isInWaterOrBubble() || isPassenger())) {
          changeFlight(false);
        }
      } else if (onGround()) {
        if (groundedTicks > 0) groundedTicks--;
        var target = getTarget();
        if (getControllingPassenger() instanceof Player rider) {
          if (rider.zza > 0 && rider.getXRot() < -20 && canLaunch()) launch();
        } else if (target != null
            && target.getY() > getY() + 2.5
            && target.isAlive()
            && canLaunch()) {
          launch();
          navigation.moveTo(target, 1.2);
        }
      }
    }
    super.aiStep();
    previousWingPose = wingPose;
    wingPose = Mth.approach(wingPose, inFlight() ? 1 : 0, 0.1F);
  }

  private boolean canLaunch() {
    return onGround()
        && !isLeashed()
        && !isPassenger()
        && !isInWaterOrBubble()
        && !isInLava()
        && level().noCollision(this, getBoundingBox().expandTowards(0, 1.25, 0));
  }

  private void launch() {
    changeFlight(true);
    setDeltaMovement(getDeltaMovement().add(0, 0.27, 0));
  }

  void takeOffToFollow(Vec3 destination) {
    if (!inFlight()
        && (destination.y > getY() + 2.5 || position().distanceToSqr(destination) > 12 * 12)
        && canLaunch()) launch();
  }

  @Override
  public float flightBlend(float partialTick) {
    return Mth.lerp(partialTick, previousWingPose, wingPose);
  }

  @Override
  protected float getFlyingSpeed() {
    return inFlight() ? 0.055F : super.getFlyingSpeed();
  }

  @Override
  public void travel(Vec3 input) {
    super.travel(input);
    if (inFlight() && isEffectiveAi()) {
      setDeltaMovement(getDeltaMovement().multiply(1, 0.8, 1));
    }
  }

  @Override
  public void addAdditionalSaveData(CompoundTag tag) {
    super.addAdditionalSaveData(tag);
    tag.putBoolean("InFlight", inFlight());
    tag.putInt("FlightTicks", flightTicks);
    tag.putInt("GroundedTicks", groundedTicks);
  }

  @Override
  public void readAdditionalSaveData(CompoundTag tag) {
    super.readAdditionalSaveData(tag);
    changeFlight(tag.getBoolean("InFlight"));
    flightTicks = Mth.clamp(tag.getInt("FlightTicks"), 0, 200);
    if (tag.contains("GroundedTicks"))
      groundedTicks = Mth.clamp(tag.getInt("GroundedTicks"), 0, 480);
  }

  private boolean hasClearance(BlockPos feet) {
    var bounds = getDimensions(getPose()).makeBoundingBox(Vec3.atBottomCenterOf(feet));
    if (!level()
        .hasChunksAt(
            BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
            BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) return false;
    return level().getWorldBorder().isWithinBounds(bounds)
        && level().noCollision(this, bounds)
        && !level().containsAnyLiquid(bounds);
  }

  @Nullable
  private BlockPos findPerch(int x, int z) {
    var cursor = new BlockPos.MutableBlockPos(x, blockPosition().getY() + 2, z);
    if (!level().isLoaded(cursor)) return null;
    int surface = level().getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    cursor.setY(Math.min(cursor.getY(), surface));
    int bottom = Math.max(level().getMinBuildHeight(), cursor.getY() - 32);
    for (; cursor.getY() >= bottom; cursor.move(Direction.DOWN)) {
      var floor = level().getBlockState(cursor);
      if (!floor.isFaceSturdy(level(), cursor, Direction.UP)) continue;
      var feet = cursor.above();
      if (floor.getFluidState().isEmpty()
          && !getType().isBlockDangerous(floor)
          && hasClearance(feet)) return feet;
      return null;
    }
    return null;
  }

  private class PatrolFlightGoal extends Goal {
    @Nullable private BlockPos destination;
    private boolean landing;
    private int repathTicks;

    PatrolFlightGoal() {
      setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
      return !isVehicle()
          && !isAccompanying()
          && getTarget() == null
          && (inFlight() || (groundedTicks == 0 && canLaunch()));
    }

    @Override
    public boolean canContinueToUse() {
      return !isVehicle() && !isAccompanying() && getTarget() == null && inFlight();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
      return true;
    }

    @Override
    public void start() {
      landing = inFlight() && flightTicks >= 100;
      if (!inFlight()) launch();
      destination = null;
      repathTicks = 0;
    }

    @Override
    public void tick() {
      if (!landing && (flightTicks >= 140 || isLeashed())) {
        landing = true;
        destination = null;
        repathTicks = 0;
      }
      if (destination != null) {
        Vec3 center = Vec3.atBottomCenterOf(destination);
        if (landing && descendOntoPerch(center)) return;
        if (position().distanceToSqr(center) < 1.3) {
          destination = null;
          repathTicks = 0;
        }
      }
      if (--repathTicks > 0) return;
      repathTicks = 20;
      if (destination != null && !navigation.isDone()) return;
      destination = nextDestination();
      if (destination != null) {
        Vec3 center = Vec3.atBottomCenterOf(destination);
        navigation.moveTo(center.x, center.y, center.z, 1);
      }
    }

    private boolean descendOntoPerch(Vec3 center) {
      double drop = getY() - center.y;
      if (drop < -0.05 || drop > 12 || position().subtract(center).horizontalDistanceSqr() > 0.8)
        return false;
      var floor = BlockPos.containing(center).below();
      var column = getBoundingBox().expandTowards(0, -Math.max(0, drop), 0).deflate(0.001);
      if (!level().getBlockState(floor).isFaceSturdy(level(), floor, Direction.UP)
          || !level().noCollision(WingedDragon.this, column)
          || level().containsAnyLiquid(column)) return false;
      navigation.stop();
      var motion = getDeltaMovement();
      setDeltaMovement(motion.x * 0.35, -Mth.clamp(drop + 0.04, 0.05, 0.18), motion.z * 0.35);
      return true;
    }

    @Nullable
    private BlockPos nextDestination() {
      for (int i = 0; i < 7; i++) {
        int radius = landing ? 4 : 9;
        int x =
            blockPosition().getX()
                + (landing && i == 0 ? 0 : random.nextIntBetweenInclusive(-radius, radius));
        int z =
            blockPosition().getZ()
                + (landing && i == 0 ? 0 : random.nextIntBetweenInclusive(-radius, radius));
        var perch = findPerch(x, z);
        if (perch == null) continue;
        BlockPos next = landing ? perch : perch.above(4 + random.nextInt(4));
        if (isWithinRestriction(next) && hasClearance(next)) return next;
      }
      return null;
    }

    @Override
    public void stop() {
      destination = null;
      navigation.stop();
    }
  }
}
