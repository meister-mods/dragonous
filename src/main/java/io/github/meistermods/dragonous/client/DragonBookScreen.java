package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonPersonality.Trait;
import io.github.meistermods.dragonous.item.DragonBookMenu;
import io.github.meistermods.dragonous.item.ModItems;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(
    modid = Dragonous.MOD_ID,
    value = Dist.CLIENT,
    bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DragonBookScreen extends AbstractContainerScreen<DragonBookMenu> {
  private static final int INK = 0xFF332C24;
  private static final int GREEN = 0xFF294C47;
  private static final int PAPER = 0xFFF1E4C4;
  private static final int RULE = 0xFFC4AF84;
  private boolean showBonds;

  public DragonBookScreen(DragonBookMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title);
    imageWidth = 294;
    imageHeight = 164;
  }

  @SubscribeEvent
  public static void register(FMLClientSetupEvent event) {
    event.enqueueWork(() -> MenuScreens.register(DragonBookMenu.TYPE.get(), DragonBookScreen::new));
  }

  @Override
  protected void init() {
    super.init();
    addRenderableWidget(
        Button.builder(
                text(showBonds ? "combat" : "bonds"),
                button -> {
                  showBonds = !showBonds;
                  button.setMessage(text(showBonds ? "combat" : "bonds"));
                })
            .bounds(leftPos + 220, topPos + 7, 62, 18)
            .build());
  }

  @Override
  public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    renderBackground(graphics);
    super.render(graphics, mouseX, mouseY, partialTick);
  }

  @Override
  protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
    int x = leftPos, y = topPos, middle = x + imageWidth / 2;
    g.fill(x, y + 1, x + imageWidth, y + imageHeight, GREEN);
    g.fill(x + 3, y + 3, x + imageWidth - 3, y + imageHeight - 3, 0xFFAD9369);
    g.fill(x + 5, y + 1, middle - 2, y + imageHeight - 6, PAPER);
    g.fill(middle + 2, y + 1, x + imageWidth - 5, y + imageHeight - 6, PAPER);
    g.fill(middle - 2, y + 2, middle + 2, y + imageHeight - 5, 0xFFCCB690);
    g.renderItem(ModItems.DRAGON_BOOK.get().getDefaultInstance(), x + 12, y + 9);
  }

  @Override
  protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    g.drawString(font, ModItems.DRAGON_BOOK.get().getDescription(), 32, 14, GREEN, false);
    g.hLine(13, 132, 30, RULE);
    g.drawString(font, font.plainSubstrByWidth(title.getString(), 120), 13, 38, INK, false);
    var species = Component.translatable("entity.dragonous." + menu.species().id);
    if (!title.getString().equals(species.getString())) {
      g.drawString(font, species, 13, 50, INK, false);
    }
    var sex = text(menu.female() ? "female" : "male");
    g.drawString(
        font,
        Component.translatable("book.dragonous.stage_sex", menu.stage(), sex),
        13,
        64,
        INK,
        false);
    if (menu.breath() != null) {
      g.drawString(font, text(menu.breath().name().toLowerCase(Locale.ROOT)), 13, 78, INK, false);
    }
    meter(g, "health", 98, menu.health(), menu.maxHealth(), 0xFF9C443F);
    meter(g, "hunger", 125, menu.hunger(), DragonAnimal.MAX_HUNGER, 0xFF94702E);

    g.drawString(font, text(showBonds ? "bonds" : "combat"), 157, 14, GREEN, false);
    g.hLine(157, 280, 30, RULE);
    int y = 39;
    if (showBonds) {
      for (var trait : Trait.values()) {
        row(g, Component.translatable(trait.key()), Integer.toString(menu.trait(trait)), y);
        y += 14;
      }
      row(g, text("trust"), Integer.toString(menu.trust()), y);
      row(g, text("fame"), Integer.toString(menu.fame()), y + 14);
      return;
    }
    for (var stat : DragonBookMenu.Stat.values()) {
      String value = number(menu.value(stat)) + (stat.percent ? "%" : "");
      row(g, Component.translatable(stat.label()), value, y);
      y += 14;
    }
  }

  private void row(GuiGraphics g, Component label, String value, int y) {
    int valueX = 281 - font.width(value);
    g.drawString(
        font, font.plainSubstrByWidth(label.getString(), valueX - 159), 157, y, INK, false);
    g.drawString(font, value, valueX, y, GREEN, false);
  }

  private void meter(GuiGraphics g, String key, int y, double value, double max, int fill) {
    String amount = number(value) + " / " + number(max);
    g.drawString(font, text(key), 13, y, INK, false);
    g.drawString(font, amount, 132 - font.width(amount), y, INK, false);
    g.fill(13, y + 12, 133, y + 16, RULE);
    int length = max > 0 ? (int) Math.round(120 * Math.min(1, value / max)) : 0;
    g.fill(13, y + 12, 13 + length, y + 16, fill);
  }

  private static String number(double value) {
    return value == (int) value ? Integer.toString((int) value) : Double.toString(value);
  }

  private static Component text(String key) {
    return Component.translatable("book.dragonous." + key);
  }
}
