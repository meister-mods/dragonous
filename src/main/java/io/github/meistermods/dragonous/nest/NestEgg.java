package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.entity.DragonSpecies;
import io.github.meistermods.dragonous.item.ModItems;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

record NestEgg(
    UUID id,
    GlobalPos home,
    DragonSpecies species,
    DragonPalette shell,
    DragonPalette bands,
    boolean wild,
    @Nullable EggParents parents,
    int incubationSeconds,
    @Nullable UUID keeper) {
  static final int HATCH_SECONDS = 1200;

  NestEgg(
      UUID id,
      GlobalPos home,
      DragonSpecies species,
      DragonPalette shell,
      DragonPalette bands,
      boolean wild,
      @Nullable EggParents parents) {
    this(id, home, species, shell, bands, wild, parents, 0, null);
  }

  NestEgg incubate() {
    return new NestEgg(
        id, home, species, shell, bands, wild, parents, incubationSeconds + 1, keeper);
  }

  NestEgg entrustedTo(UUID player) {
    return new NestEgg(id, home, species, shell, bands, false, parents, incubationSeconds, player);
  }

  static NestEgg create(
      GlobalPos home,
      DragonSpecies species,
      DragonAppearance family,
      RandomSource random,
      boolean wild) {
    return new NestEgg(
        Mth.createInsecureUUID(random), home, species, family.base(), family.back(), wild, null);
  }

  ItemStack item() {
    var stack = new ItemStack(ModItems.NEST_EGG.get());
    stack.getOrCreateTag().put("NestEgg", save());
    return stack;
  }

  @Nullable
  static NestEgg fromItem(ItemStack stack) {
    return stack.hasTag() && stack.is(ModItems.NEST_EGG.get())
        ? read(stack.getTag().getCompound("NestEgg"))
        : null;
  }

  CompoundTag save() {
    var tag = new CompoundTag();
    tag.putUUID("Id", id);
    writePosition(tag, home);
    tag.putString("Species", species.id);
    tag.putString("Shell", shell.id());
    tag.putString("Bands", bands.id());
    tag.putBoolean("Wild", wild);
    if (incubationSeconds > 0) tag.putInt("IncubationSeconds", incubationSeconds);
    if (parents != null) tag.put("Parents", parents.save());
    if (keeper != null) tag.putUUID("Keeper", keeper);
    return tag;
  }

  static void writePosition(CompoundTag tag, GlobalPos pos) {
    tag.putString("Dimension", pos.dimension().location().toString());
    tag.putLong("Pos", pos.pos().asLong());
  }

  @Nullable
  static GlobalPos readPosition(CompoundTag tag) {
    var dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
    return dimension == null || !tag.contains("Pos", Tag.TAG_LONG)
        ? null
        : GlobalPos.of(
            ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(tag.getLong("Pos")));
  }

  @Nullable
  static NestEgg read(CompoundTag tag) {
    var home = readPosition(tag);
    if (home == null || !tag.hasUUID("Id")) return null;
    for (var species : DragonSpecies.values()) {
      if (species.id.equals(tag.getString("Species")))
        return new NestEgg(
            tag.getUUID("Id"),
            home,
            species,
            palette(tag.getString("Shell")),
            palette(tag.getString("Bands")),
            tag.getBoolean("Wild"),
            EggParents.read(tag.getCompound("Parents")),
            Mth.clamp(tag.getInt("IncubationSeconds"), 0, HATCH_SECONDS),
            !tag.getBoolean("Wild") && tag.hasUUID("Keeper") ? tag.getUUID("Keeper") : null);
    }
    return null;
  }

  private static DragonPalette palette(String name) {
    for (var palette : DragonPalette.values()) if (palette.id().equals(name)) return palette;
    return DragonPalette.TIDE;
  }
}
