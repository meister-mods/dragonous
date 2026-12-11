package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonCombatStats;
import io.github.meistermods.dragonous.entity.DragonPersonality.Trait;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class DragonBookMenu extends AbstractContainerMenu {
  private static final DeferredRegister<MenuType<?>> MENUS =
      DeferredRegister.create(ForgeRegistries.MENU_TYPES, Dragonous.MOD_ID);
  public static final RegistryObject<MenuType<DragonBookMenu>> TYPE =
      MENUS.register(
          "dragon_book",
          () ->
              new MenuType<>(
                  (id, inventory) -> new DragonBookMenu(id, inventory, null),
                  FeatureFlags.VANILLA_SET));

  public enum Stat {
    ATTACK(() -> Attributes.ATTACK_DAMAGE, false),
    MAGIC(DragonCombatStats.MAGIC_DAMAGE, false),
    ARMOR(() -> Attributes.ARMOR, false),
    KNOCKBACK(() -> Attributes.KNOCKBACK_RESISTANCE, true),
    PHYSICAL(DragonCombatStats.PHYSICAL_RESISTANCE, true),
    MAGIC_RESIST(DragonCombatStats.MAGIC_RESISTANCE, true),
    FIRE(DragonCombatStats.FIRE_RESISTANCE, true),
    FROST(DragonCombatStats.FROST_RESISTANCE, true);

    private final Supplier<Attribute> attribute;
    public final boolean percent;

    Stat(Supplier<Attribute> attribute, boolean percent) {
      this.attribute = attribute;
      this.percent = percent;
    }

    public String label() {
      return attribute.get().getDescriptionId();
    }
  }

  private static final Stat[] STATS = Stat.values();
  private static final int SPECIES = 0,
      STAGE = 1,
      SEX = 2,
      HEALTH = 3,
      MAX_HEALTH = 4,
      HUNGER = 5,
      BREATH = 6,
      FIRST_STAT = 7,
      TRUST = FIRST_STAT + STATS.length,
      FAME = TRUST + 1,
      FIRST_TRAIT = FAME + 1;
  private final SimpleContainerData data =
      new SimpleContainerData(FIRST_TRAIT + Trait.values().length);
  @Nullable private final DragonAnimal dragon;
  private final Player viewer;

  public static void register(IEventBus bus) {
    MENUS.register(bus);
  }

  DragonBookMenu(int id, Inventory inventory, @Nullable DragonAnimal dragon) {
    super(TYPE.get(), id);
    this.dragon = dragon;
    viewer = inventory.player;
    if (dragon != null) {
      for (var trait : Trait.values())
        data.set(FIRST_TRAIT + trait.ordinal(), dragon.getPersonality().value(trait));
      data.set(SPECIES, dragon.getSpecies().ordinal());
      data.set(SEX, dragon.isFemale() ? 1 : 0);
      if (dragon.getSpecies() == DragonSpecies.DRAGON
          && dragon.level() instanceof ServerLevel level) {
        data.set(BREATH, DragonBreath.forNest(level, dragon.getNest()).ordinal() + 1);
      }
    }
    refresh();
    addDataSlots(data);
  }

  private void refresh() {
    if (dragon == null) return;
    data.set(STAGE, dragon.getGrowthStage());
    data.set(HEALTH, Math.round(dragon.getHealth() * 10));
    data.set(MAX_HEALTH, Math.round(dragon.getMaxHealth() * 10));
    data.set(HUNGER, dragon.getHunger());
    data.set(TRUST, dragon.trust(viewer.getUUID()));
    data.set(
        FAME,
        DragonReputation.get(((ServerLevel) dragon.level()).getServer()).score(viewer.getUUID()));
    for (var stat : STATS) {
      double value = dragon.getAttributeValue(stat.attribute.get());
      data.set(FIRST_STAT + stat.ordinal(), (int) Math.round(value * (stat.percent ? 1000 : 10)));
    }
  }

  @Override
  public void broadcastChanges() {
    refresh();
    super.broadcastChanges();
  }

  public DragonSpecies species() {
    return DragonSpecies.values()[data.get(SPECIES)];
  }

  public int stage() {
    return data.get(STAGE);
  }

  public boolean female() {
    return data.get(SEX) == 1;
  }

  public int hunger() {
    return data.get(HUNGER);
  }

  public double health() {
    return data.get(HEALTH) / 10.0;
  }

  public double maxHealth() {
    return data.get(MAX_HEALTH) / 10.0;
  }

  @Nullable
  public DragonBreath breath() {
    int id = data.get(BREATH);
    return id == 0 ? null : DragonBreath.values()[id - 1];
  }

  public double value(Stat stat) {
    return data.get(FIRST_STAT + stat.ordinal()) / 10.0;
  }

  public int trust() {
    return data.get(TRUST);
  }

  public int fame() {
    return data.get(FAME);
  }

  public int trait(Trait trait) {
    return data.get(FIRST_TRAIT + trait.ordinal());
  }

  @Override
  public boolean stillValid(Player player) {
    return player == viewer
        && (dragon == null
            ? player.level().isClientSide
            : dragon.isAlive()
                && dragon.level() == player.level()
                && player.distanceToSqr(dragon) <= 64
                && player.isHolding(ModItems.DRAGON_BOOK.get()));
  }

  @Override
  public ItemStack quickMoveStack(Player player, int index) {
    return ItemStack.EMPTY;
  }
}
