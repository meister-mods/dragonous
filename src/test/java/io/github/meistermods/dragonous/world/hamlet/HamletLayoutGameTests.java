package io.github.meistermods.dragonous.world.hamlet;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.village.HamletOccupation;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HamletLayoutGameTests {
  @GameTest(template = "territory")
  public static void eachResidentHasALocalWorkstation(GameTestHelper test) {
    var manager = test.getLevel().getStructureManager();
    for (String layout : List.of("barleyfold", "flaxfield")) {
      var id = ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "hamlet/" + layout);
      var template = manager.get(id).orElseThrow();
      var settings = new StructurePlaceSettings();
      var stations =
          List.of(
                  Blocks.COMPOSTER,
                  Blocks.LOOM,
                  Blocks.CAULDRON,
                  Blocks.SMOKER,
                  Blocks.FLETCHING_TABLE)
              .stream()
              .flatMap(b -> template.filterBlocks(BlockPos.ZERO, settings, b).stream())
              .toList();
      var occupied = new HashSet<BlockPos>();
      for (var marker : template.filterBlocks(BlockPos.ZERO, settings, Blocks.STRUCTURE_BLOCK)) {
        var role = marker.nbt().getString("metadata").split("@", 2)[0];
        if (role.equals("sheep")) continue;
        var job = HamletOccupation.byId(role);
        test.assertTrue(job != null, layout + " unknown occupation " + role);
        // Work at home even when the other cottage or field is in an unloaded chunk.
        var nearby =
            stations.stream()
                .filter(s -> marker.pos().distManhattan(s.pos()) <= 3)
                .filter(
                    s -> PoiTypes.forState(s.state()).filter(job.trades.heldJobSite()).isPresent())
                .map(StructureTemplate.StructureBlockInfo::pos)
                .anyMatch(occupied::add);
        test.assertTrue(
            nearby, layout + " missing a local work station for " + role + " at " + marker.pos());
      }
      test.assertTrue(
          occupied.size() == 8, layout + " needs eight residents with distinct work stations");
    }
    test.succeed();
  }
}
