package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.village.BreedingExhibit;
import io.github.meistermods.dragonous.village.HamletBoard;
import io.github.meistermods.dragonous.village.HamletIncident.Route;
import io.github.meistermods.dragonous.village.HamletPolicy;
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

  private enum Page {
    STANDING,
    WORK,
    BOARD,
    MARKET,
    EXHIBIT
  }

  private Page page = Page.STANDING;
  private Route choice = Route.HUNT;
  private final Button[] tabs = new Button[Page.values().length];
  private final Button[] routes = new Button[Route.values().length];
  private Button previous;
  private Button next;
  private Button pledge;
  private Button buy;
  private Button exhibit;
  private Button action;
  private Button cancel;

  public ResidentReputationScreen(
      ResidentReputationMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title);
    imageWidth = 298;
    imageHeight = 214;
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

  private static Component village(String key, Object... args) {
    return Component.translatable("hamlet.dragonous." + key, args);
  }

  private Button button(Component label, int x, int y, int width, Runnable click) {
    return addRenderableWidget(
        Button.builder(label, b -> click.run()).bounds(leftPos + x, topPos + y, width, 18).build());
  }

  @Override
  protected void init() {
    super.init();
    for (var tab : Page.values()) {
      Component label =
          switch (tab) {
            case STANDING -> text("standing");
            case WORK -> text("work");
            case BOARD -> village("board");
            case MARKET -> village("market");
            case EXHIBIT -> village("exhibit");
          };
      tabs[tab.ordinal()] =
          button(
              label,
              10 + tab.ordinal() * 56,
              32,
              54,
              () -> {
                page = tab;
                refreshButtons();
              });
    }
    previous = button(Component.literal("<"), 230, 56, 24, () -> send(HamletBoard.PREVIOUS));
    next = button(Component.literal(">"), 259, 56, 24, () -> send(HamletBoard.NEXT));
    for (var route : Route.values()) {
      int column = route == Route.AID ? 0 : route.ordinal();
      routes[route.ordinal()] =
          button(route.label(), 14 + column * 91, 101, 87, () -> choice = route);
    }
    pledge =
        button(
            text("accept"),
            151,
            183,
            133,
            () ->
                send(
                    menu.board().joined() == null
                        ? HamletBoard.PLEDGE + choice.ordinal()
                        : HamletBoard.WITHDRAW));
    buy = button(village("buy"), 151, 183, 133, () -> send(menu.board().purchaseId()));
    exhibit = button(village("exhibit.enter"), 151, 183, 133, () -> send(HamletBoard.EXHIBIT));
    action =
        addRenderableWidget(
            Button.builder(
                    text("accept"),
                    button ->
                        send(
                            menu.activeCommission() == null
                                ? ResidentReputationMenu.ACCEPT
                                : ResidentReputationMenu.DELIVER))
                .bounds(leftPos + 13, topPos + 181, 128, 20)
                .build());
    cancel =
        addRenderableWidget(
            Button.builder(text("cancel"), button -> send(ResidentReputationMenu.CANCEL))
                .bounds(leftPos + 151, topPos + 181, 133, 20)
                .build());
    refreshButtons();
  }

  private void send(int actionId) {
    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, actionId);
  }

  private void refreshButtons() {
    for (var tab : Page.values()) tabs[tab.ordinal()].active = page != tab;
    var board = menu.board();
    boolean notices = page == Page.BOARD;
    previous.visible =
        next.visible = notices && (board.pages() > 1 || (board.pages() > 0 && board.page() == 0));
    var kind = board.kind();
    if (board.joined() != null) choice = board.joined();
    else if (kind != null && !kind.allows(choice))
      choice = kind.allows(Route.AID) ? Route.AID : Route.MOVE;
    for (var route : Route.values()) {
      var button = routes[route.ordinal()];
      button.visible = notices && kind != null && kind.allows(route);
      button.active = board.joined() == null && route != choice;
      int count = kind == null ? 0 : kind.allows(Route.AID) ? 1 : kind.allows(Route.HUNT) ? 3 : 2;
      int column = route == Route.AID ? 0 : route.ordinal() - (count == 2 ? 1 : 0);
      button.setX(leftPos + (imageWidth - 91 * count + 4) / 2 + 91 * column);
    }
    pledge.visible = notices && kind != null;
    pledge.active = board.eligible();
    pledge.setMessage(text(board.joined() == null ? "accept" : "cancel"));
    buy.visible = page == Page.MARKET;
    buy.active = menu.available() && board.stock() > 0 && board.emeralds() >= board.price();
    exhibit.visible = page == Page.EXHIBIT;
    exhibit.active = board.exhibit() == BreedingExhibit.READY;
    var active = menu.activeCommission();
    boolean showWork = page == Page.WORK;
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
    g.fill(x + 8, y + 6, x + imageWidth - 8, y + 28, 0xFF564431);
    g.renderItem(Items.BOOK.getDefaultInstance(), x + 12, y + 9);
    var activeTab = tabs[page.ordinal()];
    g.fill(activeTab.getX(), y + 50, activeTab.getX() + activeTab.getWidth(), y + 52, 0xFF906736);
    var activeRoute = routes[choice.ordinal()];
    if (activeRoute.visible)
      g.fill(
          activeRoute.getX(),
          y + 119,
          activeRoute.getX() + activeRoute.getWidth(),
          y + 121,
          0xFF296152);
    int line =
        switch (page) {
          case WORK -> 107;
          case STANDING -> 81;
          case MARKET -> 127;
          case BOARD -> 97;
          case EXHIBIT -> 116;
        };
    g.hLine(x + 14, x + imageWidth - 15, y + line, 0xFFB3A17A);
  }

  @Override
  protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    g.drawString(
        font,
        font.plainSubstrByWidth(
            page == Page.WORK ? menu.offer().nameText().getString() : title.getString(),
            imageWidth - 56 - font.width(menu.board().policy().label())),
        33,
        14,
        0xFFFCF4DF,
        false);
    var board = menu.board();
    var policy = board.policy().label();
    g.drawString(font, policy, imageWidth - 15 - font.width(policy), 14, 0xFFFFDF97, false);
    if (page == Page.BOARD) {
      renderBoard(g, board);
      return;
    }
    if (page == Page.EXHIBIT) {
      var trait = Component.translatable(board.policy().preferredTrait().key());
      g.drawString(
          font,
          village(board.policy() == HamletPolicy.SHRINE ? "exhibit.low" : "exhibit.high", trait),
          14,
          61,
          INK,
          false);
      g.drawWordWrap(font, village("exhibit.brief"), 14, 77, imageWidth - 28, INK);
      if (board.candidateScore() >= 0)
        g.drawString(
            font,
            village("exhibit.score", board.candidateId(), trait, board.candidateScore()),
            14,
            125,
            INK,
            false);
      g.drawWordWrap(
          font,
          board.exhibit().hint(),
          14,
          143,
          imageWidth - 28,
          board.exhibit() == BreedingExhibit.READY ? 0xFF36582F : 0xFF813C28);
      g.renderItem(Items.EMERALD.getDefaultInstance(), 14, 183);
      g.drawString(font, village("exhibit.reward"), 34, 188, INK, false);
      return;
    }
    if (page == Page.MARKET) {
      g.drawString(font, village("village", board.center(), board.outlook()), 14, 61, INK, false);
      g.drawString(font, board.history(), 14, 76, INK, false);
      g.drawWordWrap(
          font,
          village("policy_hint." + board.policy().name().toLowerCase(java.util.Locale.ROOT)),
          14,
          94,
          imageWidth - 28,
          INK);
      var goods = board.policy().goods();
      g.renderItem(goods, 14, 134);
      g.drawString(
          font,
          village("goods", goods.getCount(), goods.getHoverName(), board.price()),
          35,
          139,
          INK,
          false);
      g.drawString(font, village("stock", board.stock()), 14, 160, INK, false);
      g.drawString(font, village("wallet", board.emeralds()), 14, 188, INK, false);
      return;
    }
    g.pose().pushPose();
    g.pose().translate(0, 25, 0);
    if (page == Page.WORK) {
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
      g.pose().popPose();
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
    g.drawString(font, village("open_count", board.pages()), 14, 159, 0xFF734027, false);
    g.pose().popPose();
  }

  private void renderBoard(GuiGraphics g, HamletBoard board) {
    var kind = board.kind();
    if (kind == null) {
      g.drawString(font, village(board.pages() > 0 ? "closed" : "quiet"), 14, 61, INK, false);
      g.drawString(font, board.history(), 14, 82, INK, false);
      g.drawWordWrap(font, village("watch"), 14, 110, imageWidth - 28, INK);
      return;
    }
    g.drawString(
        font,
        village("entry", board.page(), board.pages(), kind.label(), board.minutes()),
        14,
        60,
        INK,
        false);
    g.drawString(font, board.subject(), 14, 75, INK, false);
    g.drawString(
        font,
        board.fieldId(),
        imageWidth - 14 - font.width(board.fieldId()),
        75,
        0xFF814229,
        false);
    fit(g, village("location", board.location(), board.center()), 14, 86, imageWidth - 28);
    g.drawWordWrap(font, village("goal." + choice.id()), 14, 125, imageWidth - 28, INK);
    var reward = choice.reward(kind, board.stage());
    g.renderItem(reward, 13, 157);
    fit(
        g,
        village(
            "reward",
            reward.getCount(),
            reward.getHoverName(),
            choice.affinity > 0 ? "+" + choice.affinity : Integer.toString(choice.affinity)),
        34,
        162,
        imageWidth - 48);
    g.drawString(
        font,
        village(
            !board.eligible() ? "busy" : board.joined() == null ? "choose" : "joined",
            choice.label()),
        14,
        188,
        INK,
        false);
  }

  private void fit(GuiGraphics g, Component line, int x, int y, int width) {
    float scale = Math.min(1F, (float) width / Math.max(1, font.width(line)));
    g.pose().pushPose();
    g.pose().translate(x, y, 0);
    g.pose().scale(scale, scale, 1);
    g.drawString(font, line, 0, 0, INK, false);
    g.pose().popPose();
  }

  private void drawNumber(GuiGraphics g, int value, int y) {
    String number = value > 0 ? "+" + value : Integer.toString(value);
    int color = value < 0 ? 0xFF8B322A : value > 0 ? 0xFF36582F : INK;
    g.drawString(font, number, imageWidth - 15 - font.width(number), y, color, false);
  }
}
