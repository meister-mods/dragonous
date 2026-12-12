package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonMorph;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.frontier.Chronicle;
import io.github.meistermods.dragonous.frontier.RegionalEcology;
import io.github.meistermods.dragonous.item.DragonBook;
import io.github.meistermods.dragonous.item.ModRewards;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import io.github.meistermods.dragonous.world.DragonNests;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class NestEggs {
  private static final int LOCAL_FAMILY_LIMIT = 8;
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
      DragonAnimal first,
      DragonAnimal mate,
      RandomSource random) {
    if (!level.getBlockState(center).canBeReplaced()) return false;
    return lay(
        level,
        GlobalPos.of(level.getLevel().dimension(), center.immutable()),
        first,
        mate,
        3,
        random);
  }

  private static boolean lay(
      LevelAccessor level,
      GlobalPos home,
      DragonAnimal first,
      DragonAnimal mate,
      int maxEggs,
      RandomSource random) {
    int count = 1 + random.nextInt(maxEggs);
    var parents = EggParents.of(first, mate);
    var coat = parents.mother().appearance();
    var eggs = new ArrayList<NestEgg>(count);
    for (int i = 0; i < count; i++) {
      eggs.add(
          new NestEgg(
              Mth.createInsecureUUID(random),
              home,
              first.getSpecies(),
              coat.base(),
              coat.back(),
              true,
              parents));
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
    ModRewards.give(player, egg.item());
  }

  static boolean entrust(ServerPlayer keeper, BlockPos pos, NestClutch clutch, NestEgg egg) {
    var level = keeper.serverLevel();
    var parents = egg.parents();
    if (parents == null
        || !egg.wild()
        || !egg.home().equals(GlobalPos.of(level.dimension(), pos))
        || NestHistory.get(keeper.server).cases(egg.home()).containsKey(egg.id())
        || !consents(keeper, pos, parents.mother())
        || !consents(keeper, pos, parents.father())) return false;
    remove(level, pos, clutch, egg);
    give(keeper, egg.entrustedTo(keeper.getUUID()));
    DragonProgress.award(keeper, "entrusted");
    return true;
  }

  private static boolean consents(ServerPlayer keeper, BlockPos nest, EggParents.Parent parent) {
    return keeper.serverLevel().getEntity(parent.id()) instanceof DragonAnimal dragon
        && dragon.getGrowthStage() >= DragonAnimal.ADULT_STAGE
        && dragon.getNest().equals(nest)
        && nest.closerToCenterThan(dragon.position(), 24)
        && dragon.trustsForCare(keeper, 90)
        && dragon.getHunger() >= 7;
  }

  static boolean hatch(ServerLevel level, BlockPos pos, NestClutch clutch, NestEgg egg) {
    if (NestRecovery.awaitingFamily(level, egg)) return false;
    var child = ModAnimals.type(egg.species()).create(level);
    if (child == null) return false;
    child.setGrowthStage(1);
    child.moveTo(
        pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, level.random.nextFloat() * 360, 0);
    var bounds = child.getBoundingBox();
    if (bounds.maxY > level.getMaxBuildHeight()
        || !level.getWorldBorder().isWithinBounds(bounds)
        || !level.noCollision(child, bounds)
        || level.containsAnyLiquid(bounds)) return false;
    var genes =
        RandomSource.create(
            egg.id().getMostSignificantBits()
                ^ Long.rotateLeft(egg.id().getLeastSignificantBits(), 17));
    child.setFemale(genes.nextBoolean());
    child.setNest(pos);
    if (egg.keeper() != null) child.imprint(egg.keeper());
    if (egg.parents() != null) {
      egg.parents().apply(child, genes);
      if (egg.incubationSeconds() >= NestEgg.HATCH_SECONDS && genes.nextInt(64) == 0)
        child.setCombatTraits(child.getCombatTraits().mutate(genes));
    } else
      child.setAppearance(
          new DragonAppearance(
              egg.shell(), egg.bands(), egg.shell(), DragonAppearance.DEFAULT.pattern()));
    var history = NestHistory.get(level.getServer());
    child
        .family()
        .bornFrom(
            egg, history.missing(egg) && egg.home().equals(GlobalPos.of(level.dimension(), pos)));
    ForgeEventFactory.onFinalizeSpawn(
        child, level, level.getCurrentDifficultyAt(pos), MobSpawnType.BREEDING, null, null);
    if (!level.addFreshEntity(child)) return false;
    if (!egg.wild()
        || !egg.home().equals(GlobalPos.of(level.dimension(), pos))
        || history.missing(egg)) child.protectFromOldAge();
    if (level.dimension().equals(DragonNests.DRAGON_WILDS))
      RegionalEcology.get(level).born(level, child);
    DragonLineage.get(level.getServer()).remember(child);
    remove(level, pos, clutch, egg);
    history.hatched(egg);
    Chronicle.record(
        level,
        pos,
        child.getAppearance().morph() == DragonMorph.COMMON
            ? Chronicle.Event.HATCH
            : Chronicle.Event.RARE);
    level.playSound(null, pos, SoundEvents.TURTLE_EGG_HATCH, SoundSource.BLOCKS, 1, 1);
    return true;
  }

  static void take(ServerPlayer player, NestEgg egg) {
    if (!egg.wild()
        || NestRecovery.transport(player, egg)
        || !NestHistory.get(player.server).take(egg, player.getUUID())) return;
    DragonReputation.get(player.server).adjust(player.getUUID(), -40);
    var level = player.serverLevel();
    if (!egg.home().dimension().equals(level.dimension())
        || player.isCreative()
        || player.isSpectator()) return;
    // The whole loaded family defends the nest, including members currently roaming away from it.
    for (var entity : level.getAllEntities()) {
      if (entity instanceof DragonAnimal dragon
          && dragon.isAlive()
          && dragon.family().knowsHome()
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
    var history = NestHistory.get(player.server);
    return (dragon.family().knowsHome()
            && history.wanted(
                GlobalPos.of(dragon.level().dimension(), dragon.getNest()), player.getUUID()))
        || dragon.family().remembers(history, player.getUUID());
  }

  @Nullable
  public static Player findThief(ServerLevel level, DragonAnimal dragon) {
    var history = NestHistory.get(level.getServer());
    var home = GlobalPos.of(level.dimension(), dragon.getNest());
    if (history.cases(home).isEmpty() && !dragon.family().hasLearned()) return null;
    if (dragon.getTarget() instanceof ServerPlayer current
        && canDefend(dragon, current)
        && isWanted(dragon, current)) return current;
    return level.getNearestPlayer(
        dragon.getX(),
        dragon.getY(),
        dragon.getZ(),
        32,
        e -> e instanceof ServerPlayer p && canDefend(dragon, p) && isWanted(dragon, p));
  }

  private static boolean canDefend(DragonAnimal dragon, Player player) {
    return player.isAlive()
        && !player.isCreative()
        && !player.isSpectator()
        && dragon.level() == player.level()
        && dragon.canAttack(player);
  }

  public static void tickFamily(ServerLevel level, DragonAnimal dragon) {
    if ((dragon.tickCount + dragon.getId()) % 40 == 0) dragon.family().meetFamily(level, dragon);
    if ((dragon.tickCount + dragon.getId()) % 200 == 0)
      observeFamily(level, dragon, level.getGameTime());
  }

  static void observeFamily(ServerLevel level, DragonAnimal dragon, long now) {
    considerLaying(level, dragon, now, null);
  }

  public static boolean breedWithCare(ServerPlayer keeper, DragonAnimal dragon) {
    if (!dragon.isAlive()
        || keeper.level() != dragon.level()
        || !keeper.isAlive()
        || keeper.isSpectator()
        || !keeper.canReach(dragon, 0)) return false;
    return considerLaying(keeper.serverLevel(), dragon, keeper.serverLevel().getGameTime(), keeper);
  }

  private static boolean readyToBreed(DragonAnimal dragon, ServerPlayer keeper) {
    return dragon.getAge() == 0
        && dragon.getHunger() >= 14
        && dragon.getHealth() >= dragon.getMaxHealth() * .75
        && dragon.trust(keeper.getUUID()) >= dragon.getPersonality().ridingTrust()
        && dragon.getTarget() == null
        && !dragon.isVehicle()
        && !dragon.isPassenger()
        && dragon.getMainHandItem().isEmpty()
        && !dragon.isLeashed()
        && !isWanted(dragon, keeper);
  }

  private static boolean considerLaying(
      ServerLevel level, DragonAnimal dragon, long now, @Nullable ServerPlayer keeper) {
    if (dragon.getGrowthStage() < DragonAnimal.ADULT_STAGE
        || (keeper != null && !readyToBreed(dragon, keeper))) return false;
    BlockPos center = dragon.getNest();
    if (!center.closerToCenterThan(dragon.position(), 24) || !level.hasChunkAt(center))
      return false;
    var home = GlobalPos.of(level.dimension(), center);
    var history = NestHistory.get(level.getServer());
    if (!level.getBlockState(center).canBeReplaced() || !level.getFluidState(center).isEmpty()) {
      history.resetPair(home);
      return false;
    }
    var residents =
        level.getEntitiesOfClass(
            DragonAnimal.class,
            new AABB(center).inflate(24),
            resident ->
                resident.isAlive()
                    && resident.getSpecies() == dragon.getSpecies()
                    && resident.getNest().equals(center)
                    && center.closerToCenterThan(resident.position(), 24));
    int vacancies = LOCAL_FAMILY_LIMIT - residents.size();
    if (keeper == null && level.dimension().equals(DragonNests.DRAGON_WILDS)) {
      var region = RegionalEcology.get(level).region(level, center);
      if (region.forage() < 15 || region.total() >= region.capacity() * 2) vacancies = 0;
      else if (region.crowded()) vacancies = Math.min(1, vacancies);
    }
    if (vacancies <= 0) {
      history.resetPair(home);
      return false;
    }
    var mates =
        residents.stream()
            .filter(
                mate ->
                    mate.getGrowthStage() >= DragonAnimal.ADULT_STAGE
                        && mate.isFemale() != dragon.isFemale())
            .toList();
    if (mates.isEmpty()) {
      history.resetPair(home);
      return false;
    }
    if (keeper != null) {
      var choice = DragonBook.selectedMate(keeper.getOffhandItem());
      mates =
          mates.stream()
              .filter(
                  m -> (choice == null || choice.equals(m.getUUID())) && readyToBreed(m, keeper))
              .toList();
    }
    if (mates.isEmpty() || (keeper == null && !history.observePair(home, now))) return false;
    var mate = mates.get(dragon.getRandom().nextInt(mates.size()));
    if (!lay(level, home, dragon, mate, Math.min(vacancies, 3), dragon.getRandom())) return false;
    history.resetPair(home);
    if (keeper != null) {
      dragon.setAge(NestHistory.LAY_INTERVAL);
      mate.setAge(NestHistory.LAY_INTERVAL);
    }
    return true;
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
