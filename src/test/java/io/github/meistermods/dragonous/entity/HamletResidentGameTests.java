package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.village.HamletOccupation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HamletResidentGameTests {
  @GameTest(batch = "hamlet_work", template = "territory", timeoutTicks = 400)
  public static void newlyAssignedWorkerFindsJobBeforeReload(GameTestHelper test) {
    for (int x = 2; x <= 6; x++)
      for (int z = 2; z <= 6; z++) {
        test.setBlock(x, 1, z, Blocks.STONE);
        boolean edge = x == 2 || x == 6 || z == 2 || z == 6;
        for (int y = 2; y <= 4; y++) test.setBlock(x, y, z, edge ? Blocks.STONE : Blocks.AIR);
      }
    var site = new BlockPos(5, 2, 4);
    test.setBlock(site, Blocks.STONECUTTER);
    var worker = test.spawn(ModResidents.RESIDENT.get(), 4, 2, 4);
    worker.setOccupation(HamletOccupation.MASON);
    test.succeedWhen(
        () -> {
          var station = worker.getBrain().getMemory(MemoryModuleType.JOB_SITE);
          test.assertTrue(
              station.isPresent() && station.get().pos().equals(test.absolutePos(site)),
              "Mason must claim the stonecutter");
          worker.discard();
        });
  }

  @GameTest(batch = "hamlet_ai", template = "territory", timeoutTicks = 230)
  public static void civilianTakesShelterThroughDoor(GameTestHelper test) {
    for (int x = 1; x <= 18; x++) {
      for (int z = 1; z <= 7; z++) {
        test.setBlock(x, 1, z, Blocks.STONE);
        for (int y = 2; y <= 5; y++) {
          boolean house = x >= 12 && x <= 17 && z >= 2 && z <= 6 && y <= 4;
          boolean wall = x == 12 || x == 17 || z == 2 || z == 6 || y == 4;
          test.setBlock(x, y, z, house && wall ? Blocks.OAK_PLANKS : Blocks.AIR);
        }
      }
    }
    BlockPos door = new BlockPos(12, 2, 4);
    var lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST);
    test.setBlock(door, lower);
    test.setBlock(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    var inside = test.absolutePos(new BlockPos(15, 2, 4));
    var resident = test.spawn(ModResidents.RESIDENT.get(), 8, 2, 4);
    resident.setHome(inside);
    var dragon = test.spawn(ModAnimals.type(DragonSpecies.DRAGON), 3, 2, 4);
    dragon.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);

    test.startSequence()
        .thenWaitUntil(
            () -> test.assertTrue(dragon.getTarget() == resident, "Dragon sees civilian"))
        .thenWaitUntil(
            () ->
                test.assertTrue(
                    inside.closerToCenterThan(resident.position(), 1.5)
                        && !test.getBlockState(door).getValue(DoorBlock.OPEN)
                        && dragon.getTarget() == null,
                    "Civilian entered the house and the shut door breaks pursuit"))
        .thenIdle(115)
        .thenExecute(
            () ->
                test.assertTrue(
                    inside.closerToCenterThan(resident.position(), 1.5)
                        && !dragon.hasLineOfSight(resident)
                        && resident.getTarget() == null,
                    "Civilian stays inside while the dragon lingers outside"))
        .thenExecute(
            () -> {
              resident.discard();
              dragon.discard();
            })
        .thenSucceed();
  }

  @GameTest(batch = "hamlet_ai", template = "empty")
  public static void hunterRoleAndDragonDamage(GameTestHelper test) {
    var hunter = ModResidents.RESIDENT.get().create(test.getLevel());
    hunter.setHunter(true);
    hunter.setHome(hunter.blockPosition());
    var saved = hunter.saveWithoutId(new CompoundTag());
    var restored = ModResidents.RESIDENT.get().create(test.getLevel());
    restored.load(saved);
    test.assertTrue(
        restored.isHunter()
            && restored.getMainHandItem().is(Items.BOW)
            && restored.saveWithoutId(new CompoundTag()).contains("Shelter"),
        "Role, bow and interior shelter survive reload");
    var dragon = ModAnimals.type(DragonSpecies.DRAGON).create(test.getLevel());
    restored.hurt(test.getLevel().damageSources().mobAttack(dragon), 4);
    test.assertTrue(
        Math.abs(restored.getHealth() - 16.6F) < 0.001F, "Residents take 85% of dragon damage");
    test.succeed();
  }

  private HamletResidentGameTests() {}
}
