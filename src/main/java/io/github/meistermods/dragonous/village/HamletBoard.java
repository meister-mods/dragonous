package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.village.HamletIncident.Kind;
import io.github.meistermods.dragonous.village.HamletIncident.Route;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

/** One reader's view. A resolved notice stays closed until the reader selects another. */
public final class HamletBoard {
  public static final int PREVIOUS = 3, NEXT = 4, EXHIBIT = 5, WITHDRAW = 6, PLEDGE = 7;
  private static final int QUOTE = 32;
  private static final int POLICY = 0,
      OUTLOOK = 1,
      PRICE = 2,
      STOCK = 3,
      ELIGIBLE = 4,
      PAGE = 5,
      PAGES = 6,
      KIND = 7,
      ID = 8,
      X = 10,
      Z = 12,
      Y = 14,
      SPECIES = 15,
      STAGE = 16,
      MINUTES = 17,
      JOINED = 18,
      RAIDS = 19,
      LOSSES = 20,
      TREATIES = 21,
      HUNTS = 22,
      CENTER_X = 23,
      CENTER_Z = 25,
      EMERALDS = 27,
      SHOW_STATE = 28,
      SHOW_SCORE = 29,
      SHOW_ID = 30;
  final MenuNumbers data = new MenuNumbers(SHOW_ID + 2);
  @Nullable private HamletIncident selected;

  void refresh(ServerPlayer player, HamletResident resident) {
    var level = player.serverLevel();
    long now = level.getGameTime();
    var ledger = HamletLedger.get(level);
    var home = ledger.community(resident);
    ledger.expire(home, now);
    data.set(POLICY, home.policy().ordinal());
    data.set(PRICE, home.price());
    data.set(STOCK, home.stock());
    data.set(EMERALDS, player.getInventory().countItem(Items.EMERALD));
    data.set(OUTLOOK, home.outlook());
    data.set(ELIGIBLE, resident.canDiscussIncident(player) ? 1 : 0);
    data.set(PAGES, home.notices.size());
    data.set(RAIDS, Math.min(home.raids, 32767));
    data.set(LOSSES, Math.min(home.deaths, 32767));
    data.set(TREATIES, Math.min(home.treaties, 32767));
    data.set(HUNTS, Math.min(home.hunts, 32767));
    data.setInt(CENTER_X, home.center.getX());
    data.setInt(CENTER_Z, home.center.getZ());
    var candidate = BreedingExhibit.candidate(player);
    var status = BreedingExhibit.check(player, resident, home, candidate);
    data.set(SHOW_STATE, status.ordinal());
    boolean visible = candidate != null && status != BreedingExhibit.AWAY;
    data.set(
        SHOW_SCORE,
        visible ? candidate.getPersonality().value(home.policy().preferredTrait()) : -1);
    data.setInt(SHOW_ID, visible ? MenuNumbers.fieldId(candidate.getUUID()) : 0);
    if (selected == null && !home.notices.isEmpty()) {
      selected =
          home.notices.stream()
              .filter(n -> n.pledges.containsKey(player.getUUID()))
              .findFirst()
              .orElse(home.notices.get(0));
    }
    int index = home.notices.indexOf(selected);
    data.set(PAGE, index + 1);
    if (index < 0) {
      data.set(KIND, 0);
      data.set(JOINED, 0);
      return;
    }
    data.set(KIND, selected.kind.ordinal() + 1);
    data.setInt(ID, MenuNumbers.fieldId(selected.subject));
    var entity = level.getEntity(selected.subject);
    BlockPos position = entity == null ? selected.origin : entity.blockPosition();
    data.setInt(X, position.getX());
    data.setInt(Z, position.getZ());
    data.set(Y, position.getY());
    data.set(SPECIES, selected.species.ordinal());
    data.set(STAGE, selected.stage);
    data.set(MINUTES, (int) ((selected.expires - now + 1199) / 1200));
    Route route = selected.pledges.get(player.getUUID());
    data.set(JOINED, route == null ? 0 : route.ordinal() + 1);
  }

  boolean act(ServerPlayer player, HamletResident resident, int action) {
    if (!resident.canDiscussIncident(player)) return false;
    var ledger = HamletLedger.get(player.serverLevel());
    var home = ledger.community(resident);
    ledger.expire(home, player.serverLevel().getGameTime());
    if (action == PREVIOUS || action == NEXT) {
      int count = home.notices.size();
      if (count == 0) return false;
      int current = home.notices.indexOf(selected);
      int next = current < 0 ? 0 : Math.floorMod(current + (action == NEXT ? 1 : -1), count);
      selected = home.notices.get(next);
      return true;
    }
    if (action == EXHIBIT) {
      return home.policy() == policy() && BreedingExhibit.present(player, resident, home);
    }
    if (action >= QUOTE) {
      if (action != purchaseId()
          || !resident.canGiveWork(player)
          || home.policy() != policy()
          || home.price() != price()
          || player.getInventory().countItem(Items.EMERALD) < home.price()
          || !ledger.sell(home)) return false;
      int left = home.price();
      for (int slot = 0; slot < player.getInventory().getContainerSize() && left > 0; slot++) {
        var stack = player.getInventory().getItem(slot);
        if (stack.is(Items.EMERALD)) left -= stack.split(left).getCount();
      }
      player.getInventory().setChanged();
      ModRewards.give(player, home.policy().goods());
      return true;
    }
    if (selected == null || !home.notices.contains(selected) || selected.kind != kind())
      return false;
    var id = player.getUUID();
    if (action == WITHDRAW) {
      if (selected.pledges.remove(id) == null) return false;
      if (id.equals(selected.defender)) selected.stopGuarding();
    } else {
      int ordinal = action - PLEDGE;
      if (ordinal < 0 || ordinal >= Route.values().length || selected.pledges.containsKey(id))
        return false;
      var route = Route.values()[ordinal];
      if (!selected.kind.allows(route)) return false;
      selected.pledges.put(id, route);
      DragonProgress.award(player, "notice");
      player.displayClientMessage(
          Component.translatable("hamlet.dragonous.accepted", route.label(), fieldId(), location()),
          false);
      if (selected.bereaved != null
          && player.serverLevel().getEntity(selected.bereaved) instanceof HamletResident relative
          && relative.isAlive())
        player.displayClientMessage(
            Component.translatable(
                "hamlet.dragonous.family",
                relative.getDisplayName(),
                MenuNumbers.displayId(MenuNumbers.fieldId(relative.getUUID()))),
            false);
    }
    ledger.setDirty();
    return true;
  }

  public HamletPolicy policy() {
    return HamletPolicy.values()[data.get(POLICY)];
  }

  public int outlook() {
    return data.get(OUTLOOK);
  }

  public int price() {
    return data.get(PRICE);
  }

  // Include both quote and goods in the vanilla button byte. A price change while
  // the click travels to the server invalidates the order, even after a menu refresh.
  public int purchaseId() {
    return QUOTE + policy().ordinal() * 10 + price();
  }

  public BreedingExhibit exhibit() {
    return BreedingExhibit.values()[data.get(SHOW_STATE)];
  }

  public int candidateScore() {
    return data.get(SHOW_SCORE);
  }

  public String candidateId() {
    return MenuNumbers.displayId(data.getInt(SHOW_ID));
  }

  public int stock() {
    return data.get(STOCK);
  }

  public int emeralds() {
    return data.get(EMERALDS);
  }

  public int page() {
    return data.get(PAGE);
  }

  public int pages() {
    return data.get(PAGES);
  }

  public boolean eligible() {
    return data.get(ELIGIBLE) == 1;
  }

  @Nullable
  public Kind kind() {
    return data.get(KIND) == 0 ? null : Kind.values()[data.get(KIND) - 1];
  }

  @Nullable
  public Route joined() {
    return data.get(JOINED) == 0 ? null : Route.values()[data.get(JOINED) - 1];
  }

  public String fieldId() {
    return MenuNumbers.displayId(data.getInt(ID));
  }

  public String location() {
    return data.getInt(X) + ", " + data.get(Y) + ", " + data.getInt(Z);
  }

  public String center() {
    return data.getInt(CENTER_X) + ", " + data.getInt(CENTER_Z);
  }

  public Component subject() {
    if (kind() == Kind.RESCUE) return HamletOccupation.HUNTER.nameText();
    return Component.translatable(
        "hamlet.dragonous.subject",
        Component.translatable("entity.dragonous." + DragonSpecies.values()[data.get(SPECIES)].id),
        data.get(STAGE));
  }

  public int minutes() {
    return data.get(MINUTES);
  }

  public int stage() {
    return data.get(STAGE);
  }

  public Component history() {
    return Component.translatable(
        "hamlet.dragonous.history",
        data.get(RAIDS),
        data.get(LOSSES),
        data.get(HUNTS),
        data.get(TREATIES));
  }
}
