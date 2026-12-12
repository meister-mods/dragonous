package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.item.DragonBook;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.nest.DragonLineage;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** An invitation to show one recorded offspring. The book only identifies the candidate. */
public enum BreedingExhibit {
  NO_BOOK,
  AWAY,
  UNKNOWN,
  EXHIBITED,
  DISPUTED,
  UNREADY,
  SCORE_MISS,
  READY;

  public Component hint() {
    return Component.translatable("hamlet.dragonous.exhibit." + name().toLowerCase(Locale.ROOT));
  }

  @Nullable
  static DragonAnimal candidate(ServerPlayer player) {
    UUID id = DragonBook.selectedMate(player.getOffhandItem());
    if (id == null || !(player.serverLevel().getEntity(id) instanceof DragonAnimal dragon))
      return null;
    return dragon;
  }

  static BreedingExhibit check(
      ServerPlayer player,
      HamletResident host,
      HamletLedger.Hamlet village,
      @Nullable DragonAnimal dragon) {
    if (DragonBook.selectedMate(player.getOffhandItem()) == null) return NO_BOOK;
    if (dragon == null
        || !dragon.isAlive()
        || dragon.distanceToSqr(host) > 16 * 16
        || !village.center.closerToCenterThan(host.position(), 44)) return AWAY;
    if (dragon.family().mother() == null || dragon.family().father() == null) return UNKNOWN;
    if (DragonLineage.get(player.server).exhibited(dragon.getUUID())) return EXHIBITED;
    if (HamletLedger.get(player.serverLevel())
            .live(dragon.getUUID(), player.serverLevel().getGameTime())
        != null) return DISPUTED;
    if (!host.canGiveWork(player)
        || dragon.getGrowthStage() < DragonAnimal.ADULT_STAGE
        || !dragon.canSettleWith(player)
        || dragon.getHunger() <= 6
        || !dragon.trustsForCare(player, dragon.getPersonality().ridingTrust())) return UNREADY;
    return village
            .policy()
            .acceptsScore(dragon.getPersonality().value(village.policy().preferredTrait()))
        ? READY
        : SCORE_MISS;
  }

  static boolean present(ServerPlayer player, HamletResident host, HamletLedger.Hamlet village) {
    var dragon = candidate(player);
    if (dragon == null
        || check(player, host, village, dragon) != READY
        || !DragonLineage.get(player.server).exhibit(dragon)) return false;
    dragon.pacify(village.center);
    HamletLedger.get(player.serverLevel()).supply(host);
    player.serverLevel().onReputationEvent(ReputationEventType.TRADE, player, host);
    DragonReputation.get(player.server).adjust(player.getUUID(), 3);
    ModRewards.give(player, new ItemStack(Items.EMERALD, 8));
    DragonProgress.award(player, "exhibit");
    player.displayClientMessage(
        Component.translatable("hamlet.dragonous.exhibit.signed", dragon.getDisplayName()), false);
    return true;
  }
}
