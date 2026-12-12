package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.item.DragonFocus;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.world.DragonNests;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class FrontierWeather {
  private static final int UPDRAFT_CEILING = 160;

  private FrontierWeather() {}

  private static boolean exposed(ServerPlayer player) {
    return player
            .serverLevel()
            .getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ())
        <= player.getBlockY();
  }

  @SubscribeEvent
  public static void tick(TickEvent.PlayerTickEvent event) {
    if (event.phase != TickEvent.Phase.END
        || !(event.player instanceof ServerPlayer player)
        || !player.isAlive()
        || player.isSpectator()
        || player.isCreative()
        || !player.level().dimension().equals(DragonNests.DRAGON_WILDS)) return;
    boolean lift =
        player.tickCount % 2 == 0
            && player.fallDistance > 0
            && player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ElytraItem;
    if (!lift && player.tickCount % 20 != 0) return;
    var region = Frontier.of(player.serverLevel().getBiome(player.blockPosition()));
    if (region == null) return;
    if (lift && region == Frontier.SKY_ISLES) {
      updraft(player);
      return;
    }
    if (player.tickCount % 20 == 0) expose(player, region);
  }

  static void updraft(ServerPlayer player) {
    var glider = player.getItemBySlot(EquipmentSlot.CHEST);
    if (player.getY() >= UPDRAFT_CEILING
        || player.fallDistance <= 0
        || player.onGround()
        || player.isPassenger()
        || player.isShiftKeyDown()
        || player.isInWaterOrBubble()
        || player.isFallFlying()
        || player.hasEffect(MobEffects.LEVITATION)
        || !(glider.getItem() instanceof ElytraItem)
        || !ElytraItem.isFlyEnabled(glider)
        || !exposed(player)) return;
    // A short vanilla lift followed by a free arc leaves time to open the glider
    // between gusts. Long runs of raw upward velocity disconnect survival players.
    double lift = Math.min(1, Math.max(.24, (UPDRAFT_CEILING - player.getY()) * .12));
    if (!player.addEffect(
        new MobEffectInstance(MobEffects.LEVITATION, 6, (int) (lift * 10), true, false, false)))
      return;
    var v = player.getDeltaMovement();
    player.setDeltaMovement(v.x, Math.max(v.y, lift), v.z);
    player.hurtMarked = true;
    player.fallDistance = 0;
    player
        .serverLevel()
        .sendParticles(
            ParticleTypes.CLOUD, player.getX(), player.getY(), player.getZ(), 4, .4, .08, .4, .01);
  }

  static void expose(ServerPlayer player, Frontier region) {
    var ride = player.getVehicle() instanceof DragonAnimal dragon ? dragon : null;
    switch (region) {
      case CRYSTAL_RIFT -> {
        if (ride != null && ride.getSpecies() == DragonSpecies.DRAKE && player.getY() < 72)
          player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false));
      }
      case EVERFROST -> {
        if (!exposed(player)
            || player.getItemBySlot(EquipmentSlot.FEET).is(Items.LEATHER_BOOTS)
            || warmth(player, DragonBreath.FIRE)) return;
        player.setTicksFrozen(
            Math.min(player.getTicksRequiredToFreeze() + 20, player.getTicksFrozen() + 60));
        if (player.getTicksFrozen() >= player.getTicksRequiredToFreeze())
          player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 0, true, false));
        warn(player, "frost");
      }
      case EMBER_BASIN -> {
        if (!exposed(player)
            || player.hasEffect(MobEffects.FIRE_RESISTANCE)
            || warmth(player, DragonBreath.ICE)) return;
        player.causeFoodExhaustion(.22f);
        warn(player, "heat");
      }
      case FORGOTTEN_FEN -> {
        if (!player.isInWaterOrBubble()
            || player.isPassenger()
            || warmth(player, DragonBreath.CURSE)) return;
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 65, 0, true, true));
        warn(player, "bog");
      }
      default -> {}
    }
  }

  private static void warn(ServerPlayer player, String hazard) {
    if (player.tickCount % 200 == 0)
      player.displayClientMessage(Component.translatable("atlas.dragonous." + hazard), true);
  }

  private static boolean warmth(ServerPlayer player, DragonBreath school) {
    if (player.getVehicle() instanceof DragonAnimal dragon
        && dragon.getSpecies() == DragonSpecies.DRAGON
        && DragonBreath.forNest(player.serverLevel(), dragon.getNest()) == school) return true;
    return DragonFocus.ward(player.getMainHandItem(), school, player.tickCount % 200 == 0)
        || DragonFocus.ward(player.getOffhandItem(), school, player.tickCount % 200 == 0);
  }

  /** The stone over a volcanic vent is a furnace which needs no fuel. */
  @SubscribeEvent
  public static void forge(PlayerInteractEvent.RightClickBlock event) {
    var player = event.getEntity();
    var level = event.getLevel();
    if (player.isSpectator()
        || !player.isAlive()
        || event.getHand() != InteractionHand.MAIN_HAND
        || !level.dimension().equals(DragonNests.DRAGON_WILDS)) return;
    var held = event.getItemStack();
    var result =
        held.is(Items.RAW_IRON)
            ? Items.IRON_INGOT
            : held.is(Items.RAW_COPPER)
                ? Items.COPPER_INGOT
                : held.is(Items.RAW_GOLD) ? Items.GOLD_INGOT : null;
    var pos = event.getPos();
    if (result == null
        || !player.canReach(pos, 0)
        || !level.getBlockState(pos).is(Blocks.CHISELED_STONE_BRICKS)
        || !level.getBiome(pos).is(Frontier.EMBER_BASIN.key())) return;
    if (player instanceof ServerPlayer visitor) {
      var world = visitor.serverLevel();
      var cell = Frontier.at(world.getSeed(), pos.getX(), pos.getZ());
      if (cell.region() != Frontier.EMBER_BASIN
          || !pos.equals(cell.center().below())
          || !level.mayInteract(player, pos)
          || player.getCooldowns().isOnCooldown(held.getItem())) return;
      player.getCooldowns().addCooldown(held.getItem(), 20);
      if (!player.getAbilities().instabuild) held.shrink(1);
      ModRewards.give(visitor, new ItemStack(result));
      world.sendParticles(
          ParticleTypes.FLAME,
          pos.getX() + .5,
          pos.getY() + 1.2,
          pos.getZ() + .5,
          10,
          .25,
          .1,
          .25,
          .04);
      world.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, .7F, 1.5F);
    }
    event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    event.setCanceled(true);
  }
}
