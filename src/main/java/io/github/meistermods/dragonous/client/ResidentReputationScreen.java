package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.village.ResidentReputationMenu;
import net.minecraft.client.gui.GuiGraphics;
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

  public ResidentReputationScreen(
      ResidentReputationMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title);
    imageWidth = 214;
    imageHeight = 146;
  }

  @SubscribeEvent
  public static void register(FMLClientSetupEvent event) {
    event.enqueueWork(
        () ->
            MenuScreens.register(ResidentReputationMenu.TYPE.get(), ResidentReputationScreen::new));
  }

  @Override
  public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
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
    g.hLine(x + 14, x + imageWidth - 15, y + 56, 0xFFB3A17A);
  }

  @Override
  protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    g.drawString(
        font,
        font.plainSubstrByWidth(title.getString(), imageWidth - 44),
        33,
        14,
        0xFFFCF4DF,
        false);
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
