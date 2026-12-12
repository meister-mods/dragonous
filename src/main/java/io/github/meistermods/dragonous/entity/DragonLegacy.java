package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.frontier.Chronicle;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.nest.NestEggs;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/** Elder years accumulate only while the adult is ticking and fed. */
final class DragonLegacy {
  static final int ANCIENT_TICKS = 30 * 24000;
  static final int LEGENDARY_TICKS = 60 * 24000;
  private int elderTicks;
  private final Set<UUID> taught = new HashSet<>();

  private static int duration(int stage) {
    return stage == DragonAnimal.ADULT_STAGE ? ANCIENT_TICKS : LEGENDARY_TICKS;
  }

  void resetAge() {
    elderTicks = 0;
  }

  int progress(int stage) {
    return stage >= DragonAnimal.LEGENDARY_STAGE ? 100 : 100 * elderTicks / duration(stage);
  }

  void tick(ServerLevel level, DragonAnimal dragon) {
    int stage = dragon.getGrowthStage();
    if (stage < DragonAnimal.ADULT_STAGE || dragon.hungryForHunt()) return;
    if (stage < DragonAnimal.LEGENDARY_STAGE && ++elderTicks >= duration(stage)) {
      dragon.setGrowthStage(stage + 1);
      Chronicle.record(
          level,
          dragon.blockPosition(),
          dragon.getGrowthStage() == DragonAnimal.ANCIENT_STAGE
              ? Chronicle.Event.ANCIENT
              : Chronicle.Event.LEGENDARY);
      dragon.playSound(SoundEvents.END_PORTAL_SPAWN, .3F, 1.6F);
      level.sendParticles(
          ParticleTypes.END_ROD, dragon.getX(), dragon.getEyeY(), dragon.getZ(), 30, 1, 1, 1, .08);
    }
    if (stage < DragonAnimal.ANCIENT_STAGE
        || dragon.isNoAi()
        || (dragon.tickCount + dragon.getId()) % 100 != 0) return;
    boolean legend = stage == DragonAnimal.LEGENDARY_STAGE;
    int range = legend ? 18 : 12;
    for (var ally :
        level.getEntitiesOfClass(
            LivingEntity.class,
            dragon.getBoundingBox().inflate(range),
            e ->
                (e instanceof DragonAnimal || e instanceof ServerPlayer)
                    && e != dragon
                    && e.isAlive())) {
      if (ally.distanceToSqr(dragon) > range * range || !dragon.hasLineOfSight(ally)) continue;
      if (ally instanceof DragonAnimal relative) {
        if (!relative.getNest().equals(dragon.getNest())) continue;
      } else if (ally instanceof ServerPlayer player) {
        if (player.isSpectator()
            || dragon.trust(player.getUUID()) < 75
            || NestEggs.isWanted(dragon, player)
            || DragonReputation.get(player.server).score(player.getUUID())
                <= DragonAnimal.ATTACK_ON_SIGHT) continue;
      }
      ally.addEffect(
          new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 130, 0, true, false), dragon);
      if (legend)
        ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 110, 0, true, false), dragon);
    }
    level.sendParticles(
        legend ? ParticleTypes.END_ROD : ParticleTypes.ENCHANT,
        dragon.getX(),
        dragon.getEyeY(),
        dragon.getZ(),
        6,
        .65,
        .4,
        .65,
        .035);
  }

  InteractionResult learn(ServerPlayer player, DragonAnimal dragon, InteractionHand hand) {
    if (!dragon.trustsForCare(player, 90) || dragon.hungryForHunt()) {
      player.displayClientMessage(Component.translatable("elder.dragonous.trust"), true);
    } else if (!taught.add(player.getUUID())) {
      player.displayClientMessage(Component.translatable("elder.dragonous.taught"), true);
    } else {
      if (!player.getAbilities().instabuild) player.getItemInHand(hand).shrink(1);
      ModRewards.give(
          player,
          new net.minecraft.world.item.ItemStack(
              ModItems.ELDER_SEAL.get(),
              dragon.getGrowthStage() == DragonAnimal.LEGENDARY_STAGE ? 2 : 1));
      player.displayClientMessage(Component.translatable("elder.dragonous.gift"), false);
      dragon.playSound(SoundEvents.ENCHANTMENT_TABLE_USE, 1, 1);
      DragonProgress.award(player, "lesson");
    }
    return InteractionResult.CONSUME;
  }

  void save(CompoundTag tag) {
    if (elderTicks > 0) tag.putInt("ElderTicks", elderTicks);
    if (taught.isEmpty()) return;
    var list = new ListTag();
    taught.forEach(id -> list.add(NbtUtils.createUUID(id)));
    tag.put("Taught", list);
  }

  void load(CompoundTag tag, int stage) {
    elderTicks =
        stage >= DragonAnimal.ADULT_STAGE && stage < DragonAnimal.LEGENDARY_STAGE
            ? Mth.clamp(tag.getInt("ElderTicks"), 0, duration(stage) - 1)
            : 0;
    taught.clear();
    for (var id : tag.getList("Taught", Tag.TAG_INT_ARRAY)) {
      if (((net.minecraft.nbt.IntArrayTag) id).size() == 4) taught.add(NbtUtils.loadUUID(id));
    }
  }
}
