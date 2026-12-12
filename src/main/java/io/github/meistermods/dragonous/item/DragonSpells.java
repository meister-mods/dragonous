package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.HamletResident;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;

final class DragonSpells {
  private DragonSpells() {}

  private record Aim(BlockHitResult block, @Nullable EntityHitResult entity) {}

  private static Aim aim(ServerPlayer caster, int distance, boolean includeWater) {
    var level = caster.serverLevel();
    Vec3 from = caster.getEyePosition();
    Vec3 point = from.add(caster.getLookAngle().scale(distance));
    var fluid = includeWater ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE;
    var block = level.clip(new ClipContext(from, point, ClipContext.Block.COLLIDER, fluid, caster));
    var hit =
        ProjectileUtil.getEntityHitResult(
            level,
            caster,
            from,
            block.getLocation(),
            caster.getBoundingBox().expandTowards(point.subtract(from)).inflate(1),
            e ->
                e instanceof LivingEntity living
                    && living.isAlive()
                    && e.isPickable()
                    && !e.isSpectator()
                    && !caster.isPassengerOfSameVehicle(e));
    return new Aim(block, hit);
  }

  static boolean directBreath(ServerPlayer rider, DragonAnimal dragon) {
    var hit = aim(rider, DragonBreath.RANGE, false).entity();
    return DragonBreath.direct(
        rider,
        dragon,
        hit != null && hit.getEntity() instanceof LivingEntity target ? target : null);
  }

  static boolean cast(ServerPlayer caster, DragonBreath school, ItemStack off, boolean awakened) {
    var level = caster.serverLevel();
    var from = caster.getEyePosition();
    var aim = aim(caster, awakened ? 24 : 16, school == DragonBreath.ICE);
    var block = aim.block();
    var hit = aim.entity();
    Vec3 end = caster.position().add(0, 1, 0);
    if (school == DragonBreath.FIRE
        && (off.is(Tags.Items.RAW_MATERIALS) || off.is(Tags.Items.ORES))) {
      if (!smelt(caster, off)) return false;
    } else if (school == DragonBreath.POISON && off.is(Items.GLASS_BOTTLE)) {
      off.shrink(1);
      ModRewards.give(caster, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.POISON));
    } else if (hit != null && hit.getEntity() instanceof LivingEntity target) {
      if (!allowed(caster, target) || !strike(caster, target, school, awakened)) return false;
      end = hit.getLocation();
    } else if (school == DragonBreath.ICE && block.getType() == HitResult.Type.BLOCK) {
      if (!freeze(caster, block.getBlockPos(), awakened ? 2 : 1)) return false;
      end = block.getLocation();
    } else if (school == DragonBreath.FIRE) {
      if (!ward(caster, new MobEffectInstance(MobEffects.FIRE_RESISTANCE, awakened ? 600 : 300)))
        return false;
    } else if (school == DragonBreath.CURSE) {
      if (!ward(caster, new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, awakened ? 240 : 120)))
        return false;
    } else return false;
    int steps = Math.max(2, (int) Math.ceil(from.distanceTo(end) * 1.4));
    for (int i = 1; i <= steps; i++) {
      var pos = from.lerp(end, i / (double) steps);
      level.sendParticles(school.particle(), pos.x, pos.y, pos.z, 2, .06, .06, .06, .005);
    }
    level.sendParticles(school.particle(), end.x, end.y, end.z, 12, .35, .4, .35, .02);
    level.playSound(null, caster.blockPosition(), school.sound(), SoundSource.PLAYERS, .8F, 1.2F);
    return true;
  }

  private static boolean allowed(ServerPlayer caster, LivingEntity target) {
    if (target == caster
        || !target.isAlive()
        || target.isInvulnerable()
        || target.isSpectator()
        || caster.isAlliedTo(target)
        || target.isAlliedTo(caster)
        || !caster.canAttack(target)) return false;
    if (target instanceof Player other)
      return caster.server.isPvpAllowed() && !other.isCreative() && caster.canHarmPlayer(other);
    if (target instanceof OwnableEntity pet && caster.getUUID().equals(pet.getOwnerUUID()))
      return false;
    return !(target instanceof DragonAnimal dragon && dragon.trust(caster.getUUID()) >= 50);
  }

  private static boolean ward(ServerPlayer caster, MobEffectInstance effect) {
    var current = caster.getEffect(effect.getEffect());
    // A weaker effect can become a hidden fallback even when addEffect returns false.
    return (current == null || current.getAmplifier() <= effect.getAmplifier())
        && caster.addEffect(effect);
  }

  private static boolean strike(
      ServerPlayer caster, LivingEntity target, DragonBreath school, boolean awakened) {
    var source = caster.damageSources().indirectMagic(caster, caster);
    float damage =
        switch (school) {
          case FIRE -> 6;
          case ICE -> 5;
          case POISON -> 3;
          case CURSE -> 4;
        };
    float before = target.getHealth();
    if (!target.hurt(source, damage + (awakened ? 2 : 0))) return false;
    if (target.isAlive()) school.afflict(caster, target);
    if (school == DragonBreath.CURSE)
      caster.heal(Math.min(awakened ? 3 : 2, Math.max(0, before - target.getHealth()) * .5F));
    if (school != DragonBreath.POISON) return true;
    var level = caster.serverLevel();
    level.sendParticles(
        school.particle(), target.getX(), target.getY() + .5, target.getZ(), 48, 1.0, .4, 1.0, .01);
    for (var near :
        level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(2.5))) {
      if (near.distanceToSqr(target) > 6.25
          || (near != target && near instanceof HamletResident)
          || !allowed(caster, near)
          || !caster.hasLineOfSight(near)) continue;
      if (near == target || near.hurt(source, 2)) {
        if (near != target) school.afflict(caster, near);
        near.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80), caster);
      }
    }
    return true;
  }

  private static boolean smelt(ServerPlayer caster, ItemStack ingredient) {
    var level = caster.serverLevel();
    var input = new SimpleContainer(ingredient.copyWithCount(1));
    var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
    if (recipe.isEmpty()) return false;
    var result = recipe.get().assemble(input, level.registryAccess());
    if (result.isEmpty()) return false;
    ingredient.shrink(1);
    ModRewards.give(caster, result);
    return true;
  }

  private static boolean freeze(ServerPlayer caster, BlockPos center, int radius) {
    ServerLevel level = caster.serverLevel();
    var ice = Blocks.FROSTED_ICE.defaultBlockState();
    if (!level.getBlockState(center).is(Blocks.WATER) || !caster.getAbilities().mayBuild)
      return false;
    boolean changed = false;
    for (var cursor :
        BlockPos.betweenClosed(
            center.offset(-radius, 0, -radius), center.offset(radius, 0, radius))) {
      var pos = cursor.immutable();
      if (!level.hasChunkAt(pos)
          || !level.getWorldBorder().isWithinBounds(pos)
          || !level.mayInteract(caster, pos)
          || !level.getBlockState(pos).is(Blocks.WATER)
          || !level.getFluidState(pos).isSource()
          || !level.isEmptyBlock(pos.above())
          || !level.isUnobstructed(ice, pos, CollisionContext.empty())) continue;
      // The player placement event reads the proposed state from the world. Keep neighbors
      // and clients on the old state until the server accepts this particular ice block.
      var before = BlockSnapshot.create(level.dimension(), level, pos);
      if (!level.setBlock(pos, ice, Block.UPDATE_KNOWN_SHAPE)) continue;
      if (ForgeEventFactory.onBlockPlace(caster, before, Direction.UP)) {
        before.restore(true, false);
        continue;
      }
      if (!level.getBlockState(pos).is(Blocks.FROSTED_ICE)) continue;
      level.markAndNotifyBlock(
          pos,
          level.getChunkAt(pos),
          before.getReplacedBlock(),
          ice,
          Block.UPDATE_ALL,
          Block.UPDATE_LIMIT);
      level.scheduleTick(pos, Blocks.FROSTED_ICE, 60 + level.random.nextInt(61));
      changed = true;
    }
    return changed;
  }
}
