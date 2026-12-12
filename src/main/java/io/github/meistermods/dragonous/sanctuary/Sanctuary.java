package io.github.meistermods.dragonous.sanctuary;

import io.github.meistermods.dragonous.DragonProgress;
import io.github.meistermods.dragonous.MenuNumbers;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.frontier.Chronicle;
import io.github.meistermods.dragonous.frontier.JournalMenu;
import io.github.meistermods.dragonous.frontier.Survey;
import io.github.meistermods.dragonous.item.DragonFocus;
import io.github.meistermods.dragonous.item.DragonHorn;
import io.github.meistermods.dragonous.item.ModItems;
import io.github.meistermods.dragonous.nest.DragonLineage;
import io.github.meistermods.dragonous.world.PlacementCommit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Eight building sites around a player-placed post. The post can offer work, only a visiting animal
 * can perform it.
 */
public final class Sanctuary extends BlockEntity {
  public static final int RADIUS = 24, CAPACITY = 96;
  @Nullable private UUID keeper;
  final PlacementCommit placement = new PlacementCommit();
  private boolean working;
  private int energy, visits, projects;
  private long alarm;
  private final SimpleContainer supplies =
      new SupplyInventory() {
        @Override
        public boolean stillValid(Player player) {
          return belongsTo(player)
              && !player.isSpectator()
              && player.isAlive()
              && Container.stillValidBlockEntity(Sanctuary.this, player);
        }

        @Override
        public void setChanged() {
          super.setChanged();
          Sanctuary.this.setChanged();
        }
      };

  public Sanctuary(BlockPos pos, BlockState state) {
    super(SanctuaryMarker.TYPE.get(), pos, state);
  }

  public boolean belongsTo(Player player) {
    return player.getUUID().equals(keeper);
  }

  public SimpleContainer supplies() {
    return supplies;
  }

  public boolean working() {
    return working;
  }

  public int energy() {
    return energy;
  }

  public int visits() {
    return visits;
  }

  public int projects() {
    return projects;
  }

  public void claim(ServerPlayer player) {
    if (keeper != null || player.level() != level) return;
    keeper = player.getUUID();
    setChanged();
    Survey.get(player.serverLevel()).pin(keeper, Survey.Site.SANCTUARY, worldPosition);
    Chronicle.record(player.serverLevel(), worldPosition, Chronicle.Event.SANCTUARY);
    DragonProgress.award(player, "sanctuary");
  }

  @Nullable
  public ServerPlayer keeper() {
    if (keeper == null || !(level instanceof ServerLevel server)) return null;
    var p = server.getPlayerByUUID(keeper);
    return p instanceof ServerPlayer owner
            && !owner.isSpectator()
            && owner.isAlive()
            && worldPosition.closerToCenterThan(p.position(), 48)
        ? owner
        : null;
  }

  public boolean resident(DragonAnimal d) {
    return d.isAlive()
        && d.level() == level
        && d.getNest().closerThan(worldPosition, RADIUS)
        && worldPosition.closerToCenterThan(d.position(), RADIUS)
        && keeper != null
        && d.trust(keeper) >= 35;
  }

  /** Check only the eight offsets. A station just over an unloaded chunk boundary stays offline. */
  public EnumMap<Facility, BlockPos> facilities() {
    var map = new EnumMap<Facility, BlockPos>(Facility.class);
    if (level == null) return map;
    for (int x = -2; x <= 2; x += 2)
      for (int z = -2; z <= 2; z += 2) {
        if (x == 0 && z == 0) continue;
        var at = worldPosition.offset(x, 0, z);
        if (!level.hasChunkAt(at)) continue;
        var state = level.getBlockState(at);
        for (var f : Facility.values())
          if (state.is(f.block)) {
            if (f == Facility.RUNWAY
                && (!level.isEmptyBlock(at.above())
                    || !level.isEmptyBlock(at.above(2))
                    || !level.isEmptyBlock(at.above(3)))) continue;
            map.putIfAbsent(f, at);
          }
      }
    return map;
  }

  public static boolean hatchery(ServerLevel world, BlockPos egg, UUID keeper) {
    var site = egg.below();
    if (!world.getBlockState(site).is(Facility.HATCHERY.block)) return false;
    for (int x = -2; x <= 2; x += 2)
      for (int z = -2; z <= 2; z += 2) {
        if (x == 0 && z == 0) continue;
        var p = site.offset(x, 0, z);
        if (world.hasChunkAt(p)
            && world.getBlockEntity(p) instanceof Sanctuary post
            && keeper.equals(post.keeper)) return true;
      }
    return false;
  }

  @Nullable
  public static Sanctuary at(ServerLevel world, BlockPos pos) {
    return world.hasChunkAt(pos)
            && world.getBlockEntity(pos) instanceof Sanctuary post
            && !post.isRemoved()
        ? post
        : null;
  }

  static void tick(Level level, BlockPos pos, BlockState state, Sanctuary post) {
    if (level instanceof ServerLevel server
        && Math.floorMod(server.getGameTime() + pos.asLong(), 80) == 0) post.offer(server);
  }

  private List<DragonAnimal> residents(ServerLevel server) {
    return server.getEntitiesOfClass(
        DragonAnimal.class, new AABB(worldPosition).inflate(RADIUS), this::resident);
  }

  void offer(ServerLevel server) {
    var owner = keeper();
    if (owner == null) return;
    var sites = facilities();
    if (sites.isEmpty()) return;
    var dragons = residents(server);
    if (sites.containsKey(Facility.WATCH) && server.getGameTime() >= alarm) {
      var danger =
          server.getEntitiesOfClass(
              Mob.class,
              new AABB(worldPosition).inflate(RADIUS),
              m ->
                  m.isAlive()
                      && (m instanceof Enemy
                          || m instanceof DragonAnimal d && !resident(d) && d.getTarget() != null));
      if (!danger.isEmpty()) {
        alarm = server.getGameTime() + 600;
        owner.displayClientMessage(text("alarm", danger.size()), false);
        server.playSound(
            null,
            sites.get(Facility.WATCH),
            SoundEvents.BELL_BLOCK,
            SoundSource.BLOCKS,
            .7F,
            1.25F);
      }
    }
    if (sites.containsKey(Facility.OBSERVATORY)) {
      var tree = DragonLineage.get(server.getServer());
      dragons.forEach(tree::remember);
    }
    int start = Math.floorMod(Math.floorDiv(server.getGameTime(), 80), Math.max(1, dragons.size()));
    for (int i = 0; i < dragons.size(); i++) {
      if (dragons.get((start + i) % dragons.size()).inviteTo(this, owner, sites)) break;
    }
  }

  public void completed(ServerPlayer player, boolean job, int charge) {
    visits++;
    energy = Mth.clamp(energy + charge, 0, CAPACITY);
    if (job) {
      projects++;
      DragonProgress.award(player, "labor");
    }
    setChanged();
  }

  public void inspect(ServerPlayer owner, ItemStack held) {
    if (!belongsTo(owner) || !supplies.stillValid(owner)) return;
    if (held.getItem() instanceof DragonHorn) {
      working = !working;
      setChanged();
      owner.displayClientMessage(text(working ? "on" : "off"), true);
    } else if (held.is(ModItems.DRAGON_FOCUS.get())) {
      int draw =
          facilities().containsKey(Facility.RESERVOIR) ? DragonFocus.refill(held, energy) : 0;
      energy -= draw;
      setChanged();
      owner.displayClientMessage(text("draw", draw, energy), true);
    } else if (owner.isShiftKeyDown()) {
      owner.openMenu(
          new SimpleMenuProvider(
              (id, inv, p) -> new ChestMenu(MenuType.GENERIC_9x1, id, inv, supplies, 1),
              text("supplies")));
    } else {
      var sites = facilities();
      var entries = new ArrayList<JournalMenu.Entry>();
      var world = owner.serverLevel();
      var dragons = residents(world);
      entries.add(
          entry(
              text("status", RADIUS, dragons.size(), sites.size()),
              text("totals", energy, visits, projects)));
      entries.add(entry(text(working ? "on" : "off"), text("instructions")));
      for (var f : Facility.values()) {
        var p = sites.get(f);
        entries.add(
            entry(
                f.title().copy().append(" · ").append(f.block.getName()),
                p == null ? text("build") : text("active", p.getX(), p.getY(), p.getZ())));
      }
      if (sites.containsKey(Facility.OBSERVATORY)) {
        var tree = DragonLineage.get(world.getServer());
        for (var d : dragons) {
          if (entries.size() >= 46) break;
          entries.add(
              entry(
                  text(
                      "resident",
                      Component.translatable("entity.dragonous." + d.getSpecies().id),
                      code(d.getUUID()),
                      d.getGrowthStage(),
                      d.getHunger()),
                  text(
                      "kin",
                      code(tree.parent(d.getUUID(), true)),
                      code(tree.parent(d.getUUID(), false)),
                      d.trust(owner.getUUID()))));
        }
      }
      JournalMenu.open(
          owner,
          JournalMenu.View.SANCTUARY,
          worldPosition,
          getBlockState().getBlock().getName(),
          entries);
    }
  }

  private JournalMenu.Entry entry(Component name, Component detail) {
    return new JournalMenu.Entry(worldPosition, 0, name, detail);
  }

  private static String code(@Nullable UUID id) {
    return id == null ? "—" : MenuNumbers.displayId(MenuNumbers.fieldId(id));
  }

  public static Component text(String key, Object... args) {
    return Component.translatable("sanctuary.dragonous." + key, args);
  }

  @Override
  public void load(CompoundTag tag) {
    super.load(tag);
    placement.clear();
    keeper = tag.hasUUID("Keeper") ? tag.getUUID("Keeper") : null;
    working = tag.getBoolean("Work");
    energy = Mth.clamp(tag.getInt("Energy"), 0, CAPACITY);
    visits = tag.getInt("Visits");
    projects = tag.getInt("Jobs");
    supplies.fromTag(tag.getList("Supplies", Tag.TAG_COMPOUND));
  }

  @Override
  protected void saveAdditional(CompoundTag tag) {
    super.saveAdditional(tag);
    if (keeper != null) tag.putUUID("Keeper", keeper);
    tag.putBoolean("Work", working);
    tag.putInt("Energy", energy);
    tag.putInt("Visits", visits);
    tag.putInt("Jobs", projects);
    tag.put("Supplies", supplies.createTag());
  }
}
