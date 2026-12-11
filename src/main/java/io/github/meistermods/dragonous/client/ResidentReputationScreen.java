package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.village.ResidentReputationMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(
    modid = Dragonous.MOD_ID,
    value = Dist.CLIENT,
    bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ResidentReputationScreen
    extends AbstractContainerScreen<ResidentReputationMenu> {
  private static final int INK = 0xFF382C22;

  private boolean showWork;
  private Button action;
  private Button cancel;

  public ResidentReputationScreen(
      ResidentReputationMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title);
    imageWidth = 268;
    imageHeight = 178;
  }

  @SubscribeEvent
  public static void register(FMLClientSetupEvent event) {
    event.enqueueWork(
        () ->
            MenuScreens.register(ResidentReputationMenu.TYPE.get(), ResidentReputationScreen::new));
  }

  private static Component text(String key, Object... args) {
    return Component.translatable("commission.dragonous." + key, args);
  }

  @Override
  protected void init() {
    super.init();
    addRenderableWidget(
        Button.builder(
                text(showWork ? "standing" : "work"),
                button -> {
                  showWork = !showWork;
                  button.setMessage(text(showWork ? "standing" : "work"));
                  refreshButtons();
                })
            .bounds(leftPos + imageWidth - 78, topPos + 8, 67, 19)
            .build());
    action =
        addRenderableWidget(
            Button.builder(
                    text("accept"),
                    button ->
                        send(
                            menu.activeCommission() == null
                                ? ResidentReputationMenu.ACCEPT
                                : ResidentReputationMenu.DELIVER))
                .bounds(leftPos + 13, topPos + 148, 122, 20)
                .build());
    cancel =
        addRenderableWidget(
            Button.builder(text("cancel"), button -> send(ResidentReputationMenu.CANCEL))
                .bounds(leftPos + 142, topPos + 148, 113, 20)
                .build());
    refreshButtons();
  }

  private void send(int actionId) {
    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, actionId);
  }

  private void refreshButtons() {
    var active = menu.activeCommission();
    action.visible = showWork && (active == null || active == menu.offer());
    action.setMessage(text(active == null ? "accept" : "deliver"));
    action.active =
        menu.available()
            && (active == null
                ? menu.waitMinutes() == 0
                : menu.progress() >= menu.offer().required);
    cancel.visible = showWork && active != null;
    cancel.active = menu.available();
  }

  @Override
  public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    refreshButtons();
    renderBackground(graphics);
    super.render(graphics, mouseX, mouseY, partialTick);
  }

  @Override
  protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
    int x = leftPos, y = topPos;
    g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF352A21);
    g.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFF876345);
    g.fill(x + 5, y + 4, x + imageWidth - 5, y + imageHeight - 4, 0xFFE9DBB7);
    g.fill(x + 8, y + 7, x + imageWidth - 8, y + 30, 0xFF564431);
    g.renderItem(Items.BOOK.getDefaultInstance(), x + 12, y + 10);
    int line = showWork ? 82 : 56;
    g.hLine(x + 14, x + imageWidth - 15, y + line, 0xFFB3A17A);
  }

  @Override
  protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    g.drawString(
        font,
        font.plainSubstrByWidth(
            showWork ? menu.offer().nameText().getString() : title.getString(), imageWidth - 115),
        33,
        14,
        0xFFFCF4DF,
        false);
    if (showWork) {
      var job = menu.offer();
      g.drawString(font, text("title." + job.id), 14, 37, INK, false);
      g.drawWordWrap(font, text("brief." + job.id), 14, 52, imageWidth - 28, INK);
      var reward = job.reward();
      g.renderItem(reward, 13, 87);
      g.drawString(
          font, text("reward", reward.getCount(), reward.getHoverName()), 35, 92, INK, false);
      g.drawString(
          font,
          text("effect", job.affinity),
          14,
          110,
          job.affinity < 0 ? 0xFF873B30 : 0xFF36582F,
          false);
      var active = menu.activeCommission();
      Component status;
      if (!menu.available()) status = text("unavailable");
      else if (active != null && active != job) status = text("elsewhere", active.nameText());
      else if (active == null && menu.waitMinutes() > 0) status = text("wait", menu.waitMinutes());
      else status = text("progress", menu.progress(), job.required);
      g.drawString(font, status, 14, 130, INK, false);
      return;
    }
    g.drawString(
        font, Component.translatable("screen.dragonous.personal_standing"), 14, 40, INK, false);
    drawNumber(g, menu.total(), 40);
    for (int i = 0; i < ResidentReputationMenu.ROWS.size(); i++) {
      int y = 64 + 15 * i;
      var type = ResidentReputationMenu.ROWS.get(i);
      g.drawString(
          font,
          Component.translatable("gossip.dragonous." + type.getSerializedName()),
          14,
          y,
          INK,
          false);
      drawNumber(g, menu.contribution(i), y);
    }
  }

  private void drawNumber(GuiGraphics g, int value, int y) {
    String number = value > 0 ? "+" + value : Integer.toString(value);
    int color = value < 0 ? 0xFF8B322A : value > 0 ? 0xFF36582F : INK;
    g.drawString(font, number, imageWidth - 15 - font.width(number), y, color, false);
  }
}
