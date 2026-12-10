package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.entity.DragonPart;
import io.github.meistermods.dragonous.entity.DragonPattern;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.network.DragonPaintNetwork;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

public final class DragonPaintScreen extends Screen {
  private final DragonAnimal animal;
  private final DragonAnimal preview;
  private final DragonAppearance original;
  private DragonAppearance edited;
  private DragonPart part = DragonPart.BASE;
  private boolean patternTab;
  private boolean turning;
  private float yaw = 53.0F;
  private float pitch = -23.0F;
  private Button apply;
  private int left, top, panelWidth, panelHeight, previewWidth, paletteNoteY;

  public DragonPaintScreen(DragonAnimal animal) {
    super(Component.translatable("screen.dragonous.paint.title", animal.getDisplayName()));
    this.animal = animal;
    original = animal.getAppearance();
    edited = original;
    // This entity is never added to the level. Cancel and Escape can discard every edit.
    preview = Objects.requireNonNull(ModAnimals.type(animal.getSpecies()).create(animal.level()));
    CompoundTag stage = new CompoundTag();
    stage.putInt("GrowthStage", animal.getGrowthStage());
    preview.readAdditionalSaveData(stage);
    preview.setAppearance(edited);
    preview.yBodyRotO = preview.yBodyRot = 180;
    preview.yHeadRotO = preview.yHeadRot = 180;
    preview.setYRot(180);
  }

  @Override
  protected void init() {
    panelWidth = Math.min(424, width - 8);
    panelHeight = Math.min(220, height - 8);
    left = (width - panelWidth) / 2;
    top = (height - panelHeight) / 2;
    previewWidth = (panelWidth - 24) * 2 / 5;
    int controlsX = left + previewWidth + 14;
    int controlsWidth = left + panelWidth - 8 - controlsX;
    int half = (controlsWidth - 3) / 2;
    int secondX = controlsX + half + 3;
    int secondWidth = controlsWidth - half - 3;
    int tabsY = top + 25;
    addOption(
        controlsX,
        tabsY,
        half,
        20,
        "screen.dragonous.paint.palette",
        () -> !patternTab,
        null,
        () -> selectTab(false));
    addOption(
        secondX,
        tabsY,
        secondWidth,
        20,
        "screen.dragonous.paint.pattern",
        () -> patternTab,
        null,
        () -> selectTab(true));

    int rowsY = tabsY + 24;
    int footerY = top + panelHeight - 27;
    int rows = patternTab ? DragonPattern.values().length : DragonPart.values().length;
    int rowHeight = Math.min(20, (footerY - rowsY - 6) / rows - 2);
    if (patternTab) {
      int y = rowsY;
      for (DragonPattern pattern : DragonPattern.values()) {
        addOption(
            controlsX,
            y,
            controlsWidth,
            rowHeight,
            "pattern.dragonous." + pattern.id(),
            () -> edited.pattern() == pattern,
            null,
            () -> edit(edited.withPattern(pattern)));
        y += rowHeight + 2;
      }
    } else {
      int y = rowsY;
      for (DragonPart region : DragonPart.values()) {
        addOption(
            controlsX,
            y,
            half,
            rowHeight,
            "part.dragonous." + region.id(),
            () -> part == region,
            () -> edited.palette(region),
            () -> part = region);
        y += rowHeight + 2;
      }
      y = rowsY;
      for (DragonPalette palette : DragonPalette.values()) {
        addOption(
            secondX,
            y,
            secondWidth,
            rowHeight,
            "palette.dragonous." + palette.id(),
            () -> edited.palette(part) == palette,
            () -> palette,
            () -> edit(edited.withPalette(part, palette)));
        y += rowHeight + 2;
      }
      paletteNoteY = y + 5;
    }

    addRenderableWidget(
        Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
            .bounds(controlsX, footerY, half, 20)
            .build());
    apply =
        addRenderableWidget(
            Button.builder(
                    Component.translatable("screen.dragonous.paint.apply"),
                    button -> {
                      DragonPaintNetwork.apply(animal.getId(), original, edited);
                      onClose();
                    })
                .bounds(secondX, footerY, secondWidth, 20)
                .build());
    apply.active = !edited.equals(original);
  }

  private void selectTab(boolean pattern) {
    if (patternTab != pattern) {
      patternTab = pattern;
      rebuildWidgets();
    }
  }

  private void edit(DragonAppearance appearance) {
    edited = appearance;
    preview.setAppearance(appearance);
    apply.active = !edited.equals(original);
  }

  private void addOption(
      int x,
      int y,
      int w,
      int h,
      String key,
      BooleanSupplier selected,
      Supplier<DragonPalette> swatch,
      Runnable onPress) {
    addRenderableWidget(
        new OptionButton(x, y, w, h, Component.translatable(key), selected, swatch, onPress));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public void tick() {
    if (!animal.isAlive() || minecraft.level != animal.level()) {
      onClose();
      return;
    }
    preview.tickCount++;
  }

  @Override
  public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    renderBackground(graphics);
    graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xFF141719);
    graphics.renderOutline(left, top, panelWidth, panelHeight, 0xFF767B7B);
    graphics.drawString(
        font,
        font.plainSubstrByWidth(title.getString(), panelWidth - 18),
        left + 9,
        top + 9,
        0xFFFFFF);
    int x = left + 7;
    int y = top + 25;
    int h = panelHeight - 32;
    graphics.fillGradient(x, y, x + previewWidth, y + h, 0xFF34424A, 0xFF22292E);
    graphics.enableScissor(x, y, x + previewWidth, y + h - 16);
    // Neutral wingspan and nose-to-tail length, expressed in multiples of the model's height.
    float angle = yaw * Mth.DEG_TO_RAD;
    float side = Mth.sin(angle);
    float front = Mth.cos(angle);
    float wingspan =
        switch (animal.getSpecies()) {
          case DRAGON, WYVERN, SKY_DRAGON -> 2.65F;
          case DRAKE -> 1.25F;
        };
    float length =
        switch (animal.getSpecies()) {
          case DRAGON, WYVERN -> 2.1F;
          case DRAKE -> 3.45F;
          case SKY_DRAGON -> 2.6F;
        };
    float breadth = Math.abs(wingspan * front);
    float profile = Math.abs(length * side);
    float extent = Math.max(breadth, profile) + 0.35F * Math.min(breadth, profile);
    float height = preview.getBbHeight();
    float maxHeight = 1 + Mth.abs(Mth.sin(pitch * Mth.DEG_TO_RAD)) * Math.max(wingspan, length);
    int scale =
        Math.max(
            1,
            (int)
                Math.min((previewWidth - 14) / (height * extent), (h - 24) / (height * maxHeight)));
    float tailOffset =
        height
            * switch (animal.getSpecies()) {
              case DRAGON, WYVERN -> 0.32F;
              case DRAKE -> 0.56F;
              case SKY_DRAGON -> 0.09F;
            };
    Quaternionf view =
        new Quaternionf()
            .rotationZ(Mth.PI)
            .rotateX(pitch * Mth.DEG_TO_RAD)
            .rotateY(yaw * Mth.DEG_TO_RAD);
    float tailWeight = Math.max(0, Math.abs(side) - Math.abs(front));
    int centerX = x + previewWidth / 2 + Math.round(scale * tailOffset * side * tailWeight);
    InventoryScreen.renderEntityInInventory(
        graphics,
        centerX,
        y + (h - 16) / 2 + (int) (preview.getBbHeight() * scale * 0.46F),
        scale,
        view,
        null,
        preview);
    graphics.disableScissor();
    graphics.drawCenteredString(
        font,
        Component.translatable("screen.dragonous.paint.rotate"),
        x + previewWidth / 2,
        y + h - 12,
        0xC3CCCF);
    if (!patternTab) {
      int controlsX = left + previewWidth + 14;
      var lines =
          font.split(
              Component.translatable("screen.dragonous.paint.derived"),
              left + panelWidth - 8 - controlsX);
      if (paletteNoteY + lines.size() * font.lineHeight <= top + panelHeight - 30) {
        int lineY = paletteNoteY;
        for (var line : lines) {
          graphics.drawString(font, line, controlsX, lineY, 0xB6C0C0, false);
          lineY += font.lineHeight;
        }
      }
    }
    super.render(graphics, mouseX, mouseY, partialTick);
  }

  @Override
  public boolean mouseClicked(double x, double y, int button) {
    if (button == 0
        && x >= left + 7
        && x < left + 7 + previewWidth
        && y >= top + 25
        && y < top + panelHeight - 7) {
      turning = true;
      return true;
    }
    return super.mouseClicked(x, y, button);
  }

  @Override
  public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
    if (button == 0 && turning) {
      yaw += (float) dx * 1.5F;
      pitch = Mth.clamp(pitch + (float) dy, -60.0F, 65.0F);
      return true;
    }
    return super.mouseDragged(x, y, button, dx, dy);
  }

  @Override
  public boolean mouseReleased(double x, double y, int button) {
    if (button == 0 && turning) {
      turning = false;
      return true;
    }
    return super.mouseReleased(x, y, button);
  }

  private static final class OptionButton extends Button {
    private final BooleanSupplier selected;
    private final Supplier<DragonPalette> swatch;

    OptionButton(
        int x,
        int y,
        int w,
        int h,
        Component label,
        BooleanSupplier selected,
        Supplier<DragonPalette> swatch,
        Runnable action) {
      super(x, y, w, h, label, ignored -> action.run(), DEFAULT_NARRATION);
      this.selected = selected;
      this.swatch = swatch;
    }

    @Override
    public void renderString(GuiGraphics graphics, Font font, int color) {
      int x = getX();
      int y = getY() + getHeight() / 2;
      int start = x + 4;
      if (swatch != null) {
        DragonPalette palette = swatch.get();
        graphics.fill(start, y - 4, start + 13, y + 4, 0xFF222222);
        graphics.fill(start + 1, y - 3, start + 6, y + 3, DragonPaintTextures.swatch(palette, 0));
        graphics.fill(start + 6, y - 3, start + 9, y + 3, DragonPaintTextures.swatch(palette, 5));
        graphics.fill(start + 9, y - 3, start + 12, y + 3, DragonPaintTextures.swatch(palette, 7));
        start += 15;
      }
      renderScrollingString(
          graphics, font, getMessage(), start, getY(), x + width - 12, getY() + height, color);
      if (selected.getAsBoolean()) {
        int mark = x + width - 9;
        graphics.fill(mark, y, mark + 2, y + 2, 0xFFCBED9A);
        graphics.fill(mark + 2, y + 2, mark + 3, y + 3, 0xFFCBED9A);
        for (int i = 0; i < 4; i++) {
          graphics.fill(mark + 3 + i, y + 1 - i, mark + 4 + i, y + 3 - i, 0xFFCBED9A);
        }
      }
    }

    @Override
    protected MutableComponent createNarrationMessage() {
      return selected.getAsBoolean()
          ? Component.translatable("narrator.select", getMessage())
          : super.createNarrationMessage();
    }
  }
}
