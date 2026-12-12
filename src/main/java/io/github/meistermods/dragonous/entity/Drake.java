package io.github.meistermods.dragonous.entity;

import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.ForgeEventFactory;

final class Drake extends DragonAnimal {
  private static final ItemStack[] WOODEN_TOOLS = {
    new ItemStack(Items.WOODEN_PICKAXE),
    new ItemStack(Items.WOODEN_AXE),
    new ItemStack(Items.WOODEN_SHOVEL),
    new ItemStack(Items.WOODEN_HOE)
  };
  private static final double NON_PICKAXE_MAX_CHANCE = 0.85;
  private static final double REACH = 6;
  private static final double CONTACT = 0.06;
  private static final double SHORT_DETOUR = 6;

  Drake(EntityType<? extends DragonAnimal> type, Level level) {
    super(type, level, DragonSpecies.DRAKE);
  }

  @Override
  protected void registerGoals() {
    super.registerGoals();
    goalSelector.addGoal(0, new ChargeGoal());
  }

  @Nullable
  static ItemStack harvestTool(BlockState state) {
    ItemStack best = state.requiresCorrectToolForDrops() ? null : ItemStack.EMPTY;
    for (var tool : WOODEN_TOOLS) {
      if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) continue;
      if (best == null || tool.getDestroySpeed(state) > best.getDestroySpeed(state)) best = tool;
    }
    return best;
  }

  // An unenchanted wooden tool (or bare hand) on dry ground, using vanilla harvest rules.
  static double breakChance(BlockState state, Level level, BlockPos pos) {
    return breakChance(state, level, pos, harvestTool(state));
  }

  static double breakChance(BlockState state, Level level, BlockPos pos, @Nullable ItemStack tool) {
    float hardness = state.getDestroySpeed(level, pos);
    if (hardness < 0 || tool == null) return 0;
    double ticks = Math.ceil(hardness * 30 / tool.getDestroySpeed(state));
    double cap = tool.is(Items.WOODEN_PICKAXE) ? 1 : NON_PICKAXE_MAX_CHANCE;
    return Math.min(cap, 10.0 / Math.max(1, ticks));
  }

  private record Obstacle(BlockPos pos, double distance, Direction.Axis normal) {}

  VoxelShape impactShape(BlockState state, BlockPos pos) {
    return state.getCollisionShape(level(), pos, CollisionContext.of(this));
  }

  // The last slab entered by the swept body is the wall face, including on diagonal approaches.
  private static Direction.Axis hitNormal(AABB bounds, Vec3 start, Vec3 direction) {
    double x =
        direction.x == 0
            ? Double.NEGATIVE_INFINITY
            : ((direction.x > 0 ? bounds.minX : bounds.maxX) - start.x) / direction.x;
    double z =
        direction.z == 0
            ? Double.NEGATIVE_INFINITY
            : ((direction.z > 0 ? bounds.minZ : bounds.maxZ) - start.z) / direction.z;
    return x > z ? Direction.Axis.X : Direction.Axis.Z;
  }

  private DrakeImpactFace impactFace(Obstacle hit, Vec3 direction) {
    Vec3 center = position().add(direction.scale(hit.distance()));
    int bottom = Math.min(blockPosition().getY(), hit.pos().getY());
    if (hit.normal() == Direction.Axis.X) {
      return new DrakeImpactFace(
          new BlockPos(hit.pos().getX(), bottom, Mth.floor(center.z)), Direction.SOUTH);
    }
    return new DrakeImpactFace(
        new BlockPos(Mth.floor(center.x), bottom, hit.pos().getZ()), Direction.EAST);
  }

  /** Sweep the animal's actual body, including its shoulders, towards its current target. */
  @Nullable
  private Obstacle obstacle(Vec3 direction, double distance) {
    AABB body = getBoundingBox().deflate(0.0001);
    Vec3 travel = direction.scale(distance);
    AABB path = body.expandTowards(travel);
    Vec3 start = body.getCenter();
    Vec3 end = start.add(travel);
    double nearest = Double.POSITIVE_INFINITY;
    Obstacle first = null;
    for (var pos :
        BlockPos.betweenClosed(
            Mth.floor(path.minX),
            Mth.floor(path.minY) - 1,
            Mth.floor(path.minZ),
            Mth.floor(path.maxX),
            Mth.floor(path.maxY),
            Mth.floor(path.maxZ))) {
      if (!level().isLoaded(pos)) return null;
      var shape = impactShape(level().getBlockState(pos), pos);
      for (var part : shape.toAabbs()) {
        var bounds =
            part.move(pos).inflate(body.getXsize() / 2, body.getYsize() / 2, body.getZsize() / 2);
        var contact = bounds.contains(start) ? start : bounds.clip(start, end).orElse(null);
        if (contact == null) continue;
        double squared = start.distanceToSqr(contact);
        if (squared < nearest) {
          first =
              new Obstacle(
                  pos.immutable(), Math.sqrt(squared), hitNormal(bounds, start, direction));
          nearest = squared;
        }
      }
    }
    return first;
  }

  private class ChargeGoal extends Goal {
    private int retryAfter;
    private int phaseTicks;
    private Vec3 direction = Vec3.ZERO;
    @Nullable private Vec3 retreatStart;
    @Nullable private DrakeImpactFace face;
    @Nullable private LivingEntity quarry;

    ChargeGoal() {
      setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
      quarry = getTarget();
      if (tickCount < retryAfter
          || quarry == null
          || !onGround()
          || !isAlive()
          || !ForgeEventFactory.getMobGriefingEvent(level(), Drake.this)) return false;
      Vec3 toward = quarry.position().subtract(position()).multiply(1, 0, 1);
      if (toward.lengthSqr() < 0.25) return false;
      direction = toward.normalize();
      var hit = obstacle(direction, Math.min(REACH, toward.length()));
      if (hit == null || !canCharge(hit.pos())) return false;
      if (canWalkPast(hit, quarry)) {
        // Let the melee goal walk its route before considering another charge.
        retryAfter = tickCount + 20;
        return false;
      }
      face = impactFace(hit, direction);
      retreatStart = hit.distance() <= CONTACT ? position() : null;
      return true;
    }

    private boolean canWalkPast(Obstacle hit, LivingEntity target) {
      // A path preview updates the navigator's cached target even when the mob is still
      // following its old route. Never use that route to measure the detour to this quarry.
      var navigation = getNavigation();
      var active = navigation.getPath();
      if (active != null
          && !active.isDone()
          && !target.blockPosition().equals(active.getTarget())) {
        navigation.stop();
      }
      var path = navigation.createPath(target, 0);
      if (path == null || path.isDone()) return false;
      Vec3 start = position();
      Vec3 cursor = start;
      double walked = 0;
      for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
        Vec3 next = path.getEntityPosAtNode(Drake.this, i);
        walked += cursor.distanceTo(next);
        cursor = next;
      }
      if (!path.canReach()) {
        // A second barrier may make the full route unreachable. A path beyond this face still
        // gives the melee goal a way around the first obstacle.
        var axis = hit.normal();
        double toward = target.position().get(axis) - start.get(axis);
        double faceCenter = Vec3.atCenterOf(hit.pos()).get(axis);
        if ((cursor.get(axis) - faceCenter) * Math.signum(toward) < 0.5 + getBbWidth() / 2)
          return false;
      }
      return walked + cursor.distanceTo(target.position())
          <= start.distanceTo(target.position()) + SHORT_DETOUR;
    }

    private boolean canCharge(BlockPos pos) {
      var state = level().getBlockState(pos);
      return level().getWorldBorder().isWithinBounds(pos)
          && state.canEntityDestroy(level(), pos, Drake.this)
          && breakChance(state, level(), pos) > 0;
    }

    @Override
    public boolean canContinueToUse() {
      return face != null
          && quarry != null
          && quarry.isAlive()
          && getTarget() == quarry
          && !isInWater()
          && phaseTicks < 30
          && ForgeEventFactory.getMobGriefingEvent(level(), Drake.this);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
      return true;
    }

    @Override
    public void start() {
      getNavigation().stop();
      phaseTicks = 0;
    }

    @Override
    public void tick() {
      // GoalSelector also ticks running goals between its full selection passes.
      if (!canContinueToUse()) return;
      phaseTicks++;
      getLookControl().setLookAt(quarry, 45, 30);
      Vec3 toward = quarry.position().subtract(position()).multiply(1, 0, 1);
      Vec3 forward = toward.normalize();
      Obstacle next = obstacle(forward, Math.min(REACH, toward.length()));
      if (next == null || !face.contains(next.pos()) || !canCharge(next.pos())) {
        face = null;
        return;
      }
      if (phaseTicks % 15 == 0 && canWalkPast(next, quarry)) {
        face = null;
        return;
      }
      if (retreatStart != null) {
        if (retreatStart.subtract(position()).dot(direction) < 1.7) {
          moveHorizontally(direction.scale(-0.24));
          return;
        }
        retreatStart = null;
        phaseTicks = 0;
      }
      direction = forward;
      if (next.distance() > CONTACT) {
        moveHorizontally(direction.scale(0.42));
        return;
      }
      ServerLevel server = (ServerLevel) level();
      BlockPos pos = next.pos();
      BlockState state = server.getBlockState(pos);
      server.sendParticles(
          new BlockParticleOption(ParticleTypes.BLOCK, state),
          getX() + direction.x * getBbWidth() / 2,
          getY(0.5),
          getZ() + direction.z * getBbWidth() / 2,
          8,
          0.16,
          0.12,
          0.16,
          0.03);
      var sound = state.getSoundType(server, pos, Drake.this);
      server.playSound(null, pos, sound.getHitSound(), SoundSource.BLOCKS, 1, 0.8F);
      switch (face.strike(server, Drake.this, pos)) {
        case BROKEN -> face = null;
        case BLOCKED -> {
          face = null;
          retryAfter = tickCount + 80;
        }
        case RESISTED -> {
          retreatStart = position();
          phaseTicks = 0;
          moveHorizontally(direction.scale(-0.24));
        }
      }
    }

    private void moveHorizontally(Vec3 movement) {
      setDeltaMovement(movement.x, getDeltaMovement().y, movement.z);
    }

    @Override
    public void stop() {
      moveHorizontally(Vec3.ZERO);
      face = null;
      quarry = null;
      retryAfter = Math.max(retryAfter, tickCount + 12);
    }
  }
}
