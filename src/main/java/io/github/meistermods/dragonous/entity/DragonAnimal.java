package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.nest.DragonFamilyMemory;
import io.github.meistermods.dragonous.nest.NestEggs;
import io.github.meistermods.dragonous.nest.RecoverNestEggGoal;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.sanctuary.Facility;
import io.github.meistermods.dragonous.sanctuary.Sanctuary;
import io.github.meistermods.dragonous.village.HamletConflicts;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class DragonAnimal extends Animal {
  public static final int ADULT_STAGE = 5;
  public static final int ANCIENT_STAGE = 6;
  public static final int LEGENDARY_STAGE = 7;
  private static final int[] GROWTH_INTERVAL_TICKS = {24000, 3 * 24000, 5 * 24000, 7 * 24000};
  private int stageTicks;
  public static final int MAX_HUNGER = 20;
  private static final int ROAM_RADIUS = 24;
  static final int TERRITORY_RADIUS = 40;
  private static final int DETECTION_RANGE = 16;
  private static final int GAZE_TICKS = 40;
  private static final int PURSUE_OUTSIDE_NEST = -50;
  public static final int ATTACK_ON_SIGHT = -30;
  private static final int TOLERATE_GAZE = 30;
  static final int TOLERATE_ATTACK = 50;
  private static final int ATTACK_REPUTATION = -2;
  private static final int KILL_REPUTATION = -10;
  private static final EntityDataAccessor<Integer> GROWTH_STAGE =
      SynchedEntityData.defineId(DragonAnimal.class, EntityDataSerializers.INT);
  private static final EntityDataAccessor<CompoundTag> APPEARANCE =
      SynchedEntityData.defineId(DragonAnimal.class, EntityDataSerializers.COMPOUND_TAG);
  private static final EntityDataAccessor<Integer> HUNGER =
      SynchedEntityData.defineId(DragonAnimal.class, EntityDataSerializers.INT);
  private static final EntityDataAccessor<Boolean> FEMALE =
      SynchedEntityData.defineId(DragonAnimal.class, EntityDataSerializers.BOOLEAN);
  private static final EntityDataAccessor<Boolean> PACKED =
      SynchedEntityData.defineId(DragonAnimal.class, EntityDataSerializers.BOOLEAN);
  final DragonCargo cargo = new DragonCargo(this);
  private final DragonHunger diet = new DragonHunger(this);
  private final DragonMolt molt = new DragonMolt();
  private final DragonLegacy legacy = new DragonLegacy();
  final DragonBonds bonds = new DragonBonds(this);
  final DragonCompanionGoal companion;
  final DragonWork work = new DragonWork(this);
  @Nullable private GlobalPos otherHome;
  long nextBreath;
  final DragonLife life = new DragonLife();
  @Nullable private DragonPersonality personality;
  @Nullable private DragonCombatTraits combatTraits;
  private final DragonFamilyMemory family = new DragonFamilyMemory();
  private DragonAppearance appearance = DragonAppearance.DEFAULT;
  private final DragonSpecies species;
  @Nullable private BlockPos nest;
  private final Set<GlobalPos> treaties = new HashSet<>();
  private long pacifiedUntil;
  private boolean appearanceAssigned;
  private boolean returningHome;
  private int reputationChangeForHit;
  private float hitHealthBaseline = Float.NaN;
  private final Map<Player, Integer> gazeTicks = new HashMap<>();

  DragonAnimal(EntityType<? extends DragonAnimal> type, Level level, DragonSpecies species) {
    super(type, level);
    this.species = species;
    companion = new DragonCompanionGoal(this);
    goalSelector.addGoal(2, companion);
    goalSelector.addGoal(2, work);
    if (!level.isClientSide) {
      entityData.set(FEMALE, random.nextBoolean());
      DragonCombatStats.applyStage(this);
    }
    if (species == DragonSpecies.DRAGON) goalSelector.addGoal(0, new DragonBreathGoal(this));
  }

  public DragonSpecies getSpecies() {
    return species;
  }

  public boolean isAccompanying() {
    return companion.active();
  }

  public boolean hasPanniers() {
    return entityData.get(PACKED);
  }

  public boolean freeRanging() {
    return isAlive()
        && !isNoAi()
        && !isLeashed()
        && !isVehicle()
        && !isPassenger()
        && !hasPanniers()
        && !companion.assigned()
        && !hasCustomName()
        && (getTarget() == null || isHunting(getTarget()));
  }

  void setPanniers(boolean packed) {
    entityData.set(PACKED, packed);
  }

  public boolean inviteTo(Sanctuary post, ServerPlayer owner, Map<Facility, BlockPos> sites) {
    return work.invite(post, owner, sites);
  }

  public boolean giveOrder(ServerPlayer player, DragonOrder order) {
    return bonds.order(player, order);
  }

  public boolean canSettleWith(ServerPlayer player) {
    return companion.follows(player.getUUID())
        && bonds.canKeepFollowing(player)
        && trust(player.getUUID()) >= getPersonality().ridingTrust()
        && getTarget() == null;
  }

  public boolean canTravelWith(ServerPlayer player) {
    return level() == player.level()
        && isAlive()
        && canChangeDimensions()
        && companion.travelling()
        && cargo.canTravelWith(player)
        && canSettleWith(player)
        && distanceToSqr(player) <= 36
        && player.hasLineOfSight(this);
  }

  /** The arrival copy remembers both the previous dimension's nest and unresolved family thefts. */
  public void arriveFrom(DragonAnimal from, BlockPos landing) {
    var previous = (ServerLevel) from.level();
    setNest(from.getNest());
    family.leavingNest(previous, this);
    setNest(
        otherHome != null && otherHome.dimension().equals(level().dimension())
            ? otherHome.pos()
            : landing);
    otherHome = GlobalPos.of(previous.dimension(), from.getNest());
    life.protect();
  }

  public void settleAt(ServerPlayer player, BlockPos center) {
    if (!canSettleWith(player)) return;
    var previous = getNest();
    family.leavingNest(player.serverLevel(), this);
    setNest(center);
    companion.command(player, DragonOrder.RETURN);
    HamletConflicts.relocated(player, this, previous);
  }

  public void protectFromOldAge() {
    life.protect();
  }

  public boolean releaseAt(ServerPlayer player, BlockPos center) {
    if (!canSettleWith(player)
        || !player.serverLevel().dimension().equals(DragonNests.DRAGON_WILDS)
        || !center.closerToCenterThan(position(), 6)
        || !center.closerToCenterThan(player.position(), 8)
        || !player.serverLevel().isEmptyBlock(center)) return false;
    settleAt(player, center);
    companion.dismiss();
    life.release(player.serverLevel(), this);
    return true;
  }

  public boolean respectsHamlet(BlockPos center) {
    return level().getGameTime() < pacifiedUntil
        || (!treaties.isEmpty() && treaties.contains(GlobalPos.of(level().dimension(), center)));
  }

  boolean sparesHerd(BlockPos pos) {
    if (level().getGameTime() < pacifiedUntil) return true;
    for (var hamlet : treaties)
      if (hamlet.dimension().equals(level().dimension()) && hamlet.pos().distSqr(pos) <= 36 * 36)
        return true;
    return false;
  }

  public void breachTreaty(BlockPos center) {
    treaties.remove(GlobalPos.of(level().dimension(), center));
    pacifiedUntil = 0;
  }

  public void pacify(@Nullable BlockPos permanent) {
    if (permanent != null) treaties.add(GlobalPos.of(level().dimension(), permanent.immutable()));
    pacifiedUntil = level().getGameTime() + 2400;
    if (getTarget() instanceof HamletResident) {
      setTarget(null);
      getNavigation().stop();
    }
  }

  public void acceptPeaceOffering() {
    setHunger(Math.max(10, getHunger()));
    heal(6);
    pacify(null);
  }

  public DragonPersonality getPersonality() {
    if (personality == null) personality = new DragonPersonality(getUUID());
    return personality;
  }

  public void setPersonality(DragonPersonality inherited) {
    personality = inherited;
  }

  public DragonFamilyMemory family() {
    return family;
  }

  public DragonCombatTraits getCombatTraits() {
    if (combatTraits == null) combatTraits = DragonCombatTraits.founder(getUUID());
    return combatTraits;
  }

  public void setCombatTraits(DragonCombatTraits traits) {
    combatTraits = traits;
    if (!level().isClientSide) DragonCombatStats.applyStage(this);
  }

  public void setFemale(boolean female) {
    entityData.set(FEMALE, female);
  }

  public int trust(UUID player) {
    return bonds.trust(player);
  }

  public boolean trustsForCare(ServerPlayer player, int minimum) {
    return player.isAlive()
        && !player.isSpectator()
        && player.level() == level()
        && isAlive()
        && getTarget() == null
        && !isVehicle()
        && !isPassenger()
        && getMainHandItem().isEmpty()
        && trust(player.getUUID()) >= minimum
        && !bonds.rejects(player);
  }

  public boolean hasMolt() {
    return molt.ready();
  }

  public void imprint(UUID keeper) {
    bonds.imprint(keeper);
  }

  boolean hungryForHunt() {
    return diet.isHungry();
  }

  @Override
  public InteractionResult mobInteract(Player player, InteractionHand hand) {
    var held = player.getItemInHand(hand);
    if (held.is(ModItems.PANNIERS.get()) || (hasPanniers() && held.is(Items.STRING))) {
      if (!player.canReach(this, 0) || !player.hasLineOfSight(this) || player.isSpectator())
        return InteractionResult.PASS;
      if (player instanceof ServerPlayer owner) cargo.use(owner, held);
      return InteractionResult.sidedSuccess(level().isClientSide);
    }
    if (held.is(Items.COOKED_BEEF)
        && player instanceof ServerPlayer keeper
        && diet.divert(keeper, held)) return InteractionResult.CONSUME;
    if (getGrowthStage() >= ANCIENT_STAGE && held.is(ModItems.MANA_CRYSTAL.get())) {
      if (!player.canReach(this, 0) || !player.hasLineOfSight(this)) return InteractionResult.PASS;
      return player instanceof ServerPlayer server
          ? legacy.learn(server, this, hand)
          : InteractionResult.SUCCESS;
    }
    if (held.is(Items.BRUSH) || (species == DragonSpecies.WYVERN && held.is(Items.GLASS_BOTTLE))) {
      if (!player.canReach(this, 0) || !player.hasLineOfSight(this)) return InteractionResult.PASS;
      return player instanceof ServerPlayer server
          ? molt.collect(this, server, hand)
          : InteractionResult.SUCCESS;
    }
    var result = bonds.interact(player, hand);
    return result == InteractionResult.PASS ? super.mobInteract(player, hand) : result;
  }

  @Override
  protected boolean canAddPassenger(Entity passenger) {
    return (!(passenger instanceof Player) || species.canCarryRider())
        && super.canAddPassenger(passenger);
  }

  @Nullable
  @Override
  public LivingEntity getControllingPassenger() {
    if (getFirstPassenger() instanceof Player rider) return species.canCarryRider() ? rider : null;
    return super.getControllingPassenger();
  }

  @Override
  protected void updateControlFlags() {
    super.updateControlFlags();
    if (getControllingPassenger() instanceof Player) {
      goalSelector.disableControlFlag(Goal.Flag.MOVE);
      goalSelector.disableControlFlag(Goal.Flag.LOOK);
      goalSelector.disableControlFlag(Goal.Flag.JUMP);
    }
  }

  @Override
  public float maxUpStep() {
    return getControllingPassenger() instanceof Player
        ? Math.max(1, super.maxUpStep())
        : super.maxUpStep();
  }

  boolean flyingWithRider() {
    return false;
  }

  @Override
  protected Vec3 getRiddenInput(Player rider, Vec3 input) {
    return new Vec3(rider.xxa * 0.5, 0, rider.zza < 0 ? rider.zza * 0.35 : rider.zza);
  }

  @Override
  protected float getRiddenSpeed(Player rider) {
    return (float) getAttributeValue(Attributes.MOVEMENT_SPEED);
  }

  @Override
  protected void tickRidden(Player rider, Vec3 input) {
    super.tickRidden(rider, input);
    setRot(rider.getYRot(), rider.getXRot() * 0.35F);
    yRotO = yHeadRot = yBodyRot = getYRot();
    if (flyingWithRider() && isControlledByLocalInstance()) {
      double climb = -Mth.sin(rider.getXRot() * Mth.DEG_TO_RAD) * input.z * 0.38;
      var motion = getDeltaMovement();
      setDeltaMovement(motion.x, climb, motion.z);
      fallDistance = 0;
    }
  }

  public float flightBlend(float partialTick) {
    return species == DragonSpecies.SKY_DRAGON ? 1.0F : 0.0F;
  }

  @Override
  protected void registerGoals() {
    goalSelector.addGoal(0, new FloatGoal(this));
    goalSelector.addGoal(0, new RecoverNestEggGoal(this));
    goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.25, false));
    goalSelector.addGoal(2, new ReturnToNestGoal());
    RandomStrollGoal wander = createWanderGoal();
    wander.setInterval(50);
    goalSelector.addGoal(3, wander);
    goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 6.0F));
    goalSelector.addGoal(5, new RandomLookAroundGoal(this));
  }

  protected RandomStrollGoal createWanderGoal() {
    return new WaterAvoidingRandomStrollGoal(this, 1.0);
  }

  private class ReturnToNestGoal extends MoveTowardsRestrictionGoal {
    private int nextPathTick;

    ReturnToNestGoal() {
      super(DragonAnimal.this, 1.1);
    }

    @Override
    public boolean canUse() {
      return getTarget() == null
          && !isAccompanying()
          && !isLeashed()
          && !getNest().closerToCenterThan(position(), roamRadius());
    }

    @Override
    public boolean canContinueToUse() {
      return canUse();
    }

    @Override
    public void start() {
      nextPathTick = 0;
    }

    @Override
    public void tick() {
      if (tickCount < nextPathTick) return;
      nextPathTick = tickCount + 20;
      Vec3 home = Vec3.atBottomCenterOf(getNest());
      if (!getNavigation().moveTo(home.x, home.y, home.z, 1.1) && super.canUse()) {
        // Navigate in shorter legs when a direct path cannot be built.
        super.start();
      }
    }

    @Override
    public void stop() {
      getNavigation().stop();
    }
  }

  @Override
  protected void defineSynchedData() {
    super.defineSynchedData();
    entityData.define(GROWTH_STAGE, ADULT_STAGE);
    entityData.define(APPEARANCE, DragonAppearance.DEFAULT.toTag());
    entityData.define(HUNGER, MAX_HUNGER);
    entityData.define(FEMALE, false);
    entityData.define(PACKED, false);
  }

  public int getHunger() {
    return entityData.get(HUNGER);
  }

  void setHunger(int value) {
    entityData.set(HUNGER, Mth.clamp(value, 0, MAX_HUNGER));
  }

  public boolean isFemale() {
    return entityData.get(FEMALE);
  }

  boolean isHunting(LivingEntity victim) {
    return diet.isHunting(victim);
  }

  private int roamRadius() {
    // The return ends inside the ordinary nest radius, even for hungry dragons and elders.
    if (returningHome) return ROAM_RADIUS;
    return (diet.isHungry() ? DragonHunger.ROAM_RADIUS : ROAM_RADIUS) + 8 * elderRanks();
  }

  private int elderRanks() {
    return Math.max(0, getGrowthStage() - ADULT_STAGE);
  }

  public float elderScale() {
    return 1F + .14F * elderRanks();
  }

  public int getGrowthStage() {
    return entityData.get(GROWTH_STAGE);
  }

  int growthPercent() {
    return getGrowthStage() >= ADULT_STAGE
        ? 100
        : 100 * stageTicks / GROWTH_INTERVAL_TICKS[getGrowthStage() - 1];
  }

  public int progressToNextStage() {
    return getGrowthStage() >= ADULT_STAGE ? legacy.progress(getGrowthStage()) : growthPercent();
  }

  public void setGrowthStage(int stage) {
    entityData.set(GROWTH_STAGE, Mth.clamp(stage, 1, LEGENDARY_STAGE));
  }

  public double getMagicDamage() {
    return getAttributeValue(DragonCombatStats.MAGIC_DAMAGE.get());
  }

  public DragonAppearance getAppearance() {
    return appearance;
  }

  public void setAppearance(DragonAppearance next) {
    appearanceAssigned = true;
    if (!next.equals(appearance)) {
      entityData.set(APPEARANCE, next.toTag());
    }
  }

  public BlockPos getNest() {
    return nest == null ? blockPosition() : nest;
  }

  public void setNest(BlockPos center) {
    nest = center.immutable();
    restrictTo(nest, roamRadius());
  }

  private void initializeHabitat(ServerLevel level) {
    if (nest == null) setNest(blockPosition());
    if (!appearanceAssigned) {
      setAppearance(DragonAppearance.forNest(level.getSeed(), getNest(), random));
    }
  }

  @Override
  public SpawnGroupData finalizeSpawn(
      ServerLevelAccessor level,
      DifficultyInstance difficulty,
      MobSpawnType reason,
      @Nullable SpawnGroupData group,
      @Nullable CompoundTag tag) {
    initializeHabitat(level.getLevel());
    return super.finalizeSpawn(level, difficulty, reason, group, tag);
  }

  @Override
  public void aiStep() {
    if (level() instanceof ServerLevel server && isAlive()) {
      // Old saves and commands with explicit NBT can skip finalizeSpawn.
      initializeHabitat(server);
      if (server.dimension().equals(DragonNests.DRAGON_WILDS)) {
        life.tick(server, this);
        if (!isAlive()) return;
      }
      int stage = getGrowthStage();
      if (stage < ADULT_STAGE
          && getHunger() > 0
          && (!diet.isHungry() || (tickCount & 1) == 0)
          && ++stageTicks >= GROWTH_INTERVAL_TICKS[stage - 1]) {
        setGrowthStage(stage + 1);
        molt.grow(this);
      }
      if (stage >= ADULT_STAGE) legacy.tick(server, this);
      molt.tick(this);
      diet.tick(server);
      if ((tickCount + getId()) % 10 == 0) HamletConflicts.guard(server, this);
      if (!isNoAi()) companion.update(server);
      var home = companion.active() ? companion.destination() : getNest();
      // Minecraft temporarily moves the navigation restriction to the holder of a lead.
      if (!isLeashed()
          && (!getRestrictCenter().equals(home) || getRestrictRadius() != roamRadius())) {
        restrictTo(home, roamRadius());
      }
      if (!isNoAi()) {
        NestEggs.tickFamily(server, this);
      }
      bonds.checkRider(0);
      if (companion.active()) {
        returningHome = false;
        gazeTicks.clear();
      } else if (!isNoAi() && !(getControllingPassenger() instanceof Player)) updateDefense(server);
    }
    super.aiStep();
  }

  private void updateDefense(ServerLevel level) {
    var thief = NestEggs.findThief(level, this);
    if (thief != null) {
      if (getTarget() != thief) setTarget(thief);
      gazeTicks.clear();
      returningHome = false;
      return;
    }
    DragonReputation reputation = DragonReputation.get(level.getServer());
    if (diet.pursuePrey(level, reputation)) {
      gazeTicks.clear();
      returningHome = false;
      return;
    }
    var target = getTarget();
    boolean outsideBoundary =
        !withinTerritory(position()) || (target != null && !withinTerritory(target.position()));
    if (!outsideBoundary && work.pursuing(target)) return;
    if (target instanceof Player player && canDefendAgainst(player)) {
      int score = reputation.score(player.getUUID());
      if (score < TOLERATE_ATTACK && (!outsideBoundary || score <= PURSUE_OUTSIDE_NEST)) {
        gazeTicks.clear();
        return;
      }
    }
    if (target instanceof HamletResident resident
        && resident.isAlive()
        && !HamletConflicts.atPeace(resident, this)
        && !outsideBoundary
        && hasLineOfSight(resident)) {
      gazeTicks.clear();
      return;
    }
    if (outsideBoundary) returningHome = true;
    if (target != null) {
      setTarget(null);
      setAggressive(false);
      getNavigation().stop();
    }
    if (returningHome && getNest().closerToCenterThan(position(), ROAM_RADIUS)) {
      returningHome = false;
    }
    if (returningHome) {
      gazeTicks.clear();
      return;
    }
    // Count each player's uninterrupted gaze independently, including in multiplayer.
    gazeTicks.keySet().removeIf(player -> player.isRemoved() || player.level() != level);
    Player nearest = null;
    double nearestDistance = Double.POSITIVE_INFINITY;
    for (Player player : level.players()) {
      double distance = distanceToSqr(player);
      if (distance > DETECTION_RANGE * DETECTION_RANGE
          || !withinTerritory(player.position())
          || !canDefendAgainst(player)) {
        gazeTicks.remove(player);
        continue;
      }
      if (provokesDefense(player, reputation.score(player.getUUID()))
          && distance < nearestDistance) {
        nearest = player;
        nearestDistance = distance;
      }
    }
    if (nearest != null) {
      setTarget(nearest);
      gazeTicks.clear();
    } else if ((tickCount + getId()) % 5 == 0) {
      HamletResident closest = null;
      double distance = DETECTION_RANGE * DETECTION_RANGE;
      for (var resident :
          level.getEntitiesOfClass(
              HamletResident.class, getBoundingBox().inflate(DETECTION_RANGE))) {
        double next = distanceToSqr(resident);
        if (next <= distance
            && resident.isAlive()
            && !HamletConflicts.atPeace(resident, this)
            && withinTerritory(resident.position())
            && hasLineOfSight(resident)) {
          closest = resident;
          distance = next;
        }
      }
      if (closest != null) setTarget(closest);
    }
  }

  @Override
  public boolean doHurtTarget(Entity target) {
    if (target instanceof HamletResident resident
        && (!hasLineOfSight(resident) || HamletConflicts.atPeace(resident, this))) return false;
    boolean hit = super.doHurtTarget(target);
    if (hit
        && species == DragonSpecies.WYVERN
        && target instanceof LivingEntity victim
        && victim.isAlive()
        && !level().isClientSide) {
      victim.addEffect(new MobEffectInstance(MobEffects.POISON, 40, 0), this);
    }
    return hit;
  }

  private boolean withinTerritory(Vec3 position) {
    return getNest().closerToCenterThan(position, TERRITORY_RADIUS + 16 * elderRanks());
  }

  private boolean provokesDefense(Player player, int score) {
    if (score > ATTACK_ON_SIGHT
        && score < TOLERATE_GAZE
        && trust(player.getUUID()) < 50
        && isWatching(player)) {
      return gazeTicks.merge(player, 1, Integer::sum) >= GAZE_TICKS;
    }
    gazeTicks.remove(player);
    return score <= ATTACK_ON_SIGHT && hasLineOfSight(player);
  }

  boolean canDefendAgainst(Player player) {
    return player.level() == level()
        && player.isAlive()
        && !player.isSpectator()
        && !player.isCreative()
        && canAttack(player);
  }

  private boolean isWatching(Player player) {
    Vec3 eye = player.getEyePosition();
    Vec3 end = eye.add(player.getLookAngle().scale(DETECTION_RANGE));
    var hit = getBoundingBox().inflate(0.1).clip(eye, end);
    return hit.isPresent()
        && level()
                .clip(
                    new ClipContext(
                        eye, hit.get(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                .getType()
            == HitResult.Type.MISS;
  }

  @Override
  public void gameEvent(GameEvent event) {
    // LivingEntity emits these after applying health damage and after confirming death.
    if (event == GameEvent.ENTITY_DAMAGE && !dead) reputationChangeForHit = ATTACK_REPUTATION;
    else if (event == GameEvent.ENTITY_DIE) reputationChangeForHit = KILL_REPUTATION;
    super.gameEvent(event);
  }

  @Override
  public boolean hurt(DamageSource source, float amount) {
    Vec3 momentum = getDeltaMovement();
    float healthBefore = getHealth();
    // A mod's damage hook may itself call hurt. Keep each invocation's outcome separate.
    float outerBaseline = hitHealthBaseline;
    hitHealthBaseline = healthBefore;
    int outerChange = reputationChangeForHit;
    reputationChangeForHit = 0;
    boolean hurt;
    float healthLost;
    int reputationChange;
    try {
      hurt = super.hurt(source, DragonCombatStats.adjustIncoming(this, source, amount));
      healthLost = hitHealthBaseline - getHealth();
      reputationChange = reputationChangeForHit;
    } finally {
      // Discount this call's net health change from its parent. NaN denotes no enclosing hit.
      hitHealthBaseline = outerBaseline + (getHealth() - healthBefore);
      reputationChangeForHit = outerChange;
    }
    if (!hurt) return false;
    if (source.getEntity() instanceof HamletResident) {
      // A hunter's light bow and close strikes seldom stop a dragon's charge.
      setDeltaMovement(momentum.lerp(getDeltaMovement(), 0.15));
    }
    ServerPlayer attacker = source.getEntity() instanceof ServerPlayer player ? player : null;
    int score = 0;
    if (attacker != null) {
      if (reputationChange != 0) bonds.harmedBy(attacker);
      score = DragonReputation.get(attacker.server).adjust(attacker.getUUID(), reputationChange);
    }
    if (healthLost > 0) bonds.checkRider(healthLost);
    if (isAlive()
        && healthLost > 0
        && source.getEntity() instanceof DragonAnimal invader
        && level() instanceof ServerLevel server) invader.diet.alertNest(server, this);
    if (attacker != null
        && !isAccompanying()
        && !hasPassenger(attacker)
        && score < TOLERATE_ATTACK
        && isAlive()
        && !isNoAi()
        && !returningHome
        && withinTerritory(position())
        && withinTerritory(attacker.position())
        && canDefendAgainst(attacker)) {
      setTarget(attacker);
      gazeTicks.clear();
    }
    return true;
  }

  @Override
  public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
    super.onSyncedDataUpdated(key);
    if (GROWTH_STAGE.equals(key)) {
      stageTicks = 0;
      legacy.resetAge();
      refreshDimensions();
      if (species != null && !level().isClientSide) DragonCombatStats.applyStage(this);
    } else if (APPEARANCE.equals(key)) {
      appearance = DragonAppearance.fromTag(entityData.get(APPEARANCE));
    }
  }

  @Override
  public EntityDimensions getDimensions(Pose pose) {
    // Entity construction starts with the registered adult dimensions.
    return species == null
        ? getType().getDimensions()
        : species.dimensions(Math.min(getGrowthStage(), ADULT_STAGE)).scale(elderScale());
  }

  @Override
  public AABB getBoundingBoxForCulling() {
    // Wings and tails can be visible well beyond the body's collision box.
    return getBoundingBox().inflate(3.5 * getBbWidth() / getType().getWidth());
  }

  @Override
  public boolean killedEntity(ServerLevel level, LivingEntity victim) {
    diet.fedBy(victim);
    return super.killedEntity(level, victim);
  }

  @Override
  public void awardKillScore(Entity victim, int score, DamageSource cause) {
    super.awardKillScore(victim, score, cause);
    // ServerPlayer's death handling awards kill credit without calling killedEntity.
    if (victim instanceof Player player && cause.getEntity() == this) diet.fedBy(player);
  }

  @Override
  protected void dropEquipment() {
    super.dropEquipment();
    cargo.drop();
  }

  @Override
  public void addAdditionalSaveData(CompoundTag tag) {
    super.addAdditionalSaveData(tag);
    tag.putInt("GrowthStage", getGrowthStage());
    if (otherHome != null)
      GlobalPos.CODEC
          .encodeStart(NbtOps.INSTANCE, otherHome)
          .result()
          .ifPresent(value -> tag.put("OtherHome", value));
    if (!treaties.isEmpty()) {
      var signed = new ListTag();
      for (var village : treaties)
        GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, village).result().ifPresent(signed::add);
      tag.put("Treaties", signed);
    }
    if (pacifiedUntil > level().getGameTime()) tag.putLong("PacifiedUntil", pacifiedUntil);
    if (getGrowthStage() < ADULT_STAGE) tag.putInt("StageTicks", stageTicks);
    tag.putBoolean("Female", isFemale());
    if (personality != null) personality.writeTo(tag);
    getCombatTraits().writeTo(tag);
    family.save(tag);
    diet.save(tag);
    molt.save(tag);
    legacy.save(tag);
    bonds.save(tag);
    companion.save(tag);
    work.save(tag);
    cargo.save(tag);
    life.save(tag);
    if (nextBreath > level().getGameTime()) tag.putLong("NextBreath", nextBreath);
    appearance.writeTo(tag);
    if (nest != null) {
      tag.putLong("Nest", nest.asLong());
      tag.putString("NestDimension", level().dimension().location().toString());
    }
  }

  @Override
  public void readAdditionalSaveData(CompoundTag tag) {
    // Restore both modifiers before vanilla reads Health and clamps it against maximum health.
    combatTraits = DragonCombatTraits.read(tag, getUUID());
    int stage =
        tag.contains("GrowthStage", Tag.TAG_ANY_NUMERIC)
            ? Mth.clamp(tag.getInt("GrowthStage"), 1, LEGENDARY_STAGE)
            : getGrowthStage();
    if (stage != getGrowthStage()) setGrowthStage(stage);
    else if (!level().isClientSide) DragonCombatStats.applyStage(this);
    stageTicks =
        stage >= ADULT_STAGE
            ? 0
            : Mth.clamp(tag.getInt("StageTicks"), 0, GROWTH_INTERVAL_TICKS[stage - 1] - 1);
    super.readAdditionalSaveData(tag);
    otherHome =
        tag.contains("OtherHome", Tag.TAG_COMPOUND)
            ? GlobalPos.CODEC
                .parse(NbtOps.INSTANCE, tag.getCompound("OtherHome"))
                .result()
                .orElse(null)
            : null;
    treaties.clear();
    for (var village : tag.getList("Treaties", Tag.TAG_COMPOUND))
      GlobalPos.CODEC.parse(NbtOps.INSTANCE, village).result().ifPresent(treaties::add);
    pacifiedUntil = tag.getLong("PacifiedUntil");
    personality = DragonPersonality.read(tag);
    family.load(tag);
    bonds.load(tag);
    companion.load(tag);
    work.load(tag);
    cargo.load(tag);
    life.load(tag);
    nextBreath = tag.getLong("NextBreath");
    if (tag.contains("Female", Tag.TAG_BYTE)) entityData.set(FEMALE, tag.getBoolean("Female"));
    diet.load(tag);
    molt.load(tag);
    legacy.load(tag, stage);
    if (tag.contains("Palettes", Tag.TAG_COMPOUND) || tag.contains("Pattern", Tag.TAG_STRING)) {
      setAppearance(DragonAppearance.fromTag(tag));
    }
    if (tag.contains("Nest", Tag.TAG_LONG)
        && level().dimension().location().toString().equals(tag.getString("NestDimension"))) {
      setNest(BlockPos.of(tag.getLong("Nest")));
    }
  }

  @Override
  public boolean isFood(ItemStack stack) {
    return false;
  }

  @Nullable
  @Override
  public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
    return null;
  }
}
