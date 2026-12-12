package io.github.meistermods.dragonous.client;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.HamletResident;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID, value = Dist.CLIENT)
public final class FieldNames {
  @SubscribeEvent
  public static void identify(RenderNameTagEvent event) {
    var mc = Minecraft.getInstance();
    var subject = event.getEntity();
    if (mc.player == null
        || !mc.player.isShiftKeyDown()
        || mc.crosshairPickEntity != subject
        || subject.isInvisibleTo(mc.player)
        || mc.options.hideGui) return;
    if (subject instanceof DragonAnimal || subject instanceof HamletResident) {
      event.setContent(
          event
              .getContent()
              .copy()
              .append(" " + MenuNumbers.displayId(MenuNumbers.fieldId(subject.getUUID()))));
      event.setResult(Event.Result.ALLOW);
    }
  }

  private FieldNames() {}
}
