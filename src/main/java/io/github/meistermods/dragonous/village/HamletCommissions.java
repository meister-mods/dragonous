package io.github.meistermods.dragonous.village;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.HamletResident;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class HamletCommissions {
  static final int ACCEPT = 0, DELIVER = 1, CANCEL = 2;
  private static final int RESTOCK_TICKS = 24000;

  private HamletCommissions() {}

  // Forge carries PlayerPersisted across death. Vanilla saves the owning player's UUID file.
  private static CompoundTag child(CompoundTag parent, String key) {
    if (!parent.contains(key, Tag.TAG_COMPOUND)) parent.put(key, new CompoundTag());
    return parent.getCompound(key);
  }

  private static CompoundTag journal(ServerPlayer player) {
    return child(
        child(player.getPersistentData(), Player.PERSISTED_NBT_TAG), "dragonous:commissions");
  }

  @Nullable
  static HamletOccupation active(ServerPlayer player) {
    return HamletOccupation.byId(journal(player).getString("Active"));
  }

  static int remaining(ServerPlayer player, HamletOccupation job) {
    long end = journal(player).getLong(job.id);
    return (int) Mth.clamp(end - player.server.overworld().getGameTime(), 0L, (long) RESTOCK_TICKS);
  }

  static int progress(ServerPlayer player, HamletOccupation job) {
    if (job == HamletOccupation.HUNTER)
      return active(player) == job && journal(player).getBoolean("WyvernKilled") ? 1 : 0;
    int count = 0;
    var inventory = player.getInventory();
    for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
      var stack = inventory.getItem(slot);
      if (job.accepts(stack)) count += stack.getCount();
      if (count >= job.required) return job.required;
    }
    return count;
  }

  static boolean act(ServerPlayer player, HamletResident resident, int action) {
    var job = resident.occupation();
    var current = active(player);
    var log = journal(player);
    if (!resident.canGiveWork(player) || player.isSpectator()) return false;
    if (action == ACCEPT && current == null && remaining(player, job) == 0) {
      log.putString("Active", job.id);
      log.remove("WyvernKilled");
      return true;
    }
    if (action == CANCEL && current != null) {
      log.remove("Active");
      log.remove("WyvernKilled");
      return true;
    }
    if (action != DELIVER || current != job || progress(player, job) < job.required) return false;
    if (job != HamletOccupation.HUNTER) {
      int left = job.required;
      var inventory = player.getInventory();
      for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
        var stack = inventory.getItem(slot);
        if (!job.accepts(stack)) continue;
        int used = Math.min(stack.getCount(), left);
        stack.shrink(used);
        left -= used;
        if (left == 0) break;
      }
      inventory.setChanged();
    }
    log.remove("Active");
    log.remove("WyvernKilled");
    log.putLong(job.id, player.server.overworld().getGameTime() + RESTOCK_TICKS);
    var reward = job.reward();
    var notice =
        Component.translatable(
            "commission.dragonous.completed", reward.getHoverName(), reward.getCount());
    if (!player.getInventory().add(reward)) {
      var dropped = player.drop(reward, false);
      if (dropped != null) dropped.setTarget(player.getUUID());
    }
    player.serverLevel().onReputationEvent(ReputationEventType.TRADE, player, resident);
    if (job.affinity != 0)
      DragonReputation.get(player.server).adjust(player.getUUID(), job.affinity);
    player.displayClientMessage(notice, true);
    return true;
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void onKill(LivingDeathEvent event) {
    if (event.getEntity() instanceof DragonAnimal dragon
        && dragon.getSpecies() == DragonSpecies.WYVERN
        && event.getSource().getEntity() instanceof ServerPlayer hunter
        && active(hunter) == HamletOccupation.HUNTER
        && !journal(hunter).getBoolean("WyvernKilled")) {
      journal(hunter).putBoolean("WyvernKilled", true);
      hunter.displayClientMessage(
          Component.translatable("commission.dragonous.kill_credit"), false);
    }
  }
}
