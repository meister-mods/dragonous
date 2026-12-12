package io.github.meistermods.dragonous.mixin;

import io.github.meistermods.dragonous.village.ResidentRelations;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
abstract class VillagerGossipMixin {
  // Forge 1.20.1 uses official names in development and SRG names in packaged games.
  @Inject(
      method = {"gossip", "m_35411_"},
      at = @At("HEAD"),
      cancellable = true,
      remap = false)
  private void dragonous$checkLanguage(
      ServerLevel level, Villager speaker, long time, CallbackInfo ci) {
    Villager listener = (Villager) (Object) this;
    if (ResidentRelations.differentCultures(listener, speaker)
        || ResidentRelations.invading(listener, speaker)
        || ResidentRelations.invading(speaker, listener)) ci.cancel();
  }

  // Vanilla selects murder witnesses from the victim's brain. Foreign witnesses must personally
  // see both participants at the time of the crime, which ResidentRelations checks separately.
  @ModifyArg(
      method = {"tellWitnessesThatIWasMurdered", "m_35420_"},
      at =
          @At(
              value = "INVOKE",
              target = "Ljava/lang/Iterable;forEach(Ljava/util/function/Consumer;)V"),
      index = 0,
      remap = false)
  private Consumer<LivingEntity> dragonous$filterWitnesses(Consumer<LivingEntity> notifyWitness) {
    Villager victim = (Villager) (Object) this;
    return witness -> {
      if (!(witness instanceof Villager villager)
          || (!ResidentRelations.differentCultures(victim, villager)
              && !ResidentRelations.invading(victim, villager))) {
        notifyWitness.accept(witness);
      }
    };
  }
}
