package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.frontier.JournalMenu;
import io.github.meistermods.dragonous.frontier.JournalMenu.Entry;
import io.github.meistermods.dragonous.frontier.JournalMenu.View;
import io.github.meistermods.dragonous.item.ModItems;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(
    modid = Dragonous.MOD_ID,
    value = Dist.CLIENT,
    bus = Mod.EventBusSubscriber.Bus.MOD)
public final class JournalScreen extends AbstractContainerScreen<JournalMenu> {
  private static final int INK = 0xff392b2c,
      GREEN = 0xff215752,
      RED = 0xff922e25,
      RULE = 0xffc9ae7d,
      CREAM = 0xfff5e9cb;
  private static final int[] SWATCH = {
    0xffa6592c, 0xff456297, 0xff16867e, 0xff4f741f, 0xffa63321, 0xff4686a4, 0xff763e70
  };
  private static final int MAP_X = 79, MAP_Y = 103;
  private final boolean atlas;
  private final int rows;
  private final int pages;
  private int page, hover;
  private double scale;
  private final int[] labelX = new int[7], labelZ = new int[7];

  @SubscribeEvent
  public static void register(FMLClientSetupEvent event) {
    event.enqueueWork(() -> MenuScreens.register(JournalMenu.TYPE.get(), JournalScreen::new));
  }

  public JournalScreen(JournalMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title);
    imageWidth = 310;
    imageHeight = 220;
    atlas = menu.data.view() == View.ATLAS;
    rows = atlas ? 7 : 6;
    pages = Math.max(1, (menu.data.entries().size() + rows - 1) / rows);
  }

  private static Component text(String name, Object... args) {
    return Component.translatable("journal.dragonous." + name, args);
  }

  private int start() {
    return page * rows;
  }

  private int shown() {
    return Math.min(rows, menu.data.entries().size() - start());
  }

  private Entry row(int i) {
    return menu.data.entries().get(start() + i);
  }

  @Override
  protected void init() {
    super.init();
    layoutMap();
    if (pages > 1) {
      addRenderableWidget(
          Button.builder(Component.literal("<"), b -> turn(-1))
              .bounds(leftPos + 226, topPos + 9, 18, 16)
              .build());
      addRenderableWidget(
          Button.builder(Component.literal(">"), b -> turn(1))
              .bounds(leftPos + 280, topPos + 9, 18, 16)
              .build());
    }
  }

  private void turn(int amount) {
    page = Math.floorMod(page + amount, pages);
    hover = -1;
    layoutMap();
  }

  @Override
  public boolean mouseScrolled(double x, double y, double delta) {
    if (pages <= 1) return super.mouseScrolled(x, y, delta);
    turn(delta < 0 ? 1 : -1);
    return true;
  }

  private int dx(Entry e) {
    return e.pos().getX() - menu.data.origin().getX();
  }

  private int dz(Entry e) {
    return e.pos().getZ() - menu.data.origin().getZ();
  }

  private int mapX(Entry e) {
    return MAP_X + (int) Math.round(dx(e) * scale);
  }

  private int mapZ(Entry e) {
    return MAP_Y + (int) Math.round(dz(e) * scale);
  }

  // Offset overlapping numbers only. A fine lead points back to the measured location.
  private void layoutMap() {
    if (!atlas) return;
    int farthest = 18;
    for (int i = 0; i < shown(); i++)
      farthest = Math.max(farthest, Math.max(Math.abs(dx(row(i))), Math.abs(dz(row(i)))));
    scale = 55.0 / farthest;
    for (int i = 0; i < shown(); i++) {
      int x = mapX(row(i)), z = mapZ(row(i));
      int best = Integer.MAX_VALUE;
      for (int u = 18; u <= 139; u++)
        for (int v = 42; v <= 163; v++) {
          int distance = (u - x) * (u - x) + (v - z) * (v - z);
          if (distance >= best
              || u < 26 && v < 63
              || Math.abs(MAP_X - u) < 10 && Math.abs(MAP_Y - v) < 10) continue;
          boolean clear = true;
          for (int j = 0; j < i; j++)
            if (Math.abs(labelX[j] - u) < 13 && Math.abs(labelZ[j] - v) < 13) {
              clear = false;
              break;
            }
          if (clear) {
            labelX[i] = u;
            labelZ[i] = v;
            best = distance;
          }
        }
    }
  }

  private int pointing(int x, int y) {
    if (x >= 155 && x < 299 && y >= 36 && y < 36 + 19 * shown()) return (y - 36) / 19;
    for (int i = 0; i < shown(); i++) {
      if (Math.abs(x - labelX[i]) <= 6 && Math.abs(y - labelZ[i]) <= 6) return i;
    }
    return -1;
  }

  @Override
  public boolean mouseClicked(double mouseX, double mouseY, int button) {
    if (atlas && (button == 0 || button == 1)) {
      int n = pointing((int) mouseX - leftPos, (int) mouseY - topPos);
      if (n >= 0 && (button == 0 || row(n).value() >= 2)) {
        minecraft.gameMode.handleInventoryButtonClick(
            menu.containerId, start() + n + (button == 1 ? JournalMenu.REMOVE_PIN : 0));
        onClose();
        return true;
      }
    }
    return super.mouseClicked(mouseX, mouseY, button);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    renderBackground(g);
    if (atlas) {
      hover = pointing(mouseX - leftPos, mouseY - topPos);
    }
    super.render(g, mouseX, mouseY, partialTick);
  }

  @Override
  protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
    int x = leftPos, y = topPos, w = imageWidth, h = imageHeight;
    int cover = atlas ? GREEN : 0xff252941;
    g.fill(x, y, x + w, y + h, cover);
    g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xffb77f37);
    g.fill(x + 4, y + 4, x + w - 4, y + h - 4, 0xffe5cfa5);
    g.fill(x + 6, y + 5, x + w - 6, y + h - 7, CREAM);
    for (int i : new int[] {x + 2, x + w - 9})
      for (int j : new int[] {y + 2, y + h - 9}) {
        g.fill(i, j, i + 7, j + 7, 0xffdbab54);
        g.fill(i + 2, j + 2, i + 5, j + 5, cover);
      }
    var icon =
        switch (menu.data.view()) {
          case ATLAS -> ModItems.ATLAS.get();
          case CHRONICLE -> ModItems.CHRONICLE.get();
          case ECOLOGY -> Items.SPYGLASS;
          case SANCTUARY -> ModItems.SANCTUARY_MARKER.get().asItem();
          case TOWN -> Items.BELL;
        };
    g.renderItem(new ItemStack(icon), x + 12, y + 9);
  }

  private void line(GuiGraphics g, Component component, int x, int y, int width, int color) {
    String value = component.getString();
    if (font.width(value) > width)
      value = font.plainSubstrByWidth(value, width - font.width("…")) + "…";
    g.drawString(font, value, x, y, color, false);
  }

  @Override
  protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    line(g, title, 33, 13, 119, GREEN);
    line(g, text("day", menu.data.day()), 155, 13, 68, INK);
    if (pages > 1) {
      String count = (page + 1) + "/" + pages;
      g.drawString(font, count, 262 - font.width(count) / 2, 13, INK, false);
    }
    g.hLine(12, 297, 29, RULE);
    if (shown() == 0) {
      g.drawWordWrap(font, text(atlas ? "blank_atlas" : "empty"), 20, 64, 265, INK);
    } else if (atlas) map(g);
    else ledger(g);
  }

  private void map(GuiGraphics g) {
    g.fill(12, 36, 146, 170, 0xffb29667);
    g.fill(13, 37, 145, 169, 0xffecdbb5);
    for (int i = -3; i <= 3; i++) {
      int k = i * 16;
      g.hLine(13, 144, MAP_Y + k, 0xffd5c49f);
      g.vLine(MAP_X + k, 36, 169, 0xffd5c49f);
    }
    g.drawString(font, "N", 16, 40, GREEN, false);
    g.fill(18, 50, 20, 57, GREEN);
    g.hLine(17, 20, 51, GREEN);
    for (int i = 0; i < shown(); i++) {
      int x = mapX(row(i)), z = mapZ(row(i));
      int endX = labelX[i], endZ = labelZ[i];
      int length = Math.max(Math.abs(x - endX), Math.abs(z - endZ));
      if (length == 0) continue;
      g.fill(x - 1, z - 1, x + 2, z + 2, GREEN);
      for (int k = 1; k < length; k++) {
        int px = x + (endX - x) * k / length, pz = z + (endZ - z) * k / length;
        g.fill(px, pz, px + 1, pz + 1, i == hover ? RED : GREEN);
      }
    }
    for (int i = 0; i < shown(); i++) {
      var entry = row(i);
      int y = 36 + 19 * i;
      boolean over = hover == i;
      int shade = entry.value() >= 2 ? GREEN : SWATCH[i];
      int x = labelX[i], z = labelZ[i];
      if (over) {
        g.fill(153, y, 298, y + 18, 0xffe2cd9f);
        g.fill(x - 7, z - 7, x + 7, z + 7, RED);
      }
      g.fill(x - 5, z - 5, x + 5, z + 5, shade);
      g.drawString(font, "" + (i + 1), x - 3, z - 4, 0xffffffff, false);
      g.fill(155, y + 3, 167, y + 15, shade);
      g.drawString(font, "" + (i + 1), 158, y + 5, 0xffffffff, false);
      line(g, entry.label(), 172, y + 5, 110, over ? RED : INK);
      if (entry.value() == 1) g.drawString(font, "+", 286, y + 5, GREEN, false);
    }
    g.fill(MAP_X - 3, MAP_Y - 1, MAP_X + 4, MAP_Y + 2, RED);
    g.fill(MAP_X - 1, MAP_Y - 3, MAP_X + 2, MAP_Y + 4, RED);
    g.hLine(12, 297, 175, RULE);
    var origin = menu.data.origin();
    if (hover < 0) {
      line(g, text("here", origin.getX(), origin.getY(), origin.getZ()), 14, 181, 282, GREEN);
      g.drawWordWrap(font, text("guide"), 14, 194, 282, INK);
    } else {
      var mark = row(hover);
      var p = mark.pos();
      line(
          g,
          text("target", p.getX(), p.getY(), p.getZ(), Math.round(Math.hypot(dx(mark), dz(mark)))),
          14,
          181,
          282,
          RED);
      g.drawWordWrap(font, mark.note(), 14, 194, 282, INK);
    }
  }

  private void ledger(GuiGraphics g) {
    boolean history = menu.data.view() == View.CHRONICLE;
    for (int i = 0; i < shown(); i++) {
      var e = row(i);
      int y = 34 + i * 27;
      if ((i & 1) == 0) g.fill(12, y, 298, y + 26, 0xffecdbb5);
      if (history) {
        line(g, text("day", e.value()), 17, y + 4, 65, GREEN);
        line(
            g,
            Component.literal("[" + e.pos().getX() + ", " + e.pos().getZ() + "]"),
            17,
            y + 15,
            65,
            RED);
        line(g, e.label(), 87, y + 9, 184, INK);
        line(g, e.note(), 273, y + 9, 23, GREEN);
      } else {
        line(g, e.label(), 16, y + 3, 277, GREEN);
        line(g, e.note(), 16, y + 15, 277, INK);
      }
    }
    g.hLine(12, 297, 197, RULE);
    line(
        g,
        text(history ? "sector" : "local", menu.data.origin().getX(), menu.data.origin().getZ()),
        14,
        201,
        282,
        GREEN);
  }
}
