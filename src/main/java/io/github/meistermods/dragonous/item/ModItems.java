package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.entity.ModAnimals;
import io.github.meistermods.dragonous.entity.ModResidents;
import io.github.meistermods.dragonous.frontier.FieldJournal;
import io.github.meistermods.dragonous.nest.NestEggItem;
import io.github.meistermods.dragonous.sanctuary.SanctuaryMarker;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
  private static final DeferredRegister<Block> BLOCKS =
      DeferredRegister.create(ForgeRegistries.BLOCKS, Dragonous.MOD_ID);
  public static final RegistryObject<ElderRunestone> ELDER_RUNESTONE =
      BLOCKS.register("elder_runestone", ElderRunestone::new);
  public static final RegistryObject<Block> FOSSIL_BED =
      BLOCKS.register(
          "fossil_bed",
          () ->
              new Block(
                  BlockBehaviour.Properties.copy(Blocks.TERRACOTTA)
                      .strength(2.5F)
                      .requiresCorrectToolForDrops()));
  public static final RegistryObject<Block> MANA_GEODE =
      BLOCKS.register(
          "mana_geode",
          () ->
              new Block(
                  BlockBehaviour.Properties.copy(Blocks.AMETHYST_BLOCK)
                      .strength(3.5F)
                      .requiresCorrectToolForDrops()
                      .lightLevel(s -> 12)));
  public static final RegistryObject<Block> SUNBLOOM =
      BLOCKS.register(
          "sunbloom",
          () ->
              new FlowerBlock(
                  () -> MobEffects.REGENERATION,
                  6,
                  BlockBehaviour.Properties.copy(Blocks.POPPY).lightLevel(s -> 5)));
  private static final DeferredRegister<Item> ITEMS =
      DeferredRegister.create(ForgeRegistries.ITEMS, Dragonous.MOD_ID);
  public static final RegistryObject<Block> SANCTUARY_MARKER =
      BLOCKS.register("sanctuary_marker", SanctuaryMarker::new);
  public static final RegistryObject<Item> ATLAS =
      ITEMS.register("wilds_atlas", () -> new FieldJournal(true));
  public static final RegistryObject<Item> CHRONICLE =
      ITEMS.register("wilds_chronicle", () -> new FieldJournal(false));
  public static final RegistryObject<Item> PANNIERS =
      ITEMS.register("dragon_panniers", () -> new Item(new Item.Properties().stacksTo(1)));
  private static final DeferredRegister<CreativeModeTab> TABS =
      DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Dragonous.MOD_ID);
  public static final RegistryObject<Item> WILDS_CHARM =
      ITEMS.register("wilds_charm", () -> new WildsCharm(new Item.Properties().stacksTo(1)));
  public static final RegistryObject<Item> DRAGON_BOOK =
      ITEMS.register("dragon_book", () -> new DragonBook(new Item.Properties().stacksTo(1)));
  public static final RegistryObject<Item> NEST_EGG =
      ITEMS.register(
          "nest_egg", () -> new NestEggItem(new Item.Properties().stacksTo(1).fireResistant()));
  public static final RegistryObject<Item> HORN = registerMaterial("dragon_horn");
  public static final RegistryObject<Item> BONE = registerMaterial("dragon_bone");
  public static final RegistryObject<Item> PLATE = registerMaterial("drake_bone_plate");
  public static final RegistryObject<Item> HEART = registerMaterial("dragon_heart");
  public static final RegistryObject<Item> MEMBRANE = registerMaterial("sky_dragon_membrane");
  public static final RegistryObject<Item> MANA_CRYSTAL = registerMaterial("mana_crystal");
  public static final RegistryObject<Item> VENOM =
      ITEMS.register(
          "wyvern_venom", () -> new Item(new Item.Properties().craftRemainder(Items.GLASS_BOTTLE)));
  public static final RegistryObject<Item> ELDER_SEAL = registerMaterial("elder_seal");
  public static final RegistryObject<Item> DRAGON_FOCUS =
      ITEMS.register("dragon_focus", DragonFocus::new);
  private static final EnumMap<DragonPalette, RegistryObject<Item>> HIDES =
      new EnumMap<>(DragonPalette.class);

  public static ItemStack hide(DragonPalette back) {
    return new ItemStack(HIDES.get(back).get());
  }

  public static Collection<RegistryObject<Item>> entries() {
    return ITEMS.getEntries();
  }

  private static void registerEgg(String name, Supplier<? extends EntityType<? extends Mob>> type) {
    // The species colors are painted into the sprite. White preserves them under Forge's item tint.
    ITEMS.register(
        name + "_spawn_egg",
        () -> new ForgeSpawnEggItem(type, 0xFFFFFF, 0xFFFFFF, new Item.Properties()));
  }

  private static RegistryObject<Item> registerMaterial(String name) {
    return ITEMS.register(name, () -> new Item(new Item.Properties()));
  }

  public static void register(IEventBus bus) {
    BLOCKS.register(bus);
    for (var block : List.of(FOSSIL_BED, MANA_GEODE, SUNBLOOM, SANCTUARY_MARKER)) {
      ITEMS.register(
          block.getId().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
    }
    ITEMS.register(
        "elder_runestone", () -> new BlockItem(ELDER_RUNESTONE.get(), new Item.Properties()));
    for (var species : DragonSpecies.values()) {
      registerEgg(species.id, () -> ModAnimals.type(species));
    }
    registerEgg("hamlet_resident", ModResidents.RESIDENT);
    registerEgg("hamlet_hunter", ModResidents.HUNTER);
    for (var palette : DragonPalette.values()) {
      HIDES.put(palette, registerMaterial(palette.id() + "_dragon_hide"));
    }
    registerMaterial("wyvern_venom_gland");
    SurvivalEquipment.register(ITEMS, BONE, PLATE, MEMBRANE);
    ITEMS.register(bus);
    TABS.register(
        "main",
        () ->
            CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.dragonous.main"))
                .icon(() -> WILDS_CHARM.get().getDefaultInstance())
                .displayItems(
                    (parameters, output) ->
                        ITEMS.getEntries().forEach(item -> output.accept(item.get())))
                .build());
    TABS.register(bus);
  }

  private ModItems() {}
}
