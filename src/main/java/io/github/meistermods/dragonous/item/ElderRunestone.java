package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.DragonProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class ElderRunestone extends Block {
  ElderRunestone() {
    super(
        Properties.copy(Blocks.DEEPSLATE_BRICKS)
            .strength(6, 1200)
            .requiresCorrectToolForDrops()
            .lightLevel(state -> 11));
  }

  @Override
  public InteractionResult use(
      BlockState state,
      Level level,
      BlockPos pos,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !player.isAlive())
      return InteractionResult.PASS;
    var focus = player.getMainHandItem();
    if (!focus.isEmpty()
        && !focus.is(ModItems.DRAGON_FOCUS.get())
        && !focus.is(ModItems.ELDER_SEAL.get())) return InteractionResult.PASS;
    if (level instanceof ServerLevel server && player.canReach(pos, 0)) {
      var seal = player.getOffhandItem();
      if (!seal.is(ModItems.ELDER_SEAL.get()) || !focus.is(ModItems.DRAGON_FOCUS.get())) {
        player.displayClientMessage(Component.translatable("elder.dragonous.ritual"), true);
      } else if (DragonFocus.awaken(focus)) {
        if (player instanceof ServerPlayer caster) DragonProgress.award(caster, "awaken");
        if (!player.getAbilities().instabuild) seal.shrink(1);
        level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1F, 1.4F);
        server.sendParticles(
            ParticleTypes.END_ROD,
            pos.getX() + .5,
            pos.getY() + 1.1,
            pos.getZ() + .5,
            40,
            .5,
            .5,
            .5,
            .08);
        player.displayClientMessage(Component.translatable("elder.dragonous.awaken"), false);
      } else {
        player.displayClientMessage(Component.translatable("elder.dragonous.done"), true);
      }
    }
    return InteractionResult.sidedSuccess(level.isClientSide);
  }
}
