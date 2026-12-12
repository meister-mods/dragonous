package io.github.meistermods.dragonous.world;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.world.hamlet.HamletWorldgen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ElderRuinGameTests {
  @GameTest(template = "territory", batch = "legacy", timeoutTicks = 300)
  public static void wildsFindsAnIntactRuinAndOverworldDoesNot(GameTestHelper test) {
    var server = test.getLevel().getServer();
    var world = server.getLevel(DragonNests.DRAGON_WILDS);
    var key =
        world
            .registryAccess()
            .registryOrThrow(Registries.STRUCTURE)
            .getHolderOrThrow(HamletWorldgen.ELDER_RUIN_KEY);
    var types = HolderSet.direct(key);
    var overworld = server.overworld();
    test.assertTrue(
        overworld
                .getChunkSource()
                .getGenerator()
                .findNearestMapStructure(overworld, types, BlockPos.ZERO, 10, false)
            == null,
        "No overworld placement");
    var found =
        world
            .getChunkSource()
            .getGenerator()
            .findNearestMapStructure(world, types, BlockPos.ZERO, 100, false);
    test.assertTrue(found != null, "Ruin is discoverable in the Wilds");
    var bounds =
        world.getChunkAt(found.getFirst()).getStartForStructure(key.value()).getBoundingBox();
    var stone = bounds.getCenter();
    var state = world.getBlockState(stone);
    test.assertTrue(
        state.is(ModItems.ELDER_RUNESTONE.get())
            && world.getBlockState(stone.north(4).below()).is(Blocks.CHEST),
        "The court has a runestone and a chest");
    test.assertTrue(
        Items.DIAMOND_PICKAXE.getDefaultInstance().isCorrectToolForDrops(state)
            && !Items.IRON_PICKAXE.getDefaultInstance().isCorrectToolForDrops(state),
        "Diamond tier protects the runestone");
    test.succeed();
  }
}
