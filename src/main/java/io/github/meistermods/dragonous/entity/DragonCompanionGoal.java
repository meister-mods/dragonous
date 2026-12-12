package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.nest.NestEggs;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import java.util.EnumSet;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.phys.Vec3;

/** Saves one player's order and waiting place. Combat targets are transient. */
final class DragonCompanionGoal extends Goal {
  private final DragonAnimal dragon;
  @Nullable private UUID leaderId;
  private DragonOrder order = DragonOrder.GUARD;
  @Nullable private BlockPos post;
  @Nullable private ServerPlayer leader;
  @Nullable private LivingEntity opponent;
  private int lastAttack;
  private int lastInjury;
  private int nextPath;
  @Nullable private Vec3 flightDestination;

  DragonCompanionGoal(DragonAnimal dragon) {
    this.dragon = dragon;
    setFlags(EnumSet.of(Flag.MOVE));
  }

  boolean assigned() {
    return leaderId != null;
  }

  boolean follows(UUID id) {
    return id.equals(leaderId);
  }

  boolean travelling() {
    return order == DragonOrder.FOLLOW || order == DragonOrder.GUARD;
  }

  boolean active() {
    return leader != null
        || assigned() && (order == DragonOrder.STAY || order == DragonOrder.RETURN);
  }

  BlockPos destination() {
    if (order == DragonOrder.STAY && post != null) return post;
    if (order == DragonOrder.RETURN || leader == null) return dragon.getNest();
    return leader.blockPosition();
  }

  void command(ServerPlayer player, DragonOrder next) {
    suspend();
    order = next;
    post = next == DragonOrder.STAY ? dragon.blockPosition() : null;
    leaderId = player.getUUID();
    join(player);
  }

  private void join(ServerPlayer player) {
    leader = player;
    lastAttack = player.getLastHurtMobTimestamp();
    lastInjury = player.getLastHurtByMobTimestamp();
    nextPath = 0;
  }

  private void suspend() {
    if (active()) {
      if (dragon.getTarget() == opponent) dragon.setTarget(null);
      dragon.getNavigation().stop();
    }
    leader = null;
    opponent = null;
    flightDestination = null;
  }

  void dismiss() {
    suspend();
    leaderId = null;
    post = null;
  }

  void update(ServerLevel level) {
    if (leaderId == null) return;
    if (!(level.getEntity(leaderId) instanceof ServerPlayer player)) {
      if (leader != null) suspend();
      if (!dragon.bonds.fitForOrders() || NestEggs.findThief(level, dragon) != null) dismiss();
      return;
    }
    if (!player.isAlive()
        || player.isSpectator()
        || !dragon.bonds.canKeepFollowing(player)
        || NestEggs.findThief(level, dragon) != null) {
      dismiss();
      player.displayClientMessage(Component.translatable("bond.dragonous.follow_end"), true);
      return;
    }
    if (leader != player) join(player);
    if (order != DragonOrder.GUARD) {
      dragon.setTarget(null);
      return;
    }
    LivingEntity next = null;
    if (lastInjury != player.getLastHurtByMobTimestamp()) {
      lastInjury = player.getLastHurtByMobTimestamp();
      next = player.getLastHurtByMob();
    }
    if (lastAttack != player.getLastHurtMobTimestamp()) {
      lastAttack = player.getLastHurtMobTimestamp();
      if (!canAssist(player, next)) next = player.getLastHurtMob();
    }
    if (canAssist(player, next)) opponent = next;
    else if (!canAssist(player, opponent)) opponent = null;
    if (dragon.getTarget() != opponent) {
      dragon.setTarget(opponent);
      dragon.getNavigation().stop();
    }
  }

  private boolean canAssist(ServerPlayer player, @Nullable LivingEntity target) {
    if (target == null
        || target == dragon
        || target == player
        || !target.isAlive()
        || target.isRemoved()
        || target.isInvulnerable()
        || target.level() != dragon.level()
        || !dragon.canAttack(target)
        || player.distanceToSqr(target) > 24 * 24
        || dragon.distanceToSqr(player) > 32 * 32
        || player.isAlliedTo(target)
        || target.isAlliedTo(player)
        || dragon.isAlliedTo(target)) return false;
    if (target instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID()))
      return false;
    if (target instanceof DragonAnimal other
        && (dragon.getNest().equals(other.getNest()) || other.companion.follows(player.getUUID())))
      return false;
    if (target instanceof ServerPlayer other)
      return dragon.canDefendAgainst(other)
          && player.canHarmPlayer(other)
          && DragonReputation.get(player.server).score(other.getUUID())
              < DragonAnimal.TOLERATE_ATTACK;
    return true;
  }

  @Override
  public boolean canUse() {
    return active() && dragon.getTarget() == null;
  }

  @Override
  public void start() {
    nextPath = 0;
    flightDestination = null;
  }

  @Override
  public boolean requiresUpdateEveryTick() {
    return true;
  }

  @Override
  public void tick() {
    if (!active()) return;
    boolean traveling = order == DragonOrder.FOLLOW || order == DragonOrder.GUARD;
    Vec3 goal = traveling ? leader.position() : Vec3.atBottomCenterOf(destination());
    if (dragon.position().distanceToSqr(goal) <= (traveling ? 9 : 2.25)) {
      dragon.getNavigation().stop();
      flightDestination = null;
      if (order == DragonOrder.RETURN) dismiss();
      return;
    }
    if (dragon.tickCount >= nextPath) {
      nextPath = dragon.tickCount + 10;
      planRoute(goal, traveling);
    }
    if (flightDestination != null && dragon.getNavigation() instanceof FlyingPathNavigation) {
      dragon
          .getMoveControl()
          .setWantedPosition(flightDestination.x, flightDestination.y, flightDestination.z, 1.25);
    }
  }

  private void planRoute(Vec3 goal, boolean traveling) {
    flightDestination = null;
    if (dragon instanceof WingedDragon winged) winged.takeOffToFollow(goal);
    var navigation = dragon.getNavigation();
    boolean flying = navigation instanceof FlyingPathNavigation;
    Vec3 destination = goal.add(0, traveling && flying ? 2 : 0, 0);
    var delta = destination.subtract(dragon.position());
    if (delta.lengthSqr() > 16 * 16) delta = delta.normalize().scale(16);
    destination = dragon.position().add(delta);
    var corridor = dragon.getBoundingBox().expandTowards(delta);
    if (!dragon
        .level()
        .hasChunksAt(
            BlockPos.containing(corridor.minX, corridor.minY, corridor.minZ),
            BlockPos.containing(corridor.maxX, corridor.maxY, corridor.maxZ))) return;
    if (flying && !dragon.level().getBlockCollisions(dragon, corridor).iterator().hasNext()) {
      navigation.stop();
      flightDestination = destination;
    } else {
      navigation.moveTo(destination.x, destination.y, destination.z, 1.25);
    }
  }

  @Override
  public void stop() {
    dragon.getNavigation().stop();
  }

  void save(CompoundTag tag) {
    if (leaderId == null) return;
    tag.putUUID("CompanionPlayer", leaderId);
    tag.putString("CompanionOrder", order.id());
    if (order == DragonOrder.STAY || order == DragonOrder.RETURN)
      tag.putString("CompanionDimension", dragon.level().dimension().location().toString());
    if (post != null) tag.putLong("CompanionPost", post.asLong());
  }

  void load(CompoundTag tag) {
    suspend();
    leaderId = tag.hasUUID("CompanionPlayer") ? tag.getUUID("CompanionPlayer") : null;
    order = DragonOrder.read(tag.getString("CompanionOrder"), DragonOrder.GUARD);
    if (tag.contains("CompanionDimension", Tag.TAG_STRING)
        && !dragon
            .level()
            .dimension()
            .location()
            .toString()
            .equals(tag.getString("CompanionDimension"))) {
      dismiss();
      return;
    }
    post =
        tag.contains("CompanionPost", net.minecraft.nbt.Tag.TAG_LONG)
            ? BlockPos.of(tag.getLong("CompanionPost"))
            : null;
  }
}
