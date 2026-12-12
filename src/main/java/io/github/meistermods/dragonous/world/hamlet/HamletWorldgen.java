package io.github.meistermods.dragonous.world.hamlet;

import com.mojang.serialization.Codec;
import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.frontier.FrontierSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class HamletWorldgen {
  public static final ResourceKey<Structure> ELDER_RUIN_KEY =
      ResourceKey.create(
          Registries.STRUCTURE,
          ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "elder_ruin"));
  public static final ResourceKey<Structure> HAMLET_KEY =
      ResourceKey.create(
          Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "hamlet"));
  private static final DeferredRegister<Codec<? extends ChunkGenerator>> GENERATORS =
      DeferredRegister.create(Registries.CHUNK_GENERATOR, Dragonous.MOD_ID);
  private static final DeferredRegister<Codec<? extends BiomeSource>> SOURCES =
      DeferredRegister.create(Registries.BIOME_SOURCE, Dragonous.MOD_ID);
  private static final DeferredRegister<StructureType<?>> STRUCTURES =
      DeferredRegister.create(Registries.STRUCTURE_TYPE, Dragonous.MOD_ID);
  private static final DeferredRegister<StructurePieceType> PIECES =
      DeferredRegister.create(Registries.STRUCTURE_PIECE, Dragonous.MOD_ID);
  static final RegistryObject<StructureType<HamletStructure>> HAMLET =
      STRUCTURES.register("hamlet", () -> () -> HamletStructure.CODEC);
  static final RegistryObject<StructureType<ElderRuin>> ELDER_RUIN =
      STRUCTURES.register("elder_ruin", () -> () -> ElderRuin.CODEC);
  static final RegistryObject<StructurePieceType> RUIN_PIECE =
      PIECES.register("elder_ruin", () -> (context, tag) -> new ElderRuinPiece(tag));
  static final RegistryObject<StructurePieceType> HAMLET_PIECE =
      PIECES.register(
          "hamlet",
          () -> (context, tag) -> new HamletPiece(context.structureTemplateManager(), tag));

  static {
    GENERATORS.register("wilds", () -> WildsChunkGenerator.CODEC);
    SOURCES.register("frontier", () -> FrontierSource.CODEC);
  }

  private HamletWorldgen() {}

  public static void register(IEventBus bus) {
    GENERATORS.register(bus);
    SOURCES.register(bus);
    STRUCTURES.register(bus);
    PIECES.register(bus);
  }
}
