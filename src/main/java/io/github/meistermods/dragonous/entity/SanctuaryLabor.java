package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.frontier.Survey;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.sanctuary.Sanctuary;
import java.util.Comparator;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;

final class SanctuaryLabor {
  private SanctuaryLabor() {}

  /** Simulate a complete conversion before removing input, including any returned container. */
  static boolean consume(Sanctuary post, Predicate<ItemStack> match, ItemStack... results) {
    var supplies = post.supplies();
    for (int i = 0; i < supplies.getContainerSize(); i++) {
      if (!match.test(supplies.getItem(i))) continue;
      var copy = new SimpleContainer(supplies.getContainerSize());
      for (int k = 0; k < copy.getContainerSize(); k++) copy.setItem(k, supplies.getItem(k).copy());
      copy.removeItem(i, 1);
      boolean fits = true;
      for (var result : results)
        if (!copy.addItem(result.copy()).isEmpty()) {
          fits = false;
          break;
        }
      if (!fits) continue;
      for (int k = 0; k < copy.getContainerSize(); k++) supplies.setItem(k, copy.getItem(k));
      return true;
    }
    return false;
  }

  static boolean available(DragonAnimal d, ServerPlayer owner, Sanctuary post, BlockPos table) {
    return switch (d.getSpecies()) {
      case SKY_DRAGON, DRAKE -> true;
      case WYVERN -> quarry(d, owner.serverLevel(), post) != null;
      case DRAGON -> {
        var school = DragonBreath.forNest(owner.serverLevel(), d.getNest());
        yield post.supplies()
            .hasAnyMatching(
                s ->
                    switch (school) {
                      case FIRE ->
                          s.is(Items.RAW_COPPER) || s.is(Items.RAW_IRON) || s.is(Items.RAW_GOLD);
                      case ICE -> s.is(Items.WATER_BUCKET);
                      case POISON -> s.is(Items.GLASS_BOTTLE);
                      case CURSE -> s.is(Items.AMETHYST_SHARD);
                    });
      }
    };
  }

  static boolean perform(DragonAnimal d, ServerPlayer owner, Sanctuary post, BlockPos table) {
    var world = owner.serverLevel();
    switch (d.getSpecies()) {
      case DRAKE -> {
        return drake(d, owner, table);
      }
      case WYVERN -> {
        var prey = quarry(d, world, post);
        if (prey == null) return false;
        d.setTarget(prey);
        return d.getTarget() == prey;
      }
      case SKY_DRAGON -> {
        var seen = Survey.get(world);
        int count = 0;
        var range = new AABB(post.getBlockPos()).inflate(80);
        for (var resident : world.getEntitiesOfClass(HamletResident.class, range)) {
          var home = resident.hamlet();
          if (home != null
              && home.closerThan(table, 100)
              && seen.pin(owner.getUUID(), Survey.Site.HAMLET, home)) count++;
        }
        for (var dragon : world.getEntitiesOfClass(DragonAnimal.class, range)) {
          if (dragon.getNest().closerThan(table, 80)
              && !post.resident(dragon)
              && seen.pin(owner.getUUID(), Survey.Site.NEST, dragon.getNest())) count++;
        }
        owner.displayClientMessage(Sanctuary.text("scout", count), false);
        owner.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 0), d);
        return true;
      }
      case DRAGON -> {
        return switch (DragonBreath.forNest(world, d.getNest())) {
          case FIRE ->
              consume(post, s -> s.is(Items.RAW_IRON), new ItemStack(Items.IRON_INGOT))
                  || consume(post, s -> s.is(Items.RAW_GOLD), new ItemStack(Items.GOLD_INGOT))
                  || consume(post, s -> s.is(Items.RAW_COPPER), new ItemStack(Items.COPPER_INGOT));
          case ICE ->
              consume(
                  post,
                  s -> s.is(Items.WATER_BUCKET),
                  new ItemStack(Items.BUCKET),
                  new ItemStack(Items.ICE));
          case POISON ->
              consume(
                  post,
                  s -> s.is(Items.GLASS_BOTTLE),
                  PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.POISON));
          case CURSE -> {
            if (!consume(post, s -> s.is(Items.AMETHYST_SHARD))) yield false;
            owner.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 1200, 0), d);
            for (var ally :
                world.getEntitiesOfClass(
                    DragonAnimal.class,
                    new AABB(post.getBlockPos()).inflate(Sanctuary.RADIUS),
                    post::resident))
              ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 1200, 0), d);
            yield true;
          }
        };
      }
    }
    return false;
  }

  @Nullable
  private static LivingEntity quarry(DragonAnimal dragon, ServerLevel world, Sanctuary post) {
    return world
        .getEntitiesOfClass(
            LivingEntity.class,
            new AABB(post.getBlockPos()).inflate(20),
            e ->
                e instanceof Enemy
                    && e.isAlive()
                    && !e.hasCustomName()
                    && !e.isAlliedTo(dragon)
                    && !(e instanceof Creeper)
                    && dragon.canAttack(e)
                    && dragon.hasLineOfSight(e))
        .stream()
        .min(Comparator.comparingDouble(e -> e.distanceToSqr(dragon)))
        .orElse(null);
  }

  static boolean readyForLaunch(ServerPlayer owner, BlockPos pad) {
    return pad.above().equals(owner.blockPosition())
        && owner.onGround()
        && !owner.isPassenger()
        && !owner.isShiftKeyDown()
        && !owner.hasEffect(MobEffects.SLOW_FALLING)
        && owner.level().canSeeSky(pad.above());
  }

  static boolean launch(ServerPlayer owner, BlockPos pad) {
    if (!readyForLaunch(owner, pad)
        || !owner.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 500))) return false;
    owner.setDeltaMovement(owner.getDeltaMovement().add(0, 1.2, 0));
    owner.hurtMarked = true;
    return true;
  }

  /** A single marked workpiece. All neighbouring blocks and all inventories are out of bounds. */
  private static boolean drake(DragonAnimal d, ServerPlayer owner, BlockPos table) {
    var world = owner.serverLevel();
    var pos = table.above();
    var state = world.getBlockState(pos);
    if (state.isAir()) return prospect(owner, table);
    var tool = Drake.harvestTool(state);
    if (tool == null
        || state.hasBlockEntity()
        || !state.getFluidState().isEmpty()
        || !(state.is(BlockTags.BASE_STONE_OVERWORLD)
            || state.is(BlockTags.LOGS)
            || state.is(BlockTags.DIRT)
            || state.is(BlockTags.SAND)
            || state.is(Tags.Blocks.ORES)
            || state.is(Blocks.GRAVEL)
            || state.is(Blocks.COBBLESTONE))
        || Drake.breakChance(state, world, pos, tool) <= 0
        || !owner.mayBuild()
        || !world.mayInteract(owner, pos)
        || !world.getWorldBorder().isWithinBounds(pos)
        || !state.canEntityDestroy(world, pos, d)
        || !ForgeEventFactory.getMobGriefingEvent(world, d)
        || !ForgeEventFactory.onEntityDestroyBlock(d, pos, state)
        || MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(world, pos, state, owner))
        || world.getBlockState(pos) != state
        || !world.getBlockState(table).is(Blocks.SMITHING_TABLE)
        || !world.destroyBlock(pos, false, d)) return false;
    Block.dropResources(state, world, pos, null, d, tool.copy());
    return true;
  }

  private static boolean prospect(ServerPlayer owner, BlockPos table) {
    var world = owner.serverLevel();
    for (var p : BlockPos.withinManhattan(table.below(5), 6, 5, 6)) {
      if (p.getY() >= table.getY() || !world.hasChunkAt(p)) continue;
      var s = world.getBlockState(p);
      if (s.is(Tags.Blocks.ORES)
          || s.is(ModItems.MANA_GEODE.get())
          || s.is(ModItems.FOSSIL_BED.get())) {
        owner.displayClientMessage(
            Sanctuary.text("ore", s.getBlock().getName(), p.getX(), p.getY(), p.getZ()), false);
        return true;
      }
    }
    owner.displayClientMessage(Sanctuary.text("barren"), true);
    return false;
  }
}
