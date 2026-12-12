package io.github.meistermods.dragonous.nest;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class NestEggBlock extends BaseEntityBlock {
  static final IntegerProperty COUNT = IntegerProperty.create("eggs", 1, 3);
  static final IntegerProperty FORM = IntegerProperty.create("form", 0, 3);
  static final IntegerProperty COLORS = IntegerProperty.create("colors", 0, 8);

  NestEggBlock() {
    super(
        Properties.of()
            .strength(.6F, 3)
            .noOcclusion()
            .sound(SoundType.BONE_BLOCK)
            .pushReaction(PushReaction.BLOCK));
    registerDefaultState(
        stateDefinition.any().setValue(COUNT, 1).setValue(FORM, 0).setValue(COLORS, 0));
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(COUNT, FORM, COLORS);
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new NestClutch(pos, state);
  }

  @Override
  public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
      Level level, BlockState state, BlockEntityType<T> type) {
    return level.isClientSide
        ? null
        : createTickerHelper(type, NestEggs.CLUTCH.get(), NestClutch::tick);
  }

  @Override
  public RenderShape getRenderShape(BlockState state) {
    return RenderShape.MODEL;
  }

  @Override
  public boolean canEntityDestroy(
      BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
    return false;
  }

  @Override
  public VoxelShape getShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
    int form = state.getValue(FORM), count = state.getValue(COUNT);
    int h =
        switch (form) {
          case 1 -> 6;
          case 2 -> 10;
          case 3 -> 7;
          default -> 9;
        };
    var shape = Block.box(5, 0, 7, 11, h, 13);
    if (count >= 2) shape = Shapes.or(shape, Block.box(1, 0, 1, 7, h - 1, 7));
    if (count >= 3) shape = Shapes.or(shape, Block.box(9, 0, 1, 15, h - 1, 7));
    return shape;
  }

  @Override
  public InteractionResult use(
      BlockState state,
      Level level,
      BlockPos pos,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    var held = player.getItemInHand(hand);
    if (hand != InteractionHand.MAIN_HAND || (!held.isEmpty() && !held.is(Items.HONEYCOMB)))
      return InteractionResult.PASS;
    if (player instanceof ServerPlayer server
        && level.getBlockEntity(pos) instanceof NestClutch c
        && !c.eggs.isEmpty()) {
      var egg = c.eggs.get(c.eggs.size() - 1);
      if (held.is(Items.HONEYCOMB)) {
        boolean entrusted =
            server.serverLevel().mayInteract(server, pos)
                && server.canReach(pos, 0)
                && NestEggs.entrust(server, pos, c, egg);
        if (entrusted && !server.getAbilities().instabuild) held.shrink(1);
        server.displayClientMessage(
            Component.translatable(entrusted ? "egg.dragonous.given" : "egg.dragonous.parents"),
            true);
      } else if (player.isShiftKeyDown() && player.getOffhandItem().isEmpty()) {
        if (!NestEggs.hatch(server.serverLevel(), pos, c, egg))
          server.displayClientMessage(Component.translatable("egg.dragonous.hatch_blocked"), true);
      } else {
        egg = NestRecovery.pickup(server, c, egg);
        NestEggs.remove(server.serverLevel(), pos, c, egg);
        NestEggs.give(server, egg);
      }
    }
    return InteractionResult.sidedSuccess(level.isClientSide);
  }

  @Override
  public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
    if (player instanceof ServerPlayer server
        && level.getBlockEntity(pos) instanceof NestClutch clutch) {
      for (var egg : List.copyOf(clutch.eggs)) NestEggs.give(server, egg);
      clutch.eggs.clear();
      clutch.setChanged();
    }
    super.playerWillDestroy(level, pos, state, player);
  }

  @Override
  public void onPlace(
      BlockState state, Level level, BlockPos pos, BlockState previous, boolean moving) {
    super.onPlace(state, level, pos, previous, moving);
    if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof NestClutch clutch)
      clutch.placement.onPlace(level);
  }

  @Override
  public void onRemove(
      BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
    if (!state.is(next.getBlock())
        && level instanceof ServerLevel server
        && !server.restoringBlockSnapshots
        && level.getBlockEntity(pos) instanceof NestClutch clutch)
      for (var egg : clutch.eggs) NestEggs.drop(server, pos, egg);
    super.onRemove(state, level, pos, next, moving);
  }
}
