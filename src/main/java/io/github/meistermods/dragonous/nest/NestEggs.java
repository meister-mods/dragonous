package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class NestEggs {
  private static final DeferredRegister<Block> BLOCKS =
      DeferredRegister.create(ForgeRegistries.BLOCKS, Dragonous.MOD_ID);
  private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
      DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Dragonous.MOD_ID);
  static final RegistryObject<NestEggBlock> BLOCK = BLOCKS.register("nest_egg", NestEggBlock::new);
  static final RegistryObject<BlockEntityType<NestClutch>> CLUTCH =
      ENTITIES.register(
          "nest_egg", () -> BlockEntityType.Builder.of(NestClutch::new, BLOCK.get()).build(null));

  public static void register(IEventBus bus) {
    BLOCKS.register(bus);
    ENTITIES.register(bus);
  }

  private NestEggs() {}

  public static boolean placeInitial(
      WorldGenLevel level,
      BlockPos center,
      DragonSpecies species,
      DragonAppearance family,
      RandomSource random) {
    if (!level.getBlockState(center).canBeReplaced()) return false;
    return lay(
        level,
        GlobalPos.of(level.getLevel().dimension(), center.immutable()),
        species,
        family,
        random);
  }

  private static boolean lay(
      LevelAccessor level,
      GlobalPos home,
      DragonSpecies species,
      DragonAppearance family,
      RandomSource random) {
    int count = 1 + random.nextInt(3);
    var eggs = new ArrayList<NestEgg>(count);
    for (int i = 0; i < count; i++) {
      eggs.add(NestEgg.create(home, species, family, random, true));
    }
    // WorldGenRegion may create a fresh block entity on every setBlock call.
    return writeClutch(level, home.pos(), eggs);
  }

  static boolean place(LevelAccessor level, BlockPos pos, NestEgg egg) {
    var old = level.getBlockState(pos);
    var before = level.getBlockEntity(pos) instanceof NestClutch clutch ? clutch : null;
    int count = before == null ? 0 : before.eggs.size();
    if (count >= 3 || (!old.is(BLOCK.get()) && !old.canBeReplaced())) return false;
    if (count > 0) {
      var first = before.eggs.get(0);
      if (!first.home().equals(egg.home())
          || first.species() != egg.species()
          || first.wild() != egg.wild()
          || first.shell() != egg.shell()
          || first.bands() != egg.bands()
          || before.eggs.stream().anyMatch(e -> e.id().equals(egg.id()))) return false;
    }
    var eggs = before == null ? new ArrayList<NestEgg>() : new ArrayList<>(before.eggs);
    eggs.add(egg);
    return writeClutch(level, pos, eggs);
  }

  private static boolean writeClutch(LevelAccessor level, BlockPos pos, List<NestEgg> eggs) {
    var egg = eggs.get(0);
    var state =
        BLOCK
            .get()
            .defaultBlockState()
            .setValue(NestEggBlock.COUNT, eggs.size())
            .setValue(NestEggBlock.FORM, egg.species().ordinal())
            .setValue(
                NestEggBlock.COLORS,
                egg.shell().ordinal() * DragonPalette.values().length + egg.bands().ordinal());
    if (!level.setBlock(pos, state, Block.UPDATE_ALL)
        || !(level.getBlockEntity(pos) instanceof NestClutch clutch)) return false;
    clutch.eggs.clear();
    clutch.eggs.addAll(eggs);
    if (level instanceof ServerLevel) clutch.setChanged();
    return true;
  }

  static void remove(ServerLevel level, BlockPos pos, NestClutch clutch, NestEgg egg) {
    clutch.eggs.remove(egg);
    if (clutch.eggs.isEmpty()) level.removeBlock(pos, false);
    else {
      clutch.setChanged();
      level.setBlock(
          pos,
          clutch.getBlockState().setValue(NestEggBlock.COUNT, clutch.eggs.size()),
          Block.UPDATE_ALL);
    }
  }

  static void give(ServerPlayer player, NestEgg egg) {
    take(player, egg);
    var stack = egg.item();
    if (!player.getInventory().add(stack)) player.drop(stack, false);
  }

  static void take(ServerPlayer player, NestEgg egg) {
    if (!egg.wild() || !NestHistory.get(player.server).take(egg, player.getUUID())) return;
    DragonReputation.get(player.server).adjust(player.getUUID(), -40);
    var level = player.serverLevel();
    if (!egg.home().dimension().equals(level.dimension())
        || player.isCreative()
        || player.isSpectator()) return;
    // The whole loaded family defends the nest, including members currently roaming away from it.
    for (var entity : level.getAllEntities()) {
      if (entity instanceof DragonAnimal dragon
          && dragon.isAlive()
          && dragon.getNest().equals(egg.home().pos())
          && dragon.canAttack(player)) dragon.setTarget(player);
    }
  }

  static void drop(ServerLevel level, BlockPos pos, NestEgg egg) {
    NestHistory.get(level.getServer()).displaced(egg, null);
    var item =
        new ItemEntity(level, pos.getX() + .5, pos.getY() + .25, pos.getZ() + .5, egg.item());
    item.setDefaultPickUpDelay();
    level.addFreshEntity(item);
  }

  public static boolean isWanted(DragonAnimal dragon, ServerPlayer player) {
    return NestHistory.get(player.server)
        .wanted(GlobalPos.of(dragon.level().dimension(), dragon.getNest()), player.getUUID());
  }

  @Nullable
  public static Player findThief(ServerLevel level, DragonAnimal dragon) {
    var history = NestHistory.get(level.getServer());
    var home = GlobalPos.of(level.dimension(), dragon.getNest());
    if (history.cases(home).isEmpty()) return null;
    if (dragon.getTarget() instanceof Player current
        && canDefend(dragon, current)
        && history.wanted(home, current.getUUID())) return current;
    return level.getNearestPlayer(
        dragon.getX(),
        dragon.getY(),
        dragon.getZ(),
        32,
        e -> e instanceof Player p && canDefend(dragon, p) && history.wanted(home, p.getUUID()));
  }

  private static boolean canDefend(DragonAnimal dragon, Player player) {
    return player.isAlive()
        && !player.isCreative()
        && !player.isSpectator()
        && dragon.level() == player.level()
        && dragon.canAttack(player);
  }

  public static void tickFamily(ServerLevel level, DragonAnimal dragon) {
    if ((dragon.tickCount + dragon.getId()) % 200 == 0)
      observeFamily(level, dragon, level.getGameTime());
  }

  static void observeFamily(ServerLevel level, DragonAnimal dragon, long now) {
    if (dragon.getGrowthStage() != DragonAnimal.ADULT_STAGE) return;
    BlockPos center = dragon.getNest();
    if (!center.closerToCenterThan(dragon.position(), 24) || !level.hasChunkAt(center)) return;
    var home = GlobalPos.of(level.dimension(), center);
    var history = NestHistory.get(level.getServer());
    if (!level.getBlockState(center).canBeReplaced() || !level.getFluidState(center).isEmpty()) {
      history.resetPair(home);
      return;
    }
    var mates =
        level.getEntitiesOfClass(
            DragonAnimal.class,
            new AABB(center).inflate(24),
            mate ->
                mate.isAlive()
                    && mate.getSpecies() == dragon.getSpecies()
                    && mate.getNest().equals(center)
                    && mate.getGrowthStage() == DragonAnimal.ADULT_STAGE
                    && mate.isFemale() != dragon.isFemale()
                    && center.closerToCenterThan(mate.position(), 24));
    if (mates.isEmpty()) {
      history.resetPair(home);
      return;
    }
    if (history.observePair(home, now)
        && lay(level, home, dragon.getSpecies(), dragon.getAppearance(), dragon.getRandom()))
      history.resetPair(home);
  }

  @SubscribeEvent
  public static void itemPickup(PlayerEvent.ItemPickupEvent event) {
    if (event.getEntity() instanceof ServerPlayer player) {
      var egg = NestEgg.fromItem(event.getStack());
      if (egg != null) take(player, egg);
    }
  }

  @SubscribeEvent
  public static void playerRespawn(PlayerEvent.Clone event) {
    if (event.isWasDeath() && event.getEntity() instanceof ServerPlayer player)
      NestHistory.get(player.server).died(player.getUUID());
  }
}
