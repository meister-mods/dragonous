package io.github.meistermods.dragonous.mixin;

import io.github.meistermods.dragonous.world.DragonNests;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
abstract class WildsSkyMixin {
  @Inject(
      method = {"getSkyColor", "m_171660_"},
      at = @At("RETURN"),
      cancellable = true,
      remap = false)
  private void dragonous$tintWildsSky(
      Vec3 position, float partialTick, CallbackInfoReturnable<Vec3> result) {
    if (!((ClientLevel) (Object) this).dimension().equals(DragonNests.DRAGON_WILDS)) return;
    Vec3 sky = result.getReturnValue();
    // The blue cast already fades with daylight and weather. Shift just that part towards rose.
    double blueCast = Math.max(0, sky.z - sky.x);
    if (blueCast > 0) {
      result.setReturnValue(new Vec3(sky.x + 0.84 * blueCast, sky.y, sky.z - 0.22 * blueCast));
    }
  }
}
