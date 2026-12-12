package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.HamletResident;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingUseTotemEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class ResidentRelations {
  private static final int WITNESS_RADIUS = 16;

  public static boolean differentCultures(Villager a, Villager b) {
    return (a instanceof HamletResident && b.getType() == EntityType.VILLAGER)
        || (b instanceof HamletResident && a.getType() == EntityType.VILLAGER);
  }

  /** Residents recognise an invading patrol and do not inherit its hostile view of defenders. */
  public static boolean invading(Villager soldier, Villager local) {
    return soldier instanceof HamletResident patrol
        && patrol.patrolTarget() != null
        && local instanceof HamletResident resident
        && patrol.patrolTarget().equals(resident.hamlet())
        && TownWorks.atWar(patrol);
  }

  // The vanilla conversation behavior searches specifically for minecraft:villager.
  public static void socialize(ServerLevel level, HamletResident resident) {
    if ((resident.tickCount + resident.getId()) % 80 != 0
        || resident.patrolTarget() != null
        || resident.isSleeping()
        || resident.isTrading()) return;
    var neighbors =
        level.getEntitiesOfClass(
            HamletResident.class,
            resident.getBoundingBox().inflate(3),
            other ->
                other != resident
                    && other.patrolTarget() == null
                    && other.isAlive()
                    && !other.isSleeping()
                    && !other.isTrading()
                    && other.getTarget() == null
                    && resident.distanceToSqr(other) <= 9
                    && resident.hasLineOfSight(other));
    if (!neighbors.isEmpty()) {
      resident.gossip(
          level,
          neighbors.get(resident.getRandom().nextInt(neighbors.size())),
          level.getGameTime());
    }
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void onDamage(LivingDamageEvent event) {
    if (event.getAmount() > 0 && event.getAmount() < event.getEntity().getHealth())
      notifyWitnesses(event.getEntity(), event.getSource(), ReputationEventType.VILLAGER_HURT);
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void onTotem(LivingUseTotemEvent event) {
    notifyWitnesses(event.getEntity(), event.getSource(), ReputationEventType.VILLAGER_HURT);
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void onDeath(LivingDeathEvent event) {
    notifyWitnesses(event.getEntity(), event.getSource(), ReputationEventType.VILLAGER_KILLED);
  }

  private static void notifyWitnesses(
      LivingEntity target, DamageSource damage, ReputationEventType event) {
    if (!(target instanceof Villager victim)
        || !(damage.getEntity() instanceof ServerPlayer attacker)
        || !(victim.level() instanceof ServerLevel level)
        || attacker.level() != level
        || !(victim instanceof HamletResident || victim.getType() == EntityType.VILLAGER)) return;
    for (var witness :
        level.getEntitiesOfClass(
            Villager.class,
            victim.getBoundingBox().inflate(WITNESS_RADIUS),
            other -> differentCultures(victim, other) && other.isAlive() && !other.isSleeping())) {
      if (witness.distanceToSqr(victim) <= WITNESS_RADIUS * WITNESS_RADIUS
          && witness.hasLineOfSight(victim)
          && witness.hasLineOfSight(attacker)) {
        level.onReputationEvent(event, attacker, witness);
      }
    }
  }

  private ResidentRelations() {}
}
