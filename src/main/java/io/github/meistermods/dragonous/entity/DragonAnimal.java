package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.network.DragonPaintNetwork;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

public class DragonAnimal extends Animal {
  public static final int ADULT_STAGE = 5;
  private static final EntityDataAccessor<Integer> GROWTH_STAGE =
      SynchedEntityData.defineId(DragonAnimal.class, EntityDataSerializers.INT);
  private static final EntityDataAccessor<CompoundTag> APPEARANCE =
      SynchedEntityData.defineId(DragonAnimal.class, EntityDataSerializers.COMPOUND_TAG);
  private DragonAppearance appearance = DragonAppearance.DEFAULT;
  private final DragonSpecies species;

  DragonAnimal(EntityType<? extends DragonAnimal> type, Level level, DragonSpecies species) {
    super(type, level);
    this.species = species;
  }

  public DragonSpecies getSpecies() {
    return species;
  }

  @Override
  protected void registerGoals() {
    goalSelector.addGoal(0, new FloatGoal(this));
    RandomStrollGoal wander = createWanderGoal();
    wander.setInterval(50);
    goalSelector.addGoal(1, wander);
    goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 6.0F));
    goalSelector.addGoal(3, new RandomLookAroundGoal(this));
  }

  protected RandomStrollGoal createWanderGoal() {
    return new WaterAvoidingRandomStrollGoal(this, 1.0);
  }

  @Override
  protected void defineSynchedData() {
    super.defineSynchedData();
    entityData.define(GROWTH_STAGE, ADULT_STAGE);
    entityData.define(APPEARANCE, DragonAppearance.DEFAULT.toTag());
  }

  public int getGrowthStage() {
    return entityData.get(GROWTH_STAGE);
  }

  public DragonAppearance getAppearance() {
    return appearance;
  }

  public void setAppearance(DragonAppearance next) {
    if (!next.equals(appearance)) {
      entityData.set(APPEARANCE, next.toTag());
    }
  }

  @Override
  public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
    super.onSyncedDataUpdated(key);
    if (GROWTH_STAGE.equals(key)) {
      refreshDimensions();
    } else if (APPEARANCE.equals(key)) {
      appearance = DragonAppearance.fromTag(entityData.get(APPEARANCE));
    }
  }

  @Override
  public EntityDimensions getDimensions(Pose pose) {
    // Entity construction starts with the registered adult dimensions.
    return species == null ? getType().getDimensions() : species.dimensions(getGrowthStage());
  }

  @Override
  public AABB getBoundingBoxForCulling() {
    // Wings and tails can be visible well beyond the body's collision box.
    return getBoundingBox().inflate(3.5 * getBbWidth() / getType().getWidth());
  }

  @Override
  public void addAdditionalSaveData(CompoundTag tag) {
    super.addAdditionalSaveData(tag);
    tag.putInt("GrowthStage", getGrowthStage());
    appearance.writeTo(tag);
  }

  @Override
  public void readAdditionalSaveData(CompoundTag tag) {
    super.readAdditionalSaveData(tag);
    setAppearance(DragonAppearance.fromTag(tag));
    if (tag.contains("GrowthStage", Tag.TAG_ANY_NUMERIC)) {
      entityData.set(GROWTH_STAGE, Mth.clamp(tag.getInt("GrowthStage"), 1, ADULT_STAGE));
    }
  }

  @Override
  public InteractionResult mobInteract(Player player, InteractionHand hand) {
    if (hand == InteractionHand.MAIN_HAND
        && player.getItemInHand(hand).isEmpty()
        && player.isShiftKeyDown()) {
      if (player instanceof ServerPlayer serverPlayer) {
        DragonPaintNetwork.open(serverPlayer, this);
      }
      return InteractionResult.sidedSuccess(level().isClientSide);
    }
    return super.mobInteract(player, hand);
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
