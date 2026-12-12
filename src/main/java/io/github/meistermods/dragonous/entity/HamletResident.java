package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.village.HamletConflicts;
import io.github.meistermods.dragonous.village.HamletOccupation;
import io.github.meistermods.dragonous.village.ResidentRelations;
import io.github.meistermods.dragonous.village.TownWorks;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class HamletResident extends Villager {
  private static final EntityDataAccessor<Boolean> HUNTER =
      SynchedEntityData.defineId(HamletResident.class, EntityDataSerializers.BOOLEAN);
  private static final int SIGHT_RANGE = 20;
  private static final int HOSTILE_REPUTATION = -100;
  private static final int DRAW_TICKS = 18;
  private static final double BOW_DAMAGE = 0.65;
  @Nullable private BlockPos shelter;
  @Nullable private BlockPos hamlet;
  private String household = "";
  @Nullable private UUID firstParent;
  @Nullable private UUID secondParent;
  private long nextRescue;
  @Nullable private BlockPos patrolTarget;
  private long patrolEnd;
  @Nullable private LivingEntity threat;
  private boolean occupationChanged;
  private int lastSighting;
  private int nextPathTick;
  private int nextShot;
  private int nextMeleeHit;

  public HamletResident(EntityType<? extends HamletResident> type, Level level) {
    super(type, level);
  }

  @Override
  protected void defineSynchedData() {
    super.defineSynchedData();
    entityData.define(HUNTER, false);
  }

  @Override
  protected void registerGoals() {
    super.registerGoals();
    goalSelector.addGoal(0, new OpenDoorGoal(this, true));
  }

  public boolean isHunter() {
    return entityData.get(HUNTER);
  }

  public HamletOccupation occupation() {
    if (isHunter()) return HamletOccupation.HUNTER;
    return HamletOccupation.forCivilian(getVillagerData().getProfession(), getUUID());
  }

  public void setOccupation(HamletOccupation occupation) {
    equipHunter(occupation == HamletOccupation.HUNTER);
    // The initial villager brain was built for an unemployed villager. A template can
    // assign its final trade on a world generation worker, before the first server tick.
    occupationChanged |= getVillagerData().getProfession() != occupation.trades;
    setVillagerData(getVillagerData().setProfession(occupation.trades));
    // Trained villagers keep their trade when they temporarily lose their job site.
    setVillagerXp(Math.max(1, getVillagerXp()));
  }

  @Override
  protected void updateTrades() {
    super.updateTrades();
    if (getVillagerData().getLevel() == 1) getOffers().add(occupation().supplyTrade());
  }

  public boolean canGiveWork(Player player) {
    return canDiscussIncident(player) && threat == null;
  }

  public void setHunter(boolean hunter) {
    if (hunter != isHunter()) {
      setOccupation(hunter ? HamletOccupation.HUNTER : HamletOccupation.civilian(getUUID()));
    }
  }

  private void equipHunter(boolean hunter) {
    entityData.set(HUNTER, hunter);
    if (hunter && !getMainHandItem().is(Items.BOW)) {
      setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
      setDropChance(EquipmentSlot.MAINHAND, 0);
    } else if (!hunter && getMainHandItem().is(Items.BOW)) {
      setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }
  }

  /** A walkable point inside the house. The bed POI is managed by the vanilla villager brain. */
  public void setHome(BlockPos inside) {
    shelter = inside.immutable();
  }

  @Nullable
  public BlockPos hamlet() {
    return hamlet;
  }

  public void setHamlet(BlockPos center) {
    hamlet = center.immutable();
  }

  public void setHousehold(String entrance) {
    household = entrance;
  }

  private boolean hasParent(@Nullable UUID id) {
    return id != null && (id.equals(firstParent) || id.equals(secondParent));
  }

  /** A generated household, a direct parent/child, or two residents with a common parent. */
  public boolean isFamilyOf(HamletResident other) {
    if (this == other || hamlet == null || !hamlet.equals(other.hamlet) || level() != other.level())
      return false;
    return (!household.isEmpty() && household.equals(other.household))
        || hasParent(other.getUUID())
        || other.hasParent(getUUID())
        || hasParent(other.firstParent)
        || hasParent(other.secondParent);
  }

  public boolean needsAid() {
    return aidAvailable() && getHealth() <= getMaxHealth() / 2;
  }

  public boolean aidAvailable() {
    return isHunter() && !isBaby() && isAlive() && level().getGameTime() >= nextRescue;
  }

  public void rescued() {
    nextRescue = level().getGameTime() + 24000;
  }

  public boolean canDiscussIncident(Player player) {
    return isAlive()
        && patrolTarget == null
        && !isBaby()
        && !isSleeping()
        && !player.isSpectator()
        && player.isAlive()
        && getPlayerReputation(player) > HOSTILE_REPUTATION;
  }

  @Nullable
  private BlockPos shelterPosition() {
    if (shelter != null) return shelter;
    return getBrain()
        .getMemory(MemoryModuleType.HOME)
        .filter(home -> home.dimension().equals(level().dimension()))
        .map(GlobalPos::pos)
        .orElse(null);
  }

  private boolean isThreat(LivingEntity other) {
    if (!other.isAlive() || other.level() != level()) return false;
    if (other instanceof HamletResident soldier) return TownWorks.adversaries(this, soldier);
    if (other instanceof DragonAnimal dragon) return !HamletConflicts.atPeace(this, dragon);
    return other instanceof Player player
        && !player.isCreative()
        && !player.isSpectator()
        && canAttack(player)
        && (getPlayerReputation(player) <= HOSTILE_REPUTATION
            || (isHunter() && HamletConflicts.intervening(this, player)));
  }

  @Nullable
  private LivingEntity findThreat() {
    if (isHunter() && !isBaby() && hamlet != null && patrolTarget == null) {
      var quarry = HamletConflicts.quarry(this);
      if (quarry != null) return quarry;
    }
    var area = getBoundingBox().inflate(SIGHT_RANGE);
    LivingEntity closest = null;
    double distance = SIGHT_RANGE * SIGHT_RANGE;
    for (var other :
        level()
            .getEntitiesOfClass(
                LivingEntity.class,
                area,
                entity ->
                    entity instanceof DragonAnimal
                        || entity instanceof Player
                        || entity instanceof HamletResident r
                            && (patrolTarget != null || r.patrolTarget != null))) {
      double next = distanceToSqr(other);
      if (next <= distance && isThreat(other) && hasLineOfSight(other)) {
        closest = other;
        distance = next;
      }
    }
    return closest;
  }

  public void dispatch(BlockPos target, long until) {
    patrolTarget = target.immutable();
    patrolEnd = until;
  }

  @Nullable
  public BlockPos patrolTarget() {
    return patrolTarget;
  }

  @Override
  protected void customServerAiStep() {
    if (occupationChanged) {
      refreshBrain((ServerLevel) level());
      occupationChanged = false;
    }
    if (patrolTarget != null && (level().getGameTime() >= patrolEnd || !TownWorks.atWar(this))) {
      discard();
      return;
    }
    if (hamlet != null && patrolTarget == null && !isBaby() && (tickCount + getId()) % 200 == 0)
      HamletConflicts.survey(this);
    if (threat != null
        && (!isThreat(threat)
            || !HamletConflicts.inPursuitRange(this, threat)
            || tickCount - lastSighting > 100)) {
      threat = null;
      setTarget(null);
      stopUsingItem();
      getNavigation().stop();
    }
    if ((tickCount + getId()) % 5 == 0) {
      if (threat == null) {
        threat = findThreat();
        if (threat != null) {
          lastSighting = tickCount;
          nextPathTick = 0;
          nextShot = tickCount + DRAW_TICKS + Math.floorMod(getId(), 5) * 13;
          if (isSleeping()) stopSleeping();
          if (isTrading()) setTradingPlayer(null);
        }
      } else if (hasLineOfSight(threat)) {
        lastSighting = tickCount;
      }
    }
    if (threat == null) {
      if (patrolTarget != null) {
        if (tickCount % 40 == 0
            && level().hasChunkAt(patrolTarget)
            && !patrolTarget.closerToCenterThan(position(), 5))
          getNavigation()
              .moveTo(
                  patrolTarget.getX() + .5, patrolTarget.getY() + 1, patrolTarget.getZ() + .5, .8);
        return;
      }
      super.customServerAiStep();
      ResidentRelations.socialize((ServerLevel) level(), this);
    } else if (isHunter() && !isBaby()) {
      if (getTarget() != threat) setTarget(threat);
      defend(threat);
    } else {
      takeCover(threat);
    }
  }

  private void takeCover(LivingEntity enemy) {
    BlockPos inside = shelterPosition();
    if (inside != null
        && inside.closerToCenterThan(position(), 1.4)
        && (!inside.closerToCenterThan(enemy.position(), 4) || !hasLineOfSight(enemy))) {
      // Wait indoors while the known threat is still just outside.
      if (distanceToSqr(enemy) <= SIGHT_RANGE * SIGHT_RANGE) lastSighting = tickCount;
      getNavigation().stop();
      return;
    }
    if (tickCount < nextPathTick) return;
    nextPathTick = tickCount + 12;
    if (inside != null && !inside.closerToCenterThan(position(), 1.4)) {
      var path = getNavigation().createPath(inside, 0);
      if (path != null && path.canReach()) {
        getNavigation().moveTo(path, 0.95);
        return;
      }
    }
    Vec3 away = DefaultRandomPos.getPosAway(this, 12, 5, enemy.position());
    if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 0.95);
  }

  private void defend(LivingEntity enemy) {
    getLookControl().setLookAt(enemy, 45, 45);
    if (distanceToSqr(enemy) > 12 * 12 || !hasLineOfSight(enemy)) {
      stopUsingItem();
      if (tickCount >= nextPathTick) {
        nextPathTick = tickCount + 10;
        getNavigation().moveTo(enemy, 0.85);
      }
      return;
    }
    getNavigation().stop();
    if (distanceToSqr(enemy) < 2.4 * 2.4) {
      stopUsingItem();
      if (tickCount >= nextMeleeHit) {
        swing(InteractionHand.MAIN_HAND);
        enemy.hurt(damageSources().mobAttack(this), 1.25F);
        nextMeleeHit = tickCount + (enemy instanceof DragonAnimal ? 45 : 68);
      }
      return;
    }
    if (tickCount >= nextShot - DRAW_TICKS && !isUsingItem())
      startUsingItem(InteractionHand.MAIN_HAND);
    if (getTicksUsingItem() < DRAW_TICKS) return;
    var arrow = new Arrow(level(), this);
    double dx = enemy.getX() - getX();
    double dz = enemy.getZ() - getZ();
    double dy = enemy.getY(0.5) - arrow.getY();
    arrow.setBaseDamage(BOW_DAMAGE);
    arrow.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.12, dz, 1.3F, 2);
    level().addFreshEntity(arrow);
    playSound(SoundEvents.ARROW_SHOOT, 0.8F, 0.9F + random.nextFloat() * 0.2F);
    stopUsingItem();
    nextShot = tickCount + (enemy instanceof DragonAnimal ? 85 : 145) + random.nextInt(15);
  }

  @Override
  public boolean hurt(DamageSource source, float damage) {
    if (source.getEntity() instanceof HamletResident r
        && source.getDirectEntity() instanceof Arrow
        && (!isHunter() || !TownWorks.adversaries(this, r))) return false;
    return super.hurt(source, source.getEntity() instanceof DragonAnimal ? damage * 0.85F : damage);
  }

  @Override
  protected Component getTypeName() {
    return isBaby() ? ModResidents.RESIDENT.get().getDescription() : occupation().nameText();
  }

  @Override
  public ItemStack getPickResult() {
    var type = isHunter() ? ModResidents.HUNTER : ModResidents.RESIDENT;
    var egg = net.minecraftforge.common.ForgeSpawnEggItem.fromEntityType(type.get());
    return egg == null ? ItemStack.EMPTY : new ItemStack(egg);
  }

  @Nullable
  @Override
  public HamletResident getBreedOffspring(ServerLevel level, AgeableMob partner) {
    var child = ModResidents.RESIDENT.get().create(level);
    if (child != null) {
      child.moveTo(position());
      child.finalizeSpawn(
          level, level.getCurrentDifficultyAt(blockPosition()), MobSpawnType.BREEDING, null, null);
      child.setVillagerData(child.getVillagerData().setType(getVillagerData().getType()));
      child.setOccupation(HamletOccupation.civilian(child.getUUID()));
      child.firstParent = getUUID();
      if (partner instanceof HamletResident relative) child.secondParent = relative.getUUID();
      if (hamlet != null) child.setHamlet(hamlet);
    }
    return child;
  }

  @Override
  public void addAdditionalSaveData(CompoundTag tag) {
    super.addAdditionalSaveData(tag);
    tag.putBoolean("Hunter", isHunter());
    if (patrolTarget != null) {
      tag.putLong("Patrol", patrolTarget.asLong());
      tag.putLong("Recall", patrolEnd);
    }
    if (!household.isEmpty()) tag.putString("Household", household);
    if (firstParent != null) tag.putUUID("FirstParent", firstParent);
    if (secondParent != null) tag.putUUID("SecondParent", secondParent);
    if (hamlet != null) {
      tag.putLong("Hamlet", hamlet.asLong());
      tag.putString("HamletDimension", level().dimension().location().toString());
    }
    if (nextRescue > 0) tag.putLong("NextRescue", nextRescue);
    if (shelter != null) {
      tag.putLong("Shelter", shelter.asLong());
      tag.putString("ShelterDimension", level().dimension().location().toString());
    }
  }

  @Override
  public void readAdditionalSaveData(CompoundTag tag) {
    super.readAdditionalSaveData(tag);
    // Vanilla rebuilds the brain with the saved profession during load.
    occupationChanged = false;
    patrolTarget = tag.contains("Patrol", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("Patrol")) : null;
    patrolEnd = tag.getLong("Recall");
    household = tag.getString("Household");
    firstParent = tag.hasUUID("FirstParent") ? tag.getUUID("FirstParent") : null;
    secondParent = tag.hasUUID("SecondParent") ? tag.getUUID("SecondParent") : null;
    hamlet =
        tag.contains("Hamlet", Tag.TAG_LONG)
                && level()
                    .dimension()
                    .location()
                    .toString()
                    .equals(tag.getString("HamletDimension"))
            ? BlockPos.of(tag.getLong("Hamlet"))
            : null;
    nextRescue = tag.getLong("NextRescue");
    equipHunter(
        tag.contains("Hunter") ? tag.getBoolean("Hunter") : getType() == ModResidents.HUNTER.get());
    if (getVillagerData().getProfession() == VillagerProfession.NONE) setOccupation(occupation());
    shelter =
        tag.contains("Shelter", Tag.TAG_LONG)
                && level()
                    .dimension()
                    .location()
                    .toString()
                    .equals(tag.getString("ShelterDimension"))
            ? BlockPos.of(tag.getLong("Shelter"))
            : null;
  }
}
