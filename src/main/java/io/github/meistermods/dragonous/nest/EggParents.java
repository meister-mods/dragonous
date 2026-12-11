package io.github.meistermods.dragonous.nest;

import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonPersonality;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

record EggParents(Parent mother, Parent father) {
  record Parent(UUID id, DragonAppearance appearance, DragonPersonality temperament) {
    Parent(DragonAnimal dragon) {
      this(dragon.getUUID(), dragon.getAppearance(), dragon.getPersonality());
    }

    CompoundTag save() {
      var tag = new CompoundTag();
      tag.putUUID("Id", id);
      appearance.writeTo(tag);
      temperament.writeTo(tag);
      return tag;
    }

    @Nullable
    static Parent read(CompoundTag tag) {
      var temperament = DragonPersonality.read(tag);
      return tag.hasUUID("Id") && temperament != null
          ? new Parent(tag.getUUID("Id"), DragonAppearance.fromTag(tag), temperament)
          : null;
    }
  }

  static EggParents of(DragonAnimal first, DragonAnimal second) {
    return first.isFemale()
        ? new EggParents(new Parent(first), new Parent(second))
        : new EggParents(new Parent(second), new Parent(first));
  }

  void apply(DragonAnimal child, RandomSource random) {
    var a = mother.appearance;
    var b = father.appearance;
    child.setAppearance(
        new DragonAppearance(
            random.nextBoolean() ? a.base() : b.base(),
            random.nextBoolean() ? a.back() : b.back(),
            random.nextBoolean() ? a.markings() : b.markings(),
            random.nextBoolean() ? a.pattern() : b.pattern()));
    child.setPersonality(DragonPersonality.inherit(mother.temperament, father.temperament, random));
  }

  CompoundTag save() {
    var tag = new CompoundTag();
    tag.put("Mother", mother.save());
    tag.put("Father", father.save());
    return tag;
  }

  @Nullable
  static EggParents read(CompoundTag tag) {
    var mother = Parent.read(tag.getCompound("Mother"));
    var father = Parent.read(tag.getCompound("Father"));
    return mother == null || father == null || mother.id.equals(father.id)
        ? null
        : new EggParents(mother, father);
  }
}
