package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonous.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WyvernCombatGameTests {
  @GameTest(template = "empty", batch = "dragon_combat")
  public static void onlyLandedWyvernMeleePoisons(GameTestHelper test) {
    for (var species : DragonSpecies.values()) {
      var dragon = ModAnimals.type(species).create(test.getLevel());
      dragon.setGrowthStage(3);
      var cow = EntityType.COW.create(test.getLevel());
      test.assertTrue(dragon.doHurtTarget(cow), "A normal bite hits the living target");
      var poison = cow.getEffect(MobEffects.POISON);
      if (species == DragonSpecies.WYVERN) {
        test.assertTrue(
            poison != null && poison.getAmplifier() == 0 && poison.getDuration() == 40,
            "A wyvern bite gives two seconds of Poison I");
        cow.removeEffect(MobEffects.POISON);
        cow.setInvulnerable(true);
        test.assertTrue(
            !dragon.doHurtTarget(cow) && !cow.hasEffect(MobEffects.POISON),
            "An unsuccessful bite cannot apply poison");
      } else {
        test.assertTrue(poison == null, "Other species do not poison with their bite");
      }
    }
    test.succeed();
  }

  private WyvernCombatGameTests() {}
}
