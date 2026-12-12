package io.github.meistermods.dragonous.item;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonBreath;
import io.github.meistermods.dragonous.entity.DragonCombatStats;
import io.github.meistermods.dragonous.entity.DragonCombatTraits;
import io.github.meistermods.dragonous.entity.DragonMorph;
import io.github.meistermods.dragonous.entity.DragonPersonality.Trait;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.nest.DragonLineage;
import io.github.meistermods.dragonous.nest.NestRecovery;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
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
                  (id, inventory) ->
                      new DragonBookMenu(id, inventory, null, InteractionHand.MAIN_HAND),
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
      FIRST_TRAIT = FAME + 1,
      GENES = FIRST_TRAIT + Trait.values().length,
      MORPH = GENES + DragonCombatTraits.Trait.values().length,
      MOLT = MORPH + 1,
      PINNED = MOLT + 1,
      FIELD_ID = PINNED + 1,
      ANCESTORS = FIELD_ID + 2,
      KNOWN = ANCESTORS + 12,
      CHILD_COUNT = KNOWN + 1,
      CHILD_INDEX = CHILD_COUNT + 1,
      CHILD_ID = CHILD_INDEX + 1,
      NEST = CHILD_ID + 2,
      CASE = NEST + 5,
      EGG = CASE + 1,
      MINUTES = EGG + 2,
      PLACED = MINUTES + 1,
      LAST = PLACED + 1,
      GROWTH = LAST + 5;
  public static final int PIN = 0, NEXT_CHILD = 1, PREVIOUS_CHILD = 2, RECOVER = 3;
  private final MenuNumbers data = new MenuNumbers(GROWTH + 1);
  @Nullable private UUID offeredEgg;
  private long nextReport;
  @Nullable private final DragonAnimal dragon;
  private final Player viewer;
  private final InteractionHand hand;
  private List<UUID> children = List.of();

  public static void register(IEventBus bus) {
    MENUS.register(bus);
  }

  DragonBookMenu(int id, Inventory inventory, @Nullable DragonAnimal dragon, InteractionHand hand) {
    super(TYPE.get(), id);
    this.hand = hand;
    this.dragon = dragon;
    viewer = inventory.player;
    if (dragon != null) {
      var lineage = DragonLineage.get(((ServerLevel) dragon.level()).getServer());
      lineage.remember(dragon);
      var subject = dragon.getUUID();
      data.setInt(FIELD_ID, MenuNumbers.fieldId(subject));
      for (int i = 0; i < 2; i++) {
        UUID parent = lineage.parent(subject, i == 0);
        relative(i, parent);
        relative(2 + 2 * i, lineage.parent(parent, true));
        relative(3 + 2 * i, lineage.parent(parent, false));
      }
      children = lineage.children(subject);
      data.set(CHILD_COUNT, Math.min(32767, children.size()));
      if (!children.isEmpty()) showChild(0);
      for (var trait : DragonCombatTraits.Trait.values()) {
        var traits = dragon.getCombatTraits();
        data.set(GENES + trait.ordinal(), traits.score(trait) + 128 * traits.mutation(trait));
      }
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
    if (viewer instanceof ServerPlayer keeper && keeper.serverLevel().getGameTime() >= nextReport) {
      nextReport = keeper.serverLevel().getGameTime() + 20;
      writePosition(NEST, dragon.getNest());
      var report = NestRecovery.request(dragon, keeper);
      offeredEgg = report == null ? null : report.egg();
      data.set(CASE, report == null ? 0 : report.status().ordinal());
      if (report != null) {
        data.setInt(EGG, MenuNumbers.fieldId(offeredEgg));
        data.set(MINUTES, report.minutes());
        data.set(PLACED, report.placed() != null ? 1 : 0);
        if (report.placed() != null) writePosition(LAST, report.placed());
      }
    }
    data.set(MORPH, dragon.getAppearance().morph().ordinal());
    data.set(MOLT, dragon.hasMolt() ? 1 : 0);
    data.set(
        PINNED,
        dragon.getUUID().equals(DragonBook.selectedMate(viewer.getItemInHand(hand))) ? 1 : 0);
    data.set(STAGE, dragon.getGrowthStage());
    data.set(GROWTH, dragon.progressToNextStage());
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

  private void writePosition(int slot, BlockPos pos) {
    data.setInt(slot, pos.getX());
    data.set(slot + 2, pos.getY());
    data.setInt(slot + 3, pos.getZ());
  }

  private String position(int slot) {
    return data.getInt(slot) + ", " + data.get(slot + 2) + ", " + data.getInt(slot + 3);
  }

  public String nest() {
    return position(NEST);
  }

  @Nullable
  public String eggTrail() {
    return data.get(PLACED) == 0 ? null : position(LAST);
  }

  public NestRecovery.Status report() {
    return NestRecovery.Status.values()[data.get(CASE)];
  }

  public String eggId() {
    return MenuNumbers.displayId(data.getInt(EGG));
  }

  public int minutes() {
    return data.get(MINUTES);
  }

  public int growth() {
    return data.get(GROWTH);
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

  private void relative(int index, @Nullable UUID id) {
    if (id == null) return;
    data.set(KNOWN, data.get(KNOWN) | (1 << index));
    data.setInt(ANCESTORS + index * 2, MenuNumbers.fieldId(id));
  }

  private void showChild(int index) {
    data.set(CHILD_INDEX, index);
    data.setInt(CHILD_ID, MenuNumbers.fieldId(children.get(index)));
  }

  public String fieldId() {
    return MenuNumbers.displayId(data.getInt(FIELD_ID));
  }

  public DragonMorph morph() {
    return DragonMorph.values()[data.get(MORPH)];
  }

  public boolean hasMolt() {
    return data.get(MOLT) > 0;
  }

  public boolean pinned() {
    return data.get(PINNED) > 0;
  }

  public int childCount() {
    return data.get(CHILD_COUNT);
  }

  public int childIndex() {
    return data.get(CHILD_INDEX);
  }

  public String childId() {
    return childCount() == 0 ? "—" : MenuNumbers.displayId(data.getInt(CHILD_ID));
  }

  public String ancestor(int index) {
    return (data.get(KNOWN) & (1 << index)) == 0
        ? "—"
        : MenuNumbers.displayId(data.getInt(ANCESTORS + index * 2));
  }

  public int gene(DragonCombatTraits.Trait trait) {
    return data.get(GENES + trait.ordinal()) & 127;
  }

  public int mutation(DragonCombatTraits.Trait trait) {
    return data.get(GENES + trait.ordinal()) >> 7;
  }

  @Override
  public boolean clickMenuButton(Player player, int action) {
    if (!(player instanceof ServerPlayer)
        || dragon == null
        || player.containerMenu != this
        || !stillValid(player)
        || player.isSpectator()
        || !player.canReach(dragon, 0)
        || !player.hasLineOfSight(dragon)) return false;
    if (action == RECOVER) {
      if (offeredEgg == null || !NestRecovery.accept(dragon, (ServerPlayer) player, offeredEgg))
        return false;
      nextReport = 0;
    } else if (action == PIN) {
      var stack = player.getItemInHand(hand);
      if (dragon.getUUID().equals(DragonBook.selectedMate(stack)))
        DragonBook.select(stack, (ServerPlayer) player, null);
      else if (dragon.getGrowthStage() >= DragonAnimal.ADULT_STAGE)
        DragonBook.select(stack, (ServerPlayer) player, dragon);
      else return false;
      player.getInventory().setChanged();
      player.inventoryMenu.broadcastChanges();
    } else if ((action == NEXT_CHILD || action == PREVIOUS_CHILD) && childCount() > 1) {
      showChild(Math.floorMod(childIndex() + (action == NEXT_CHILD ? 1 : -1), childCount()));
    } else return false;
    broadcastChanges();
    return true;
  }

  @Override
  public boolean stillValid(Player player) {
    return player == viewer
        && (dragon == null
            ? player.level().isClientSide
            : dragon.isAlive()
                && dragon.level() == player.level()
                && player.distanceToSqr(dragon) <= 64
                && player.getItemInHand(hand).is(ModItems.DRAGON_BOOK.get()));
  }

  @Override
  public ItemStack quickMoveStack(Player player, int index) {
    return ItemStack.EMPTY;
  }
}
