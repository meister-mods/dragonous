package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** A read-only snapshot for the person who opened a book or inspected a site. */
public final class JournalMenu extends AbstractContainerMenu {
  public static final int REMOVE_PIN = 64;
  private static final DeferredRegister<MenuType<?>> MENUS =
      DeferredRegister.create(ForgeRegistries.MENU_TYPES, Dragonous.MOD_ID);
  public static final RegistryObject<MenuType<JournalMenu>> TYPE =
      MENUS.register(
          "journal",
          () ->
              IForgeMenuType.create(
                  (id, inventory, buf) ->
                      new JournalMenu(id, inventory.player, Snapshot.read(buf))));

  public static void register(IEventBus bus) {
    MENUS.register(bus);
  }

  public enum View {
    ATLAS,
    CHRONICLE,
    SANCTUARY,
    TOWN,
    ECOLOGY
  }

  public record Entry(BlockPos pos, int value, Component label, Component note) {}

  public record Snapshot(View view, BlockPos origin, int day, List<Entry> entries) {
    public Snapshot {
      entries = List.copyOf(entries);
    }

    private void write(FriendlyByteBuf buf) {
      buf.writeEnum(view);
      buf.writeBlockPos(origin);
      buf.writeVarInt(day);
      buf.writeVarInt(entries.size());
      for (var e : entries) {
        buf.writeBlockPos(e.pos);
        buf.writeVarInt(e.value);
        buf.writeComponent(e.label);
        buf.writeComponent(e.note);
      }
    }

    private static Snapshot read(FriendlyByteBuf buf) {
      View view = buf.readEnum(View.class);
      BlockPos origin = buf.readBlockPos();
      int day = buf.readVarInt();
      int n = buf.readVarInt();
      if (n < 0 || n > 96) throw new IllegalArgumentException("Invalid journal length");
      var entries = new ArrayList<Entry>(n);
      for (int i = 0; i < n; i++)
        entries.add(
            new Entry(
                buf.readBlockPos(), buf.readVarInt(), buf.readComponent(), buf.readComponent()));
      return new Snapshot(view, origin, day, entries);
    }
  }

  public final Snapshot data;
  private final Player reader;
  private final Level openedIn;

  private JournalMenu(int id, Player reader, Snapshot data) {
    super(TYPE.get(), id);
    this.reader = reader;
    openedIn = reader.level();
    this.data = data;
  }

  public static void open(
      ServerPlayer player, View view, BlockPos origin, Component title, List<Entry> entries) {
    var data = new Snapshot(view, origin, Chronicle.day(player.serverLevel()), entries);
    NetworkHooks.openScreen(
        player,
        new SimpleMenuProvider((id, inv, p) -> new JournalMenu(id, p, data), title),
        data::write);
  }

  @Override
  public boolean stillValid(Player player) {
    return player == reader
        && player.level() == openedIn
        && player.isAlive()
        && switch (data.view) {
          case ATLAS -> player.isHolding(ModItems.ATLAS.get());
          case CHRONICLE, ECOLOGY -> player.isHolding(ModItems.CHRONICLE.get());
          case SANCTUARY ->
              data.origin.closerToCenterThan(player.position(), 8)
                  && player.level().getBlockState(data.origin).is(ModItems.SANCTUARY_MARKER.get());
          case TOWN -> data.origin.closerToCenterThan(player.position(), 64);
        };
  }

  @Override
  public ItemStack quickMoveStack(Player player, int index) {
    return ItemStack.EMPTY;
  }

  @Override
  public boolean clickMenuButton(Player player, int index) {
    if (!(player instanceof ServerPlayer reader)
        || player.containerMenu != this
        || !stillValid(player)
        || player.isSpectator()
        || data.view != View.ATLAS
        || index < 0) return false;
    boolean remove = index >= REMOVE_PIN;
    int slot = remove ? index - REMOVE_PIN : index;
    if (slot >= data.entries.size()) return false;
    var target = data.entries.get(slot);
    var survey = Survey.get(reader.serverLevel());
    if (remove) return survey.forget(reader, target);
    survey.guide(reader, target.pos);
    return true;
  }
}
