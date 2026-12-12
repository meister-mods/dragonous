package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.common.ForgeHooks;

final class WildsCharm extends Item {
  private static final String RETURN_POS = "OverworldReturn";
  private static final int SURFACE_SEARCH_RADIUS = 16;

  WildsCharm(Properties properties) {
    super(properties);
  }

  @Override
  public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
    ItemStack charm = user.getItemInHand(hand);
    if (user.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(charm);
    if (!(user instanceof ServerPlayer player))
      return InteractionResultHolder.sidedSuccess(charm, true);
    boolean outbound = level.dimension().equals(Level.OVERWORLD);
    if (!outbound && !level.dimension().equals(DragonNests.DRAGON_WILDS)) {
      return fail(player, charm, "wrong_dimension");
    }
    var destination = player.server.getLevel(outbound ? DragonNests.DRAGON_WILDS : Level.OVERWORLD);
    if (destination == null) return fail(player, charm, "unavailable");
    DragonAnimal companion = null;
    if (player.isShiftKeyDown()) {
      var partners =
          level.getEntitiesOfClass(
              DragonAnimal.class, player.getBoundingBox().inflate(6), d -> d.canTravelWith(player));
      if (partners.size() != 1 || player.isPassenger() || player.isSpectator() || !player.isAlive())
        return fail(player, charm, "partner");
      companion = partners.get(0);
    }
    BlockPos departure = player.blockPosition();
    BlockPos anchor = outbound ? departure : destination.getSharedSpawnPos();
    if (!outbound && charm.hasTag() && charm.getTag().contains(RETURN_POS, Tag.TAG_LONG)) {
      anchor = BlockPos.of(charm.getTag().getLong(RETURN_POS));
    }
    var platform = new ArrayList<BlockPos>(9);
    Vec3 landing = findLanding(destination, anchor, !outbound);
    if (landing == null) landing = buildLandingPlatform(destination, anchor, platform);
    if (landing == null) return fail(player, charm, "no_safe_landing");
    DragonAnimal arrival = null;
    try {
      if (companion != null) {
        arrival = reserve(player, companion, destination, landing);
        if (arrival == null) return fail(player, charm, "blocked");
      }
      player.teleportTo(
          destination,
          landing.x,
          landing.y,
          landing.z,
          Set.of(),
          player.getYRot(),
          player.getXRot());
      if (player.level() != destination) return fail(player, charm, "unavailable");
    } finally {
      // The source stays intact if either dimension event or the destination spawn is denied.
      if (player.level() != destination) {
        if (arrival != null) arrival.discard();
        removePlatform(destination, platform);
      }
    }
    if (companion != null) {
      companion.remove(Entity.RemovalReason.CHANGED_DIMENSION);
      DragonProgress.award(player, "passage");
    }
    if (outbound) {
      charm.getOrCreateTag().putLong(RETURN_POS, departure.asLong());
    } else {
      charm.removeTagKey(RETURN_POS);
    }
    player.fallDistance = 0;
    player.setDeltaMovement(Vec3.ZERO);
    player.hurtMarked = true;
    player.getCooldowns().addCooldown(this, 40);
    return InteractionResultHolder.consume(charm);
  }

  @Override
  public void appendHoverText(
      ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
    lines.add(Component.translatable("message.dragonous.wilds_charm.companion"));
  }

  // Vanilla changes dimensions by recreating a mob. Reserve the new entity before retiring the old
  // one, so a Forge veto cannot strand the rider, drop the pack, or remove the only copy of a pet.
  @Nullable
  private static DragonAnimal reserve(
      ServerPlayer owner, DragonAnimal d, ServerLevel world, Vec3 landing) {
    if (world.getEntity(d.getUUID()) != null
        || !ForgeHooks.onTravelToDimension(d, world.dimension())
        || !d.canTravelWith(owner)) return null;
    var playerBox = EntityType.PLAYER.getDimensions().makeBoundingBox(landing);
    for (var at : BlockPos.withinManhattan(BlockPos.containing(landing), 5, 2, 5)) {
      if (!world.hasChunksAt(at.offset(-1, 0, -1), at.offset(1, 0, 1))
          || !world.getWorldBorder().isWithinBounds(at)) continue;
      var floor = world.getBlockState(at.below());
      if (!floor.isFaceSturdy(world, at.below(), Direction.UP)
          || !floor.getFluidState().isEmpty()
          || d.getType().isBlockDangerous(floor)
          || floor.is(Blocks.MAGMA_BLOCK)) continue;
      var pos = Vec3.atBottomCenterOf(at);
      var body = d.getBoundingBox().move(pos.subtract(d.position()));
      var border = world.getWorldBorder();
      if (playerBox.intersects(body)
          || body.minY < world.getMinBuildHeight()
          || body.maxY > world.getMaxBuildHeight()
          || body.minX < border.getMinX()
          || body.maxX > border.getMaxX()
          || body.minZ < border.getMinZ()
          || body.maxZ > border.getMaxZ()
          || !world.noCollision(null, body)
          || world.containsAnyLiquid(body)
          || world.getBlockStates(body).anyMatch(d.getType()::isBlockDangerous)) continue;
      var moved = ModAnimals.type(d.getSpecies()).create(world);
      if (moved == null) return null;
      moved.restoreFrom(d);
      moved.moveTo(pos.x, pos.y, pos.z, d.getYRot(), 0);
      moved.setDeltaMovement(Vec3.ZERO);
      moved.fallDistance = 0;
      moved.arriveFrom(d, at.immutable());
      moved.setPortalCooldown();
      return world.addFreshEntity(moved) ? moved : null;
    }
    return null;
  }

  private InteractionResultHolder<ItemStack> fail(
      ServerPlayer player, ItemStack charm, String reason) {
    player.displayClientMessage(
        Component.translatable("message.dragonous.wilds_charm." + reason), true);
    player.getCooldowns().addCooldown(this, 10);
    return InteractionResultHolder.fail(charm);
  }

  @Nullable
  private static Vec3 findLanding(ServerLevel level, BlockPos anchor, boolean preferSavedHeight) {
    if (preferSavedHeight) {
      // A return point may be indoors or underground, away from the surface heightmap.
      for (var pos : BlockPos.withinManhattan(anchor, 2, 2, 2)) {
        Vec3 safe = safeLanding(level, pos);
        if (safe != null) return safe;
      }
    }
    for (var column :
        BlockPos.spiralAround(anchor, SURFACE_SEARCH_RADIUS, Direction.EAST, Direction.SOUTH)) {
      if (!level.getWorldBorder().isWithinBounds(column)) continue;
      int y = surfaceHeight(level, column, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
      Vec3 safe = safeLanding(level, column.atY(y));
      if (safe != null) return safe;
      int canopy = surfaceHeight(level, column, Heightmap.Types.MOTION_BLOCKING);
      if (canopy != y) {
        safe = safeLanding(level, column.atY(canopy));
        if (safe != null) return safe;
      }
    }
    return null;
  }

  private static int surfaceHeight(ServerLevel level, BlockPos column, Heightmap.Types type) {
    // Level.getHeight returns minimum build height for a destination chunk that is not loaded yet.
    return level.getChunkAt(column).getHeight(type, column.getX() & 15, column.getZ() & 15) + 1;
  }

  @Nullable
  private static Vec3 buildLandingPlatform(
      ServerLevel level, BlockPos anchor, List<BlockPos> placed) {
    var border = level.getWorldBorder();
    for (var center :
        BlockPos.spiralAround(anchor, SURFACE_SEARCH_RADIUS, Direction.EAST, Direction.SOUTH)) {
      var corner = center.offset(-1, 0, -1);
      var opposite = center.offset(1, 0, 1);
      if (corner.getX() < border.getMinX()
          || corner.getZ() < border.getMinZ()
          || opposite.getX() + 1 > border.getMaxX()
          || opposite.getZ() + 1 > border.getMaxZ()) continue;
      int y = level.getMinBuildHeight();
      for (var column : BlockPos.betweenClosed(corner, opposite)) {
        y = Math.max(y, surfaceHeight(level, column, Heightmap.Types.WORLD_SURFACE));
      }
      if (y == level.getMinBuildHeight()) y = level.getSeaLevel();
      if (y + 3 > level.getMaxBuildHeight()) continue;
      Vec3 landing = Vec3.atBottomCenterOf(center.atY(y + 1));
      var footprint = new AABB(corner.atY(y), opposite.atY(y).offset(1, 1, 1));
      if (!canStandAt(level, landing) || !level.isUnobstructed(null, Shapes.create(footprint)))
        continue;
      for (var pos : BlockPos.betweenClosed(corner.atY(y), opposite.atY(y))) {
        if (!level.isEmptyBlock(pos)
            || !level.setBlock(pos, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL)) break;
        placed.add(pos.immutable());
      }
      if (placed.size() == 9) return landing;
      removePlatform(level, placed);
    }
    return null;
  }

  private static void removePlatform(ServerLevel level, List<BlockPos> placed) {
    for (var pos : placed) {
      if (level.getBlockState(pos).is(Blocks.DIRT)) level.removeBlock(pos, false);
    }
    placed.clear();
  }

  @Nullable
  private static Vec3 safeLanding(ServerLevel level, BlockPos feet) {
    var border = level.getWorldBorder();
    if (!level.isInWorldBounds(feet) || !border.isWithinBounds(feet)) return null;
    Vec3 pos = DismountHelper.findSafeDismountLocation(EntityType.PLAYER, level, feet, true);
    return pos != null && canStandAt(level, pos) ? pos : null;
  }

  private static boolean canStandAt(ServerLevel level, Vec3 pos) {
    var border = level.getWorldBorder();
    var body = EntityType.PLAYER.getDimensions().makeBoundingBox(pos);
    return body.minX >= border.getMinX()
        && body.maxX <= border.getMaxX()
        && body.minZ >= border.getMinZ()
        && body.maxZ <= border.getMaxZ()
        && body.minY >= level.getMinBuildHeight()
        && body.maxY <= level.getMaxBuildHeight()
        && !level.containsAnyLiquid(body)
        && level.noCollision(null, body);
  }
}
