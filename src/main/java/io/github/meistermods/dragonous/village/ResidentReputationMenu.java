package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.HamletResident;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class ResidentReputationMenu extends AbstractContainerMenu {
  private static final DeferredRegister<MenuType<?>> MENUS =
      DeferredRegister.create(ForgeRegistries.MENU_TYPES, Dragonous.MOD_ID);
  public static final RegistryObject<MenuType<ResidentReputationMenu>> TYPE =
      MENUS.register(
          "resident_reputation",
          () -> new MenuType<>(ResidentReputationMenu::new, FeatureFlags.VANILLA_SET));
  public static final List<GossipType> ROWS =
      List.of(
          GossipType.TRADING,
          GossipType.MINOR_POSITIVE,
          GossipType.MAJOR_POSITIVE,
          GossipType.MINOR_NEGATIVE,
          GossipType.MAJOR_NEGATIVE);
  private static final int OFFER = 1 + ROWS.size();
  private static final int ACTIVE = OFFER + 1,
      PROGRESS = ACTIVE + 1,
      COOLDOWN = PROGRESS + 1,
      AVAILABLE = COOLDOWN + 1;
  private final SimpleContainerData scores = new SimpleContainerData(AVAILABLE + 1);
  @Nullable private final HamletResident resident;
  private final Player viewer;
  private final HamletBoard board = new HamletBoard();

  public static void register(IEventBus bus) {
    MENUS.register(bus);
  }

  private ResidentReputationMenu(int id, Inventory inventory) {
    this(id, inventory, null);
  }

  private ResidentReputationMenu(int id, Inventory inventory, @Nullable HamletResident resident) {
    super(TYPE.get(), id);
    this.resident = resident;
    this.viewer = inventory.player;
    refresh();
    addDataSlots(scores);
    addDataSlots(board.data);
  }

  @SubscribeEvent
  public static void inspect(PlayerInteractEvent.EntityInteract event) {
    var player = event.getEntity();
    if (!(event.getTarget() instanceof HamletResident resident)
        || event.getHand() != InteractionHand.MAIN_HAND
        || !player.getMainHandItem().isEmpty()
        || !player.isShiftKeyDown()
        || player.isSpectator()
        || !player.isAlive()
        || !resident.isAlive()
        || !player.canReach(resident, 0)
        || !player.hasLineOfSight(resident)) return;
    if (player instanceof ServerPlayer serverPlayer) {
      serverPlayer.openMenu(
          new SimpleMenuProvider(
              (id, inventory, viewer) -> new ResidentReputationMenu(id, inventory, resident),
              Component.translatable(
                  "menu.dragonous.resident_reputation", resident.getDisplayName())));
    }
    event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
    event.setCanceled(true);
  }

  private void refresh() {
    if (resident == null
        || !(viewer instanceof ServerPlayer player)
        || resident.level() != player.level()) return;
    board.refresh(player, resident);
    var job = resident.occupation();
    var active = HamletCommissions.active(player);
    scores.set(OFFER, job.ordinal());
    scores.set(ACTIVE, active == null ? 0 : active.ordinal() + 1);
    scores.set(PROGRESS, HamletCommissions.progress(player, job));
    scores.set(COOLDOWN, (HamletCommissions.remaining(player, job) + 1199) / 1200);
    scores.set(AVAILABLE, resident.canGiveWork(player) ? 1 : 0);
    scores.set(0, resident.getPlayerReputation(viewer));
    for (int i = 0; i < ROWS.size(); i++) {
      var category = ROWS.get(i);
      scores.set(
          i + 1, resident.getGossips().getReputation(viewer.getUUID(), type -> type == category));
    }
  }

  @Override
  public void broadcastChanges() {
    refresh();
    super.broadcastChanges();
  }

  public HamletOccupation offer() {
    return HamletOccupation.values()[scores.get(OFFER)];
  }

  @Nullable
  public HamletOccupation activeCommission() {
    return scores.get(ACTIVE) == 0 ? null : HamletOccupation.values()[scores.get(ACTIVE) - 1];
  }

  public int progress() {
    return scores.get(PROGRESS);
  }

  public int waitMinutes() {
    return scores.get(COOLDOWN);
  }

  public boolean available() {
    return scores.get(AVAILABLE) == 1;
  }

  public HamletBoard board() {
    return board;
  }

  public static final int ACCEPT = HamletCommissions.ACCEPT,
      DELIVER = HamletCommissions.DELIVER,
      CANCEL = HamletCommissions.CANCEL;

  @Override
  public boolean clickMenuButton(Player player, int action) {
    if (!(player instanceof ServerPlayer serverPlayer)
        || resident == null
        || player.containerMenu != this
        || !stillValid(player)
        || !player.canReach(resident, 0)) return false;
    boolean changed =
        action >= HamletBoard.PREVIOUS
            ? board.act(serverPlayer, resident, action)
            : HamletCommissions.act(serverPlayer, resident, action);
    broadcastChanges();
    return changed;
  }

  public int total() {
    return scores.get(0);
  }

  public int contribution(int row) {
    return scores.get(row + 1);
  }

  @Override
  public ItemStack quickMoveStack(Player player, int index) {
    return ItemStack.EMPTY;
  }

  @Override
  public boolean stillValid(Player player) {
    return player == viewer
        && (resident == null
            ? player.level().isClientSide
            : player.isAlive()
                && !player.isSpectator()
                && resident.isAlive()
                && resident.level() == player.level()
                && player.distanceToSqr(resident) <= 64
                && player.hasLineOfSight(resident));
  }
}
