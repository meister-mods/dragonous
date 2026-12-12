package io.github.meistermods.dragonous.world;

import com.mojang.serialization.Codec;
import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.frontier.Frontier;
import io.github.meistermods.dragonous.frontier.FrontierSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** Keep the usual rarity roll everywhere except at the one sheltered site in each region. */
final class DragonNestPlacement extends PlacementFilter {
  private static final Codec<DragonNestPlacement> CODEC =
      Codec.intRange(1, Integer.MAX_VALUE)
          .fieldOf("chance")
          .xmap(DragonNestPlacement::new, f -> f.chance)
          .codec();
  private static final DeferredRegister<PlacementModifierType<?>> TYPES =
      DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, Dragonous.MOD_ID);
  private static final RegistryObject<PlacementModifierType<DragonNestPlacement>> TYPE =
      TYPES.register("nest_site", () -> () -> CODEC);
  private final int chance;

  private DragonNestPlacement(int chance) {
    this.chance = chance;
  }

  static void register(IEventBus bus) {
    TYPES.register(bus);
  }

  @Override
  protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
    if (!(context.generator().getBiomeSource() instanceof FrontierSource))
      return random.nextFloat() < 1.0f / chance;
    var site = Frontier.at(context.getLevel().getSeed(), pos.getX(), pos.getZ()).roost();
    return ChunkPos.asLong(pos) == ChunkPos.asLong(site) || random.nextFloat() < 1.0f / chance;
  }

  @Override
  public PlacementModifierType<?> type() {
    return TYPE.get();
  }
}
