package io.github.meistermods.dragonous;

import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.frontier.JournalMenu;
import io.github.meistermods.dragonous.item.DragonBookMenu;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.nest.NestEggs;
import io.github.meistermods.dragonous.sanctuary.SanctuaryMarker;
import io.github.meistermods.dragonous.village.ResidentReputationMenu;
import io.github.meistermods.dragonous.world.DragonNests;
import io.github.meistermods.dragonous.world.hamlet.HamletWorldgen;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(Dragonous.MOD_ID)
public final class Dragonous {
  public static final String MOD_ID = "dragonous";

  public Dragonous(FMLJavaModLoadingContext context) {
    ModAnimals.register(context.getModEventBus());
    ModResidents.register(context.getModEventBus());
    ModItems.register(context.getModEventBus());
    NestEggs.register(context.getModEventBus());
    SanctuaryMarker.register(context.getModEventBus());
    DragonBookMenu.register(context.getModEventBus());
    JournalMenu.register(context.getModEventBus());
    ResidentReputationMenu.register(context.getModEventBus());
    DragonNests.register(context.getModEventBus());
    HamletWorldgen.register(context.getModEventBus());
  }
}
