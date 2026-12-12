package io.github.meistermods.dragonous.frontier;

import io.github.meistermods.dragonous.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The entire relief is evaluated in landmark coordinates, including arches and floating islands. A
 * worker only writes its own chunk. Adjacent chunks need not exist or generate in any order.
 */
public final class FrontierTerrain {
  private final ChunkAccess chunk;
  private final Frontier.Cell cell;
  private final BlockPos roost;
  private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
  private final double phase;
  private int x, z, u, v;
  private double radius, weight, roll, ridge, clearing;
  private long grain;

  private FrontierTerrain(ChunkAccess chunk, Frontier.Cell cell) {
    this.chunk = chunk;
    this.cell = cell;
    roost = cell.roost();
    phase = (cell.salt() >>> 24 & 255) * .025;
  }

  public static void build(long seed, ChunkAccess chunk) {
    var origin = chunk.getPos();
    var cell = Frontier.at(seed, origin.getMiddleBlockX(), origin.getMiddleBlockZ());
    if (Math.abs(cell.x() - origin.getMiddleBlockX()) > 226
        || Math.abs(cell.z() - origin.getMiddleBlockZ()) > 226) return;
    if (chunk.getAllReferences().entrySet().stream()
        .anyMatch(
            e ->
                !e.getValue().isEmpty()
                    && e.getKey().step() == GenerationStep.Decoration.SURFACE_STRUCTURES)) return;
    var terrain = new FrontierTerrain(chunk, cell);
    for (int x = origin.getMinBlockX(); x <= origin.getMaxBlockX(); x++)
      for (int z = origin.getMinBlockZ(); z <= origin.getMaxBlockZ(); z++) terrain.column(x, z);
  }

  private void column(int x, int z) {
    this.x = x;
    this.z = z;
    weight = cell.weight(x, z);
    if (weight == 0) return;
    u = x - cell.x();
    v = z - cell.z();
    radius = Math.hypot(u, v);
    grain = hash(u, v);
    roll =
        Math.sin(u * .073 + phase)
            + Math.cos(v * .062 + phase)
            + .45 * Math.sin(.131 * v + .108 * u);
    ridge =
        Math.sin(.185 * u - .125 * v + phase)
            + .42 * Math.sin(.347 * v + phase)
            + .19 * Math.cos(.4 * u + v * .37);
    int dx = x - roost.getX(), dz = z - roost.getZ();
    clearing =
        cell.region() != Frontier.SKY_ISLES && Math.abs(dx) < 25 && Math.abs(dz) < 25
            ? Math.hypot(dx, dz) + .7 * ridge
            : Double.MAX_VALUE;
    if (clearing < 9.5) {
      // Keep canopy, spires, water and lava outside the bed and its spawning ring.
      Block surface =
          switch (cell.region()) {
            case CRYSTAL_RIFT -> Blocks.SMOOTH_BASALT;
            case BONE_WASTES -> Blocks.ORANGE_TERRACOTTA;
            case EMBER_BASIN -> Blocks.BASALT;
            case EVERFROST -> Blocks.SNOW_BLOCK;
            default -> Blocks.GRASS_BLOCK;
          };
      ground(roost.getY() - 1, surface, surface == Blocks.GRASS_BLOCK ? Blocks.DIRT : surface);
      return;
    }
    switch (cell.region()) {
      case BONE_WASTES -> wastes();
      case SKY_ISLES -> islands();
      case CRYSTAL_RIFT -> rift();
      case PRIMEVAL_FOREST -> forest();
      case EMBER_BASIN -> basin();
      case EVERFROST -> glacier();
      case FORGOTTEN_FEN -> fen();
    }
    if (Math.max(Math.abs(u), Math.abs(v)) <= 3) waystone();
  }

  private long hash(int a, int b) {
    return Frontier.mix(cell.salt() ^ Mth.getSeed(a, 23, b));
  }

  private void put(int y, Block b) {
    put(y, b.defaultBlockState());
  }

  private void put(int y, BlockState state) {
    if (chunk.isOutsideBuildHeight(y)) return;
    pos.set(x, y, z);
    chunk.setBlockState(pos, state, false);
    if (!state.getFluidState().isEmpty()) chunk.markPosForPostprocessing(pos.immutable());
  }

  private void fill(int start, int end, Block block) {
    var state = block.defaultBlockState();
    for (int y = start; y <= end; y++) put(y, state);
  }

  // Use the vanilla surface as one endpoint. Changes taper off before crossing a cell boundary.
  private int ground(double target, Block top, Block below) {
    int floor = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
    int high = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
    if (weight < .04) return floor;
    if (clearing < 23) {
      double t = Mth.clamp((clearing - 9.5) / 13.5, 0, 1);
      target = Mth.lerp(t * t * (3 - 2 * t), roost.getY() - 1, target);
    }
    int y = Mth.floor(Mth.lerp(weight, floor, target) + .5);
    fill(y + 1, high, Blocks.AIR);
    fill(floor + 1, y - 4, Blocks.STONE);
    fill(y - 3, y - 1, below);
    put(y, top);
    if (weight < 1 && y < 62 && high >= 62) fill(y + 1, 62, Blocks.WATER);
    return y;
  }

  private double soften(double value, int center, double range) {
    return Mth.lerp(Mth.clamp((radius - 4) / range, 0, 1), center, value);
  }

  /** All seven sanctums carry the same lodestar, set into region-specific masonry. */
  private void waystone() {
    var stone =
        switch (cell.region()) {
          case BONE_WASTES -> Blocks.CUT_RED_SANDSTONE;
          case SKY_ISLES -> Blocks.QUARTZ_BRICKS;
          case CRYSTAL_RIFT -> Blocks.DEEPSLATE_TILES;
          case PRIMEVAL_FOREST, FORGOTTEN_FEN -> Blocks.MOSSY_STONE_BRICKS;
          case EMBER_BASIN -> Blocks.POLISHED_BLACKSTONE_BRICKS;
          case EVERFROST -> Blocks.PRISMARINE_BRICKS;
        };
    int y = cell.region().height - 1;
    int r = Math.abs(u) + Math.abs(v);
    if (r > 4) return;
    fill(y - 3, y - 1, stone);
    fill(y + 1, y + 5, Blocks.AIR);
    put(
        y,
        r == 0 ? Blocks.CHISELED_STONE_BRICKS : r == 2 && u * v == 0 ? Blocks.SEA_LANTERN : stone);
    if (r == 4 && Math.abs(u) == 2) {
      fill(y + 1, y + 2, stone);
      put(y + 3, Blocks.CHISELED_STONE_BRICKS);
      put(y + 4, Blocks.SOUL_LANTERN);
    }
  }

  private void wastes() {
    double mesa = Math.max(0, roll + .48 * ridge - .15) * Mth.clamp((radius - 33) / 28, 0, 1);
    int y =
        ground(
            soften(76 + 2 * roll + 1.3 * ridge + Math.floor(mesa * 3) * 3, 76, 31),
            mesa > .45
                ? Blocks.ORANGE_TERRACOTTA
                : (grain & 7) == 0 ? Blocks.TERRACOTTA : Blocks.RED_SAND,
            Blocks.RED_SANDSTONE);
    if (weight < .5) return;
    if (mesa > .45)
      for (int k = y - 1; k > y - 6; k--)
        put(
            k,
            switch (Math.floorMod(k, 9)) {
              case 1, 2 -> Blocks.RED_TERRACOTTA;
              case 4 -> Blocks.WHITE_TERRACOTTA;
              case 7 -> Blocks.YELLOW_TERRACOTTA;
              default -> Blocks.TERRACOTTA;
            });
    if ((grain & 255) == 0 || radius < 40 && (grain & 63) == 0)
      put(y - (int) (grain >>> 9 & 1), ModItems.FOSSIL_BED.get());
    else if ((grain & 127) == 2 && mesa <= .45) put(y + 1, Blocks.DEAD_BUSH);

    // Eight curved rib pairs grow thinner towards the tail. The spine is half buried.
    if (Math.abs(v) > 33 || Math.abs(u) > 21) return;
    if (Math.abs(u) <= 1 && Math.abs(v) > 4) {
      fill(y - 1, 77 + Math.floorMod(v, 4) / 3, Blocks.BONE_BLOCK);
      if (v % 4 == 0 && u == 0) fill(78, 81, Blocks.CALCITE);
    }
    int index = Math.floorDiv(v + 32, 8);
    int along = Math.floorMod(v + 32, 8) - 4;
    if (Math.abs(along) > 1 || index > 7) return;
    double scale = 1 - Math.abs(index - 4) * .084;
    for (int h = -5; h <= 21 * scale; h++) {
      double arc = scale * (5 + 12 * Math.sin(.64 + .107 * h / scale));
      double thickness = (1.85 - .047 * h) * (along == 0 ? 1 : .72);
      if (Math.abs(Math.abs(u) - arc) < thickness)
        put(76 + h, along == 0 ? Blocks.BONE_BLOCK : Blocks.CALCITE);
    }
  }

  private void islands() {
    int ground = ground(69 + 3.5 * roll + ridge, Blocks.GRASS_BLOCK, Blocks.DIRT);
    if (weight < .85) return;
    // The shelves have staggered heights and a tapered, fluted underside.
    int gx = Math.floorDiv(u + 31, 62), gz = Math.floorDiv(v + 31, 62);
    long local = hash(gx, gz);
    boolean main = gx == 0 && gz == 0;
    int a = main ? u : u - gx * 62 + (int) (local & 15) - 8;
    int b = main ? v : v - gz * 62 + (int) (local >>> 4 & 15) - 8;
    int width = main ? 28 : 12 + (int) (local >>> 8 & 7);
    double dist = Math.hypot(a, b) + 1.9 * ridge + roll;
    // One satellite faces the main island. Leave the ledge and its approach in open air.
    boolean cliff =
        gx == Integer.signum(roost.getX() - cell.x())
            && gz == Integer.signum(roost.getZ() - cell.z());
    if (cliff) {
      int front = (x - roost.getX()) * cell.roostFacing().getStepX();
      int side = z - roost.getZ();
      if (front >= -1 && Math.abs(side) <= 4) return;
      width = 13;
      dist = Math.hypot(front + 12, side) + ridge + .4 * roll;
      if (front == -2 && Math.abs(side) <= 2) dist = 10;
    }
    if (main)
      dist += 2.8 * Math.cos(Math.atan2(b, a) * 5 + phase) + 1.3 * Math.sin(a * .4 + b * .22);
    if (dist > width) return;
    int lip = main ? 145 : cliff ? roost.getY() + 1 : 108 + (int) ((local >>> 12) % 55);
    int surface = lip;
    if (!cliff)
      surface +=
          Mth.floor((roll * 1.4 + ridge * .62) * (main ? Mth.clamp((radius - 6) * .08, 0, 1) : 1));
    int foot = lip - 5 - Mth.floor((width - dist) * (.67 + ridge * .095)) - (int) (grain & 3);
    if (foot < ground + 4) return;
    fill(foot, surface - 3, (grain & 7) == 0 ? Blocks.ANDESITE : Blocks.STONE);
    fill(surface - 2, surface - 1, Blocks.DIRT);
    put(surface, Blocks.GRASS_BLOCK);
    if ((grain & 63) == 2) put(foot, ModItems.MANA_GEODE.get());
    else if ((grain & 3) == 0) {
      int tip = foot - 1 - (int) (grain >>> 5 & 7);
      fill(tip + 1, foot - 1, Blocks.CAVE_VINES_PLANT);
      put(tip, Blocks.CAVE_VINES);
    }
    if (main && b >= 9 && Math.abs(a - 1.8 * Math.sin(b * .25)) < (b < 19 ? 2.6 : 1.7)) {
      // A shallow spring winds all the way to the lip, with a single spilling edge.
      int stream = lip - 1 - (b - 9) / 9;
      fill(stream + 1, surface, Blocks.AIR);
      fill(surface + 1, stream - 1, Blocks.STONE);
      put(stream - 1, Blocks.CLAY);
      put(stream, Blocks.WATER);
    } else if (dist < width - 4 && Math.hypot(a - 8, b + 4) < 5 && main) {
      double crown = Math.hypot(a - 8, b + 4);
      tree(surface, crown, 7, 4.6, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
    } else if ((grain & 31) == 1) put(surface + 1, Blocks.AZURE_BLUET);
    else if ((grain & 31) == 0) put(surface + 1, Blocks.CORNFLOWER);
    else if ((grain & 3) == 0) put(surface + 1, Blocks.GRASS);
  }

  private void rift() {
    double channel = Math.abs(u - 14 * Math.sin(v * .049) - .9 * ridge);
    double cliff = Mth.clamp((channel - 11) / 21, 0, 1);
    double shelf = 45 + 44 * cliff + roll * (2 + 4 * cliff) + 2 * ridge;
    int y =
        ground(
            soften(shelf, 48, 8),
            channel < 13 ? Blocks.TUFF : Blocks.SMOOTH_BASALT,
            Blocks.DEEPSLATE);
    if (weight < .6) return;
    if (y < 47) fill(y + 1, 47, Blocks.WATER);
    if (channel > 9 && channel < 34 && (grain & 15) == 0) put(y - 1, ModItems.MANA_GEODE.get());
    if (radius < 6) return;
    spire(y, 15, channel < 38 ? 19 : 9, false);
    if (channel > 20 && channel < 31 && weight == 1) {
      double d = channel - 25;
      int roof = 53 + Mth.floor(3 * Math.cos(v * .15) - .26 * d * d);
      if (roof >= 50 && Math.abs(d) < 4) {
        fill(49, roof, Blocks.AIR);
        if ((grain & 15) == 0) put(roof + 1, ModItems.MANA_GEODE.get());
      }
    }
  }

  private void spire(int y, int spacing, int height, boolean ice) {
    int a = Math.floorDiv(u, spacing), b = Math.floorDiv(v, spacing);
    long key = hash(a, b);
    int dx = Math.floorMod(u, spacing) - spacing / 2 + (int) (key & 3) - 2;
    int dz = Math.floorMod(v, spacing) - spacing / 2 + (int) ((key >>> 2) & 3) - 2;
    int r = dx * dx + dz * dz;
    if (r > 10 || ((key >>> 4) & 3) == 0) return;
    int length = 3 + (int) ((key >>> 8) % height);
    int top = y + Mth.ceil(length * (1 - .065 * r));
    if (ice) {
      fill(y, top - 2, r < 4 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
      put(top - 1, Blocks.ICE);
      put(top, Blocks.SNOW_BLOCK);
    } else {
      fill(y, top - 2, r < 5 ? Blocks.DARK_PRISMARINE : Blocks.PRISMARINE);
      put(top - 1, Blocks.PRISMARINE_BRICKS);
      put(
          top,
          r == 0
              ? ModItems.MANA_GEODE.get()
              : r < 3 ? Blocks.SEA_LANTERN : Blocks.LIGHT_BLUE_STAINED_GLASS);
    }
  }

  private void forest() {
    int y =
        ground(
            soften(73 + 3 * roll + ridge, 73, 18),
            (grain & 3) == 0 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK,
            Blocks.DIRT);
    if (weight < .85 || radius < 5) return;
    if ((grain & 63) == 0) put(y + 1, ModItems.SUNBLOOM.get());
    else if ((grain & 7) == 0) put(y + 1, Blocks.FERN);
    else if ((grain & 7) == 1) put(y + 1, Blocks.MOSS_CARPET);
    int a = Math.floorDiv(u, 26), b = Math.floorDiv(v, 26);
    long key = hash(a, b);
    double distance =
        Math.hypot(
            Math.floorMod(u, 26) - 12 + (int) (key & 3) - 1,
            Math.floorMod(v, 26) - 12 + (int) (key >>> 2 & 3) - 1);
    if (distance > 12) return;
    tree(
        y,
        distance,
        24 + (int) ((key >>> 5) & 7),
        11.4,
        Blocks.JUNGLE_LOG,
        (key & 64) == 0 ? Blocks.JUNGLE_LEAVES : Blocks.AZALEA_LEAVES);
  }

  private void tree(int y, double d, int height, double size, Block trunk, Block leaves) {
    int crown = y + height;
    double round = Math.max(0, 1 - d * d / (size * size));
    if (d < size + .65 * ridge) {
      double thickness = Math.sqrt(round) * size * .46;
      var leaf =
          (grain & 31) == 0 && leaves == Blocks.AZALEA_LEAVES
              ? Blocks.FLOWERING_AZALEA_LEAVES
              : leaves;
      BlockState persistent = leaf.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
      int bottom = crown - (int) thickness;
      int top = crown + Mth.ceil(thickness + ridge);
      for (int k = bottom; k <= top; k++) put(k, persistent);
      if (d > size * .65 && (grain & 7) == 0) {
        int length = Math.min(height - 4, 2 + (int) ((grain >>> 2) % height));
        fill(bottom - length, bottom - 1, Blocks.CAVE_VINES_PLANT);
        put(bottom - length, Blocks.CAVE_VINES);
      }
    }
    if (d < size * .23) fill(y + 1, crown, trunk);
    else if (d < size * .50 && ((grain & 3) == 0 || d < size * .32))
      fill(y + 1, y + 1 + (int) (size * .57 - d), trunk);
  }

  private void basin() {
    double ring = Math.abs(radius - 38 + 2 * roll);
    double walls = Math.max(0, 24 - ring) * .74;
    double h = 74 + walls + 4 * roll + 2 * ridge;
    // The caldera always encloses the molten lake. A broken causeway crosses to the central forge.
    if (radius < 34) {
      double rim = Mth.clamp((radius - 18) / 16, 0, 1);
      double crater = 73 + 1.6 * roll + 1.1 * ridge;
      h = Mth.lerp(rim, crater, Math.max(83, h));
      if (radius < 8) h = Math.max(h, 83 - (Math.max(0, radius - 4) * 1.65));
      if (Math.abs(u - 1.5 * Math.sin(v * .29)) < 1.8 && v >= 0)
        h = Math.max(h, 80 + Math.cos(v * .45));
    }
    if (radius > 65) h += Math.max(0, roll) * 4;
    int y =
        ground(
            soften(h, 83, 9),
            (grain & 3) == 0 ? Blocks.BLACKSTONE : Blocks.BASALT,
            Blocks.BLACKSTONE);
    if (weight < .64) return;
    if (y < 78 && radius < 34) fill(y + 1, 78, Blocks.LAVA);
    else if ((grain & 31) == 0) put(y, Blocks.MAGMA_BLOCK);
    if (ring < 8 && ridge > .25) {
      int cap = y + 2 + (int) (ridge * 5);
      fill(y + 1, cap, Blocks.BASALT);
      if ((grain & 31) == 0) put(cap, Blocks.GLOWSTONE);
    }
    if (radius < 18 && y >= 78 && (grain & 31) == 4) put(y, ModItems.MANA_GEODE.get());
  }

  private void glacier() {
    double ridgeHeight =
        Mth.clamp((radius - 16) / 34, 0, 1) * Math.max(0, 2 * roll + ridge + 1.6) * 4;
    int y =
        ground(
            soften(78 + 1.8 * roll + ridgeHeight, 79, 14),
            ridgeHeight > 9 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK,
            Blocks.PACKED_ICE);
    if (weight < .7) return;
    if (radius > 22) spire(y, 21, 22, true);
    else if (Math.abs(u) >= 8 && Math.abs(u) <= 10 && Math.abs(v) <= 14) {
      int section = Math.floorMod(v + 15, 7);
      int top = 89;
      if (section <= 2) {
        fill(y, top, Blocks.PRISMARINE_BRICKS);
        fill(y, y + 1, Blocks.DARK_PRISMARINE);
        put(top - 2, Blocks.DARK_PRISMARINE);
      } else {
        fill(top - (section == 3 || section == 6 ? 2 : 1), top, Blocks.DARK_PRISMARINE);
        if (section == 4 || section == 5) put(top, Blocks.PACKED_ICE);
      }
      put(top + 1, Blocks.SNOW_BLOCK);
      if (section == 1 && Math.abs(u) == 8) put(86, Blocks.SEA_LANTERN);
    }
    if (radius < 15 && Math.abs(u) > 4 && (grain & 31) == 1) put(y, ModItems.FOSSIL_BED.get());
  }

  private void fen() {
    int y =
        ground(
            soften(64 + 1.5 * roll + ridge, 66, 9),
            (grain & 3) == 0 ? Blocks.GRASS_BLOCK : Blocks.MUD,
            Blocks.CLAY);
    if (weight < .6) return;
    if (y < 65) {
      fill(y + 1, 65, Blocks.WATER);
      if ((grain & 15) == 0) put(66, Blocks.LILY_PAD);
    } else if ((grain & 15) == 1) put(y + 1, Blocks.BROWN_MUSHROOM);
    if (radius < 6) return;
    if (Math.abs(radius - 13) < 1.3) {
      int n = Math.min(Math.abs(u), Math.abs(v));
      if (n > 2) fill(y, 67 + (int) (grain & 3), Blocks.CRACKED_STONE_BRICKS);
      if (n == 6) fill(66, 74, Blocks.MOSSY_STONE_BRICKS);
      if (n == 6 && (grain & 1) == 0) put(75, Blocks.SOUL_LANTERN);
    } else if (radius > 16) {
      long key = hash(Math.floorDiv(u, 18), Math.floorDiv(v, 18));
      double d =
          Math.hypot(
              Math.floorMod(u, 18) - 9 + (int) (key & 3) - 1,
              Math.floorMod(v, 18) - 9 + (int) (key >>> 2 & 3) - 1);
      tree(y, d, 10 + (int) (key >>> 5 & 3), 6.6, Blocks.MANGROVE_LOG, Blocks.MANGROVE_LEAVES);
    }
  }
}
