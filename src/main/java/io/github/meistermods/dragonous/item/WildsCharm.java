package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.world.DragonNests;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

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
    BlockPos departure = player.blockPosition();
    BlockPos anchor = outbound ? departure : destination.getSharedSpawnPos();
    if (!outbound && charm.hasTag() && charm.getTag().contains(RETURN_POS, Tag.TAG_LONG)) {
      anchor = BlockPos.of(charm.getTag().getLong(RETURN_POS));
    }
    Vec3 landing = findLanding(destination, anchor, !outbound);
    if (landing == null) return fail(player, charm, "no_safe_landing");
    player.teleportTo(
        destination, landing.x, landing.y, landing.z, Set.of(), player.getYRot(), player.getXRot());
    // A server's dimension-travel event can cancel the transfer.
    if (player.level() != destination) return fail(player, charm, "unavailable");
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
      var surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
      Vec3 safe = safeLanding(level, surface);
      if (safe != null) return safe;
    }
    return null;
  }

  @Nullable
  private static Vec3 safeLanding(ServerLevel level, BlockPos feet) {
    var border = level.getWorldBorder();
    if (!level.isInWorldBounds(feet) || !border.isWithinBounds(feet)) return null;
    Vec3 pos = DismountHelper.findSafeDismountLocation(EntityType.PLAYER, level, feet, true);
    if (pos == null) return null;
    var body = EntityType.PLAYER.getDimensions().makeBoundingBox(pos);
    if (body.minX < border.getMinX()
        || body.maxX > border.getMaxX()
        || body.minZ < border.getMinZ()
        || body.maxZ > border.getMaxZ()
        || body.minY < level.getMinBuildHeight()
        || body.maxY > level.getMaxBuildHeight()
        || level.containsAnyLiquid(body)
        || !level.noCollision(null, body)) return null;
    return pos;
  }
}
