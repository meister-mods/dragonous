package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonCombatTraits;
import io.github.meistermods.dragonous.entity.DragonPersonality.Trait;
import io.github.meistermods.dragonous.item.DragonBookMenu;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.nest.NestRecovery;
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

  private enum Page {
    COMBAT,
    BONDS,
    GENES,
    LINEAGE,
    NEST
  }

  private Page page = Page.COMBAT;
  private String displayName;
  private boolean shortened;
  private Button pin;
  private Button recover;
  private Button previousChild;
  private Button nextChild;

  public DragonBookScreen(DragonBookMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title);
    imageWidth = 294;
    imageHeight = 208;
  }

  @SubscribeEvent
  public static void register(FMLClientSetupEvent event) {
    event.enqueueWork(() -> MenuScreens.register(DragonBookMenu.TYPE.get(), DragonBookScreen::new));
  }

  @Override
  protected void init() {
    super.init();
    displayName = title.getString();
    shortened = font.width(displayName) > 120;
    if (shortened) displayName = font.plainSubstrByWidth(displayName, 120 - font.width("…")) + "…";
    button(Component.literal("<"), 242, 8, 18, () -> turn(-1));
    button(Component.literal(">"), 263, 8, 18, () -> turn(1));
    pin = button(text("pin"), 13, 176, 119, () -> send(DragonBookMenu.PIN));
    recover = button(text("recover"), 157, 176, 123, () -> send(DragonBookMenu.RECOVER));
    previousChild =
        button(Component.literal("<"), 242, 158, 18, () -> send(DragonBookMenu.PREVIOUS_CHILD));
    nextChild = button(Component.literal(">"), 263, 158, 18, () -> send(DragonBookMenu.NEXT_CHILD));
  }

  private void turn(int delta) {
    var pages = Page.values();
    page = pages[Math.floorMod(page.ordinal() + delta, pages.length)];
  }

  private Button button(Component label, int x, int y, int width, Runnable action) {
    return addRenderableWidget(
        Button.builder(label, b -> action.run())
            .bounds(leftPos + x, topPos + y, width, 18)
            .build());
  }

  private void send(int id) {
    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
  }

  @Override
  public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    pin.visible = menu.stage() >= DragonAnimal.ADULT_STAGE;
    recover.visible = page == Page.NEST && menu.report() == NestRecovery.Status.OPEN;
    pin.setMessage(text(menu.pinned() ? "unpin" : "pin"));
    previousChild.visible = nextChild.visible = page == Page.LINEAGE && menu.childCount() > 1;
    renderBackground(graphics);
    super.render(graphics, mouseX, mouseY, partialTick);
    if (shortened && isHovering(13, 38, 120, 10, mouseX, mouseY))
      graphics.renderTooltip(font, font.split(title, width / 2 - 16), mouseX, mouseY);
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
    g.drawString(font, displayName, 13, 38, INK, false);
    var species = Component.translatable("entity.dragonous." + menu.species().id);
    g.drawString(font, menu.fieldId(), 13, 50, GREEN, false);
    if (!title.getString().equals(species.getString()))
      g.drawString(font, font.plainSubstrByWidth(species.getString(), 58), 75, 50, INK, false);
    var sex = text(menu.female() ? "female" : "male");
    g.drawString(
        font,
        Component.translatable(
            switch (menu.stage()) {
              case DragonAnimal.ANCIENT_STAGE -> "book.dragonous.ancient";
              case DragonAnimal.LEGENDARY_STAGE -> "book.dragonous.legendary";
              default -> "book.dragonous.stage_sex";
            },
            menu.stage(),
            sex),
        13,
        64,
        INK,
        false);
    if (menu.breath() != null) {
      g.drawString(font, text(menu.breath().name().toLowerCase(Locale.ROOT)), 13, 78, INK, false);
    }
    meter(g, "health", 98, menu.health(), menu.maxHealth(), 0xFF9C443F);
    meter(g, "hunger", 125, menu.hunger(), DragonAnimal.MAX_HUNGER, 0xFF94702E);

    g.drawString(font, menu.morph().label(), 13, 149, GREEN, false);
    if (menu.hasMolt()) g.drawString(font, text("molt"), 13, 162, INK, false);
    g.drawString(font, text(page.name().toLowerCase(Locale.ROOT)), 157, 14, GREEN, false);
    g.hLine(157, 280, 30, RULE);
    int y = 39;
    if (page == Page.NEST) {
      g.drawWordWrap(font, Component.literal(menu.nest()), 157, y, 123, GREEN);
      var status = menu.report();
      if (status != NestRecovery.Status.QUIET) {
        g.drawString(font, text("missing", menu.eggId()), 157, 65, INK, false);
      }
      g.drawWordWrap(
          font,
          Component.translatable(
              "egg.dragonous.recovery." + status.name().toLowerCase(Locale.ROOT), menu.minutes()),
          157,
          81,
          123,
          INK);
      if (status == NestRecovery.Status.QUIET) {
        g.hLine(157, 280, 141, RULE);
        if (menu.stage() < DragonAnimal.LEGENDARY_STAGE) {
          row(g, text("next", menu.stage() + 1), menu.growth() + "%", 151);
          g.fill(157, 164, 280, 168, RULE);
          g.fill(157, 164, 157 + 123 * menu.growth() / 100, 168, GREEN);
          if (menu.hunger() <= 6) g.drawString(font, text("hungry"), 157, 177, 0xFF813C28, false);
        } else g.drawWordWrap(font, text("aura"), 157, 150, 123, GREEN);
      }
      if (status == NestRecovery.Status.CARRY && menu.eggTrail() != null)
        g.drawWordWrap(font, text("placed", menu.eggTrail()), 157, 157, 123, GREEN);
      return;
    }
    if (page == Page.LINEAGE) {
      for (int i = 0; i < 6; i++) row(g, text("relative." + i), menu.ancestor(i), y + i * 16);
      g.hLine(157, 280, 138, RULE);
      g.drawString(
          font,
          Component.translatable("book.dragonous.children", menu.childCount()),
          157,
          146,
          INK,
          false);
      g.drawString(font, menu.childId(), 157, 163, GREEN, false);
      if (menu.childCount() > 1)
        g.drawString(
            font, (menu.childIndex() + 1) + " / " + menu.childCount(), 157, 180, INK, false);
      return;
    }
    if (page == Page.GENES) {
      for (var gene : DragonCombatTraits.Trait.values()) {
        String mark =
            switch (menu.mutation(gene)) {
              case 1 -> "+ ";
              case -1 -> "- ";
              default -> "";
            };
        row(g, text("gene." + gene.name().toLowerCase(Locale.ROOT)), mark + menu.gene(gene), y);
        y += 15;
      }
      g.drawString(font, text("mutation"), 157, 181, GREEN, false);
      return;
    }
    if (page == Page.BONDS) {
      for (var trait : Trait.values()) {
        row(g, Component.translatable(trait.key()), Integer.toString(menu.trait(trait)), y);
        y += 14;
      }
      row(g, text("trust"), Integer.toString(menu.trust()), y);
      row(g, text("fame"), Integer.toString(menu.fame()), y + 14);
      g.drawWordWrap(font, text("breeding"), 157, 156, 124, INK);
      return;
    }
    for (var stat : DragonBookMenu.Stat.values()) {
      String value = number(menu.value(stat)) + (stat.percent ? "%" : "");
      var label =
          switch (stat) {
            case KNOCKBACK -> text("gene.knockback");
            case PHYSICAL -> text("gene.physical_resistance");
            case MAGIC_RESIST -> text("gene.magic_resistance");
            case FIRE -> text("gene.fire_resistance");
            case FROST -> text("gene.frost_resistance");
            default -> Component.translatable(stat.label());
          };
      row(g, label, value, y);
      y += 14;
    }
    g.drawWordWrap(font, text("pages"), 157, 158, 124, GREEN);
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

  private static Component text(String key, Object... args) {
    return Component.translatable("book.dragonous." + key, args);
  }
}
