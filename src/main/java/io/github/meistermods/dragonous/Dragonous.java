package io.github.meistermods.dragonous;

import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.world.DragonNests;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(Dragonous.MOD_ID)
public final class Dragonous {
  public static final String MOD_ID = "dragonous";

  public Dragonous(FMLJavaModLoadingContext context) {
    ModAnimals.register(context.getModEventBus());
    ModItems.register(context.getModEventBus());
    DragonNests.register(context.getModEventBus());
  }
}
