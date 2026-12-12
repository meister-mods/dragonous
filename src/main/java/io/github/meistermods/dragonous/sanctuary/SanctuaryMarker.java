package io.github.meistermods.dragonous.sanctuary;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.DragonHorn;
import io.github.meistermods.dragonous.item.ModItems;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class SanctuaryMarker extends BaseEntityBlock {
  private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
      DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Dragonous.MOD_ID);
  static final RegistryObject<BlockEntityType<Sanctuary>> TYPE =
      ENTITIES.register(
          "sanctuary_marker",
          () ->
              BlockEntityType.Builder.of(Sanctuary::new, ModItems.SANCTUARY_MARKER.get())
                  .build(null));

  public static void register(IEventBus bus) {
    ENTITIES.register(bus);
  }

  public SanctuaryMarker() {
    super(
        Properties.copy(Blocks.DARK_OAK_PLANKS)
            .strength(3)
            .lightLevel(s -> 8)
            .pushReaction(PushReaction.BLOCK));
  }

  @Override
  public RenderShape getRenderShape(BlockState state) {
    return RenderShape.MODEL;
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new Sanctuary(pos, state);
  }

  @Override
  @Nullable
  public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
      Level level, BlockState state, BlockEntityType<T> type) {
    return level.isClientSide ? null : createTickerHelper(type, TYPE.get(), Sanctuary::tick);
  }

  @Override
  public void setPlacedBy(
      Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
    super.setPlacedBy(level, pos, state, placer, stack);
    if (placer instanceof ServerPlayer owner && level.getBlockEntity(pos) instanceof Sanctuary post)
      post.placement.submit(level, () -> post.claim(owner));
  }

  @Override
  public void onPlace(
      BlockState state, Level level, BlockPos pos, BlockState previous, boolean moving) {
    super.onPlace(state, level, pos, previous, moving);
    if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Sanctuary post)
      post.placement.onPlace(level);
  }

  @Override
  public InteractionResult use(
      BlockState state,
      Level level,
      BlockPos pos,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    var stack = player.getItemInHand(hand);
    if (hand != InteractionHand.MAIN_HAND
        || player.isSpectator()
        || !player.isAlive()
        || !player.canReach(pos, 0)
        || !(stack.isEmpty()
            || stack.getItem() instanceof DragonHorn
            || stack.is(ModItems.DRAGON_FOCUS.get()))) return InteractionResult.PASS;
    if (player instanceof ServerPlayer owner
        && level.getBlockEntity(pos) instanceof Sanctuary post) {
      if (!level.mayInteract(player, pos) || !post.belongsTo(owner))
        player.displayClientMessage(Component.translatable("sanctuary.dragonous.private"), true);
      else post.inspect(owner, stack);
    }
    return InteractionResult.sidedSuccess(level.isClientSide);
  }

  @Override
  public void onRemove(
      BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
    if (!state.is(next.getBlock())
        && level instanceof ServerLevel server
        && !server.restoringBlockSnapshots
        && level.getBlockEntity(pos) instanceof Sanctuary post)
      Containers.dropContents(server, pos, post.supplies());
    super.onRemove(state, level, pos, next, moving);
  }
}
