package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.frontier.Chronicle;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.nest.NestEggs;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.village.HamletIncident.Kind;
import io.github.meistermods.dragonous.village.HamletIncident.Route;
import java.util.Comparator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class HamletConflicts {
  private static final int DEFEND_TICKS = 400;

  public static boolean atPeace(HamletResident resident, DragonAnimal dragon) {
    var center = resident.hamlet();
    if (resident.patrolTarget() != null) return true;
    if (center == null || !(resident.level() instanceof ServerLevel level)) return false;
    if (dragon.respectsHamlet(center)) return true;
    var ledger = HamletLedger.get(level);
    var incident = ledger.live(dragon.getUUID(), level.getGameTime());
    if (incident != null && incident.center.equals(center) && incident.kind.attack()) return false;
    if (dragon.isAccompanying()
        && dragon.getTarget() == null
        && dragon.getHunger() > 6
        && incident == null) return true;
    return switch (ledger.community(resident).policy()) {
      case SHRINE -> true;
      case HAVEN -> dragon.getHunger() > 0;
      case SCHOLARS -> dragon.getGrowthStage() >= DragonAnimal.ANCIENT_STAGE;
      default -> false;
    };
  }

  /** Sightings use the loaded entity index. A board never requests its subject's chunk. */
  public static void survey(HamletResident resident) {
    var level = (ServerLevel) resident.level();
    var ledger = HamletLedger.get(level);
    var home = ledger.community(resident);
    long now = level.getGameTime();
    ledger.expire(home, now);
    if (now >= home.nextHost) {
      home.nextHost = now + 200;
      ledger.roads.tick(level, home, now);
    }
    var rescue = ledger.live(resident.getUUID(), now);
    if (rescue != null && rescue.kind == Kind.RESCUE && !resident.needsAid()) ledger.close(rescue);
    if (!resident.isHunter() && resident.occupation() != HamletOccupation.SHEPHERD) return;
    if (!home.center.closerToCenterThan(resident.position(), 44)) return;
    for (var dragon :
        level.getEntitiesOfClass(DragonAnimal.class, resident.getBoundingBox().inflate(48))) {
      if (!dragon.isAlive()
          || dragon.isVehicle()
          || dragon.getGrowthStage() < 4
          || ledger.live(dragon.getUUID(), now) != null
          || atPeace(resident, dragon)
          || !resident.hasLineOfSight(dragon)) continue;
      if (dragon.getGrowthStage() >= DragonAnimal.ANCIENT_STAGE)
        ledger.post(home, dragon, Kind.LEGEND, now);
      else if (horizontalDistanceSqr(home.center, dragon.getNest()) <= 64 * 64)
        ledger.post(home, dragon, Kind.BOUNDARY, now);
    }
  }

  @Nullable
  public static LivingEntity quarry(HamletResident hunter) {
    var level = (ServerLevel) hunter.level();
    var ledger = HamletLedger.get(level);
    for (var incident : ledger.community(hunter).notices) {
      if (incident.expires <= level.getGameTime() || incident.kind == Kind.RESCUE) continue;
      if (incident.guarding(level.getGameTime())
          && level.getEntity(incident.defender) instanceof ServerPlayer player
          && !player.isCreative()
          && !player.isSpectator()
          && player.isAlive()
          && hunter.canAttack(player)
          && hunter.distanceToSqr(player) <= 32 * 32
          && hunter.hasLineOfSight(player)) return player;
      if (incident.kind != Kind.BOUNDARY
          && level.getEntity(incident.subject) instanceof DragonAnimal dragon
          && dragon.isAlive()
          && inPursuitRange(hunter, dragon)
          && !atPeace(hunter, dragon)
          && hunter.hasLineOfSight(dragon)) return dragon;
    }
    return null;
  }

  public static boolean intervening(HamletResident hunter, Player player) {
    if (hunter.hamlet() == null || !(hunter.level() instanceof ServerLevel level)) return false;
    for (var incident : HamletLedger.get(level).community(hunter).notices)
      if (incident.expires > level.getGameTime()
          && incident.guarding(level.getGameTime())
          && player.getUUID().equals(incident.defender)) return true;
    return false;
  }

  public static boolean inPursuitRange(HamletResident resident, LivingEntity target) {
    double distance = resident.distanceToSqr(target);
    if (distance <= 32 * 32) return true;
    if (distance > 48 * 48
        || !resident.isHunter()
        || !(target instanceof DragonAnimal)
        || resident.hamlet() == null
        || !(resident.level() instanceof ServerLevel level)) return false;
    var ledger = HamletLedger.get(level);
    var notice = ledger.live(target.getUUID(), level.getGameTime());
    return notice != null
        && notice.center.equals(resident.hamlet())
        && notice.kind.attack()
        && ledger.community(resident).policy() == HamletPolicy.HUNTERS
        && notice.center.closerToCenterThan(target.position(), 64)
        && level.hasChunksAt(
            Math.min(resident.getBlockX(), target.getBlockX()),
            Math.min(resident.getBlockZ(), target.getBlockZ()),
            Math.max(resident.getBlockX(), target.getBlockX()),
            Math.max(resident.getBlockZ(), target.getBlockZ()));
  }

  public static boolean livestock(LivingEntity animal) {
    return animal instanceof Cow
        || animal instanceof Sheep
        || animal instanceof Chicken
        || animal instanceof Pig
        || animal instanceof Goat;
  }

  private static void reportHerdLoss(ServerLevel level, LivingEntity animal, DragonAnimal dragon) {
    var witnesses =
        level.getEntitiesOfClass(
            HamletResident.class,
            animal.getBoundingBox().inflate(24),
            witness ->
                witness.hamlet() != null
                    && witness.isAlive()
                    && !witness.isBaby()
                    && !witness.isSleeping()
                    && witness.distanceToSqr(animal) <= 24 * 24
                    && witness.distanceToSqr(dragon) <= 32 * 32
                    && witness.hamlet().distSqr(animal.blockPosition()) <= 36 * 36
                    && witness.hasLineOfSight(animal)
                    && witness.hasLineOfSight(dragon));
    var nearest =
        witnesses.stream()
            .min(Comparator.comparingDouble(w -> w.distanceToSqr(animal)))
            .orElse(null);
    if (nearest == null) return;
    var ledger = HamletLedger.get(level);
    var home = ledger.community(nearest);
    dragon.breachTreaty(home.center);
    ledger.post(home, dragon, Kind.LIVESTOCK, level.getGameTime());
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void injury(LivingDamageEvent event) {
    if (event.getAmount() <= 0 || !(event.getEntity().level() instanceof ServerLevel level)) return;
    if (event.getEntity() instanceof HamletResident resident
        && resident.patrolTarget() == null
        && event.getSource().getEntity() instanceof DragonAnimal dragon) {
      var ledger = HamletLedger.get(level);
      var home = ledger.community(resident);
      long now = level.getGameTime();
      dragon.breachTreaty(home.center);
      ledger.post(home, dragon, Kind.RAID, now);
      float remaining = resident.getHealth() - event.getAmount();
      if (resident.isHunter()
          && remaining > 0
          && remaining <= resident.getMaxHealth() / 2
          && resident.aidAvailable()) ledger.post(home, resident, Kind.RESCUE, now);
    }
    if (event.getEntity() instanceof DragonAnimal dragon
        && event.getSource().getEntity() instanceof ServerPlayer player) {
      var incident = HamletLedger.get(level).live(dragon.getUUID(), level.getGameTime());
      if (incident != null && player.getUUID().equals(incident.defender)) incident.stopGuarding();
    }
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void death(LivingDeathEvent event) {
    if (!(event.getEntity().level() instanceof ServerLevel level)) return;
    if (event.getEntity() instanceof HamletResident resident) {
      if (resident.patrolTarget() != null) {
        TownWorks.defended(level, resident, event.getSource().getEntity());
        return;
      }
      var ledger = HamletLedger.get(level);
      var aid = ledger.live(resident.getUUID(), level.getGameTime());
      if (aid != null) ledger.close(aid);
      if (event.getSource().getEntity() instanceof DragonAnimal dragon) {
        var home = ledger.community(resident);
        var relative =
            level
                .getEntitiesOfClass(
                    HamletResident.class,
                    new AABB(home.center).inflate(48),
                    other -> other.isAlive() && !other.isBaby() && resident.isFamilyOf(other))
                .stream()
                .min(Comparator.comparingDouble(other -> other.distanceToSqr(resident)))
                .orElse(null);
        var incident =
            ledger.post(
                home, dragon, relative == null ? Kind.LOSS : Kind.VENGEANCE, level.getGameTime());
        if (incident != null && relative != null && incident.bereaved == null)
          incident.bereaved = relative.getUUID();
        ledger.lostResident(home);
      }
    } else if (livestock(event.getEntity())
        && event.getSource().getEntity() instanceof DragonAnimal attacker) {
      reportHerdLoss(level, event.getEntity(), attacker);
    } else if (event.getEntity() instanceof DragonAnimal dragon) {
      for (var world : level.getServer().getAllLevels()) {
        var ledger = HamletLedger.get(world);
        var incident = ledger.live(dragon.getUUID(), world.getGameTime());
        if (incident == null) continue;
        if (world == level
            && event.getSource().getEntity() instanceof ServerPlayer slayer
            && pledged(incident, slayer, Route.HUNT)) {
          complete(slayer, incident, Route.HUNT);
        } else if (world == level
            && event.getSource().getEntity() instanceof HamletResident hunter
            && hunter.isHunter()
            && incident.center.equals(hunter.hamlet())
            && incident.kind.allows(Route.HUNT)) {
          if (ledger.resolve(incident, Route.HUNT)) notifyOthers(level, incident, null, Route.HUNT);
        } else if (ledger.close(incident)) notifyOthers(world, incident, null, null);
      }
    }
  }

  private static boolean pledged(
      @Nullable HamletIncident incident, ServerPlayer player, Route route) {
    return incident != null
        && incident.pledges.get(player.getUUID()) == route
        && !player.isSpectator();
  }

  @Nullable
  private static HamletIncident subject(ServerPlayer player, LivingEntity target) {
    return HamletLedger.get(player.serverLevel())
        .live(target.getUUID(), player.serverLevel().getGameTime());
  }

  public static void fed(ServerPlayer player, DragonAnimal dragon) {
    if (pledged(subject(player, dragon), player, Route.MOVE)) dragon.pacify(null);
  }

  private static double horizontalDistanceSqr(BlockPos a, BlockPos b) {
    double x = a.getX() - b.getX(), z = a.getZ() - b.getZ();
    return x * x + z * z;
  }

  public static void relocated(ServerPlayer player, DragonAnimal dragon, BlockPos previous) {
    var incident = subject(player, dragon);
    if (incident == null || previous.equals(dragon.getNest())) return;
    if (horizontalDistanceSqr(incident.center, dragon.getNest()) < 96 * 96) {
      if (pledged(incident, player, Route.MOVE)) message(player, "too_close");
      return;
    }
    if (pledged(incident, player, Route.MOVE)) {
      dragon.pacify(incident.center);
      complete(player, incident, Route.MOVE);
    } else if (HamletLedger.get(player.serverLevel()).close(incident))
      notifyOthers(player.serverLevel(), incident, null, null);
  }

  @SubscribeEvent
  public static void intervene(PlayerInteractEvent.EntityInteract event) {
    var player = event.getEntity();
    var item = event.getItemStack();
    if (!player.isAlive()
        || player.isSpectator()
        || !event.getTarget().isAlive()
        || !player.canReach(event.getTarget(), 0)
        || !player.hasLineOfSight(event.getTarget())) return;
    if (event.getTarget() instanceof DragonAnimal dragon && item.is(Items.GOLDEN_APPLE)) {
      if (player instanceof ServerPlayer server) offerPeace(server, dragon, item);
    } else if (event.getTarget() instanceof HamletResident hunter
        && hunter.isHunter()
        && item.is(Items.POTION)
        && (PotionUtils.getPotion(item) == Potions.HEALING
            || PotionUtils.getPotion(item) == Potions.STRONG_HEALING)) {
      if (player instanceof ServerPlayer server) {
        var incident = subject(server, hunter);
        if (pledged(incident, server, Route.AID)
            && hunter.needsAid()
            && hunter.canDiscussIncident(server)) {
          float health = hunter.getHealth();
          hunter.heal(PotionUtils.getPotion(item) == Potions.HEALING ? 6 : 12);
          if (hunter.getHealth() > health) {
            hunter.rescued();
            if (!player.getAbilities().instabuild)
              player.setItemInHand(
                  event.getHand(),
                  ItemUtils.createFilledResult(item, player, new ItemStack(Items.GLASS_BOTTLE)));
            complete(server, incident, Route.AID);
          }
        } else message(server, "no_aid");
      }
    } else return;
    event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
    event.setCanceled(true);
  }

  private static void offerPeace(ServerPlayer player, DragonAnimal dragon, ItemStack item) {
    var incident = subject(player, dragon);
    if (incident == null
        || NestEggs.isWanted(dragon, player)
        || DragonReputation.get(player.server).score(player.getUUID())
            <= DragonAnimal.ATTACK_ON_SIGHT
        || incident.guarding(player.serverLevel().getGameTime())
        || !incident.center.closerToCenterThan(dragon.position(), 64)) {
      message(player, "refused");
      return;
    }
    if (pledged(incident, player, Route.DEFEND)) {
      incident.defender = player.getUUID();
      incident.lastGuard = player.serverLevel().getGameTime();
      message(player, "guard_start");
    } else if (pledged(incident, player, Route.MOVE)) {
      message(player, "truce");
    } else {
      message(player, "refused");
      return;
    }
    dragon.acceptPeaceOffering();
    if (!player.getAbilities().instabuild) item.shrink(1);
  }

  public static void guard(ServerLevel level, DragonAnimal dragon) {
    long now = level.getGameTime();
    var incident = HamletLedger.get(level).live(dragon.getUUID(), now);
    if (incident == null || incident.defender == null) return;
    if (!(level.getEntity(incident.defender) instanceof ServerPlayer player)
        || !player.isAlive()
        || !pledged(incident, player, Route.DEFEND)
        || player.distanceToSqr(dragon) > 12 * 12
        || now - incident.lastGuard > 20
        || NestEggs.isWanted(dragon, player)) {
      incident.stopGuarding();
      return;
    }
    incident.guardedTicks += (int) Math.max(0, now - incident.lastGuard);
    incident.lastGuard = now;
    player.displayClientMessage(
        Component.translatable(
            "hamlet.dragonous.guarding",
            Math.max(0, (DEFEND_TICKS - incident.guardedTicks + 19) / 20)),
        true);
    level.sendParticles(
        ParticleTypes.HAPPY_VILLAGER,
        dragon.getX(),
        dragon.getEyeY(),
        dragon.getZ(),
        3,
        0.3,
        0.2,
        0.3,
        0);
    if (incident.guardedTicks >= DEFEND_TICKS) {
      dragon.pacify(incident.center);
      complete(player, incident, Route.DEFEND);
    }
  }

  private static void complete(ServerPlayer player, HamletIncident incident, Route route) {
    var level = player.serverLevel();
    var ledger = HamletLedger.get(level);
    if (!ledger.resolve(incident, route)) return;
    Chronicle.record(
        level,
        incident.center,
        switch (route) {
          case HUNT -> Chronicle.Event.HUNT;
          case DEFEND, MOVE -> Chronicle.Event.TREATY;
          case AID -> Chronicle.Event.RESCUE;
        });
    ledger.roads.outcome(level, ledger.at(incident.center), route);
    notifyOthers(level, incident, player, route);
    for (var resident :
        level.getEntitiesOfClass(HamletResident.class, new AABB(incident.center).inflate(48))) {
      if (!incident.center.equals(resident.hamlet()) || !resident.isAlive()) continue;
      if (resident.getUUID().equals(incident.bereaved)) {
        if (route == Route.HUNT)
          resident.getGossips().add(player.getUUID(), GossipType.MINOR_POSITIVE, 10);
        if (route == Route.DEFEND)
          resident.getGossips().add(player.getUUID(), GossipType.MINOR_NEGATIVE, 10);
      }
      if (route == Route.DEFEND) {
        if (resident.isHunter())
          resident.getGossips().add(player.getUUID(), GossipType.MINOR_NEGATIVE, 15);
      } else level.onReputationEvent(ReputationEventType.TRADE, player, resident);
    }
    var reward = route.reward(incident.kind, incident.stage);
    var notice =
        Component.translatable(
            "hamlet.dragonous.completed",
            route.label(),
            reward.getCount(),
            reward.getHoverName(),
            route.affinity);
    DragonReputation.get(player.server).adjust(player.getUUID(), route.affinity);
    ModRewards.give(player, reward);
    DragonProgress.award(player, route.id());
    player.displayClientMessage(notice, false);
  }

  private static void message(ServerPlayer player, String key) {
    player.displayClientMessage(Component.translatable("hamlet.dragonous." + key), true);
  }

  private static void notifyOthers(
      ServerLevel level,
      HamletIncident incident,
      @Nullable ServerPlayer winner,
      @Nullable Route route) {
    for (var id : incident.pledges.keySet()) {
      var viewer = level.getServer().getPlayerList().getPlayer(id);
      if (viewer == null || viewer == winner) continue;
      var code = MenuNumbers.displayId(MenuNumbers.fieldId(incident.subject));
      viewer.displayClientMessage(
          route == null
              ? Component.translatable("hamlet.dragonous.ended", code)
              : Component.translatable("hamlet.dragonous.resolved", code, route.label()),
          false);
    }
  }

  private HamletConflicts() {}
}
