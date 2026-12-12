package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** One short-lived, non-transferable commission on a particular missing egg. */
public final class NestRecovery {
  public enum Status {
    QUIET,
    WARY,
    BUSY,
    OPEN,
    CARRY,
    WAIT
  }

  public record Listing(UUID egg, Status status, int minutes, @Nullable BlockPos placed) {}

  private static boolean eligible(DragonAnimal dragon, ServerPlayer player) {
    return dragon.family().knowsHome()
        && dragon.isAlive()
        && player.isAlive()
        && !player.isSpectator()
        && dragon.level() == player.level()
        && dragon.trust(player.getUUID()) >= 50
        && dragon.getTarget() != player
        && !NestEggs.isWanted(dragon, player)
        && DragonReputation.get(player.server).score(player.getUUID())
            > DragonAnimal.ATTACK_ON_SIGHT;
  }

  @Nullable
  public static Listing request(DragonAnimal dragon, ServerPlayer player) {
    var home = GlobalPos.of(dragon.level().dimension(), dragon.getNest());
    var history = NestHistory.get(player.server);
    var cases = history.cases(home);
    if (cases.isEmpty()) return null;
    long now = player.serverLevel().getGameTime();
    var next =
        cases.entrySet().stream()
            .filter(
                e ->
                    e.getValue().away
                        && !e.getValue().hatched
                        && !e.getValue().thieves.isEmpty()
                        && (!home.equals(e.getValue().placed) || e.getValue().delivered))
            .min(
                java.util.Comparator.<Map.Entry<UUID, NestHistory.Missing>>comparingInt(
                        e -> {
                          var m = e.getValue();
                          if (!m.assigned(now)) return 1;
                          return player.getUUID().equals(m.courier) ? 0 : 2;
                        })
                    .thenComparing(Map.Entry::getKey))
            .orElse(null);
    if (next == null) return null;
    var missing = next.getValue();
    boolean mine = missing.assigned(now) && player.getUUID().equals(missing.courier);
    Status state =
        mine
            ? (missing.delivered ? Status.WAIT : Status.CARRY)
            : !eligible(dragon, player)
                ? Status.WARY
                : missing.assigned(now) ? Status.BUSY : Status.OPEN;
    // Never disclose a player, container, or another dimension's location.
    var at = missing.placed;
    var trail =
        mine
                && at != null
                && at.dimension().equals(home.dimension())
                && at.pos().distSqr(home.pos()) <= 128 * 128
            ? at.pos()
            : null;
    return new Listing(
        next.getKey(), state, mine ? (int) Math.ceil((missing.due - now) / 1200D) : 0, trail);
  }

  public static boolean accept(DragonAnimal dragon, ServerPlayer player, UUID id) {
    var listing = request(dragon, player);
    if (listing == null
        || listing.status != Status.OPEN
        || !listing.egg.equals(id)
        || !player.canReach(dragon, 0)
        || !player.hasLineOfSight(dragon)) return false;
    var home = GlobalPos.of(dragon.level().dimension(), dragon.getNest());
    var history = NestHistory.get(player.server);
    var missing = history.cases(home).get(id);
    missing.courier = player.getUUID();
    missing.due = player.serverLevel().getGameTime() + 24000;
    missing.delivered = false;
    history.setDirty();
    player.displayClientMessage(
        Component.translatable(
            "egg.dragonous.recovery.accepted",
            MenuNumbers.displayId(MenuNumbers.fieldId(id)),
            home.pos().toShortString()),
        false);
    return true;
  }

  @Nullable
  private static NestHistory.Missing assignment(ServerPlayer player, NestEgg egg) {
    if (!egg.wild()) return null;
    var missing = NestHistory.get(player.server).cases(egg.home()).get(egg.id());
    if (missing == null
        || !missing.assigned(player.serverLevel().getGameTime())
        || !player.getUUID().equals(missing.courier)
        || missing.thieves.containsKey(player.getUUID())) return null;
    return missing;
  }

  static NestEgg pickup(ServerPlayer player, NestClutch clutch, NestEgg uppermost) {
    for (var egg : clutch.eggs) if (assignment(player, egg) != null) return egg;
    return uppermost;
  }

  static boolean transport(ServerPlayer player, NestEgg egg) {
    var missing = assignment(player, egg);
    if (missing == null) return false;
    if (missing.placed != null || missing.delivered) {
      missing.placed = null;
      missing.delivered = false;
      NestHistory.get(player.server).setDirty();
    }
    return true;
  }

  static boolean mayPlace(ServerPlayer player, NestEgg egg, GlobalPos at) {
    if (assignment(player, egg) == null || egg.home().equals(at)) return true;
    player.displayClientMessage(
        Component.translatable("egg.dragonous.recovery.wrong", egg.home().pos().toShortString()),
        true);
    return false;
  }

  static void placed(ServerPlayer player, NestEgg egg, GlobalPos at) {
    var missing = assignment(player, egg);
    if (missing == null || !at.equals(egg.home())) return;
    missing.delivered = true;
    NestHistory.get(player.server).setDirty();
    player.displayClientMessage(Component.translatable("egg.dragonous.recovery.wait"), true);
  }

  static boolean awaitingFamily(ServerLevel level, NestEgg egg) {
    if (!egg.wild()) return false;
    var missing = NestHistory.get(level.getServer()).cases(egg.home()).get(egg.id());
    return missing != null && missing.delivered && missing.assigned(level.getGameTime());
  }

  static void confirm(ServerLevel level, NestEgg egg) {
    var history = NestHistory.get(level.getServer());
    var missing = history.cases(egg.home()).get(egg.id());
    UUID courier = awaitingFamily(level, egg) ? missing.courier : null;
    history.recovered(egg);
    if (courier == null
        || !(level.getEntity(courier) instanceof ServerPlayer player)
        || !player.isAlive()
        || player.isSpectator()
        || !egg.home().pos().closerToCenterThan(player.position(), 32)) return;
    DragonReputation.get(player.server).adjust(courier, 8);
    ModRewards.give(player, new ItemStack(ModItems.MANA_CRYSTAL.get()));
    DragonProgress.award(player, "recovery");
    player.displayClientMessage(Component.translatable("egg.dragonous.recovery.completed"), false);
  }

  private NestRecovery() {}
}
