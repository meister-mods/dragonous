package io.github.meistermods.dragonous.entity;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.entity.DragonPersonality.Trait;
import io.github.meistermods.dragonous.nest.NestEggs;
import io.github.meistermods.dragonous.reputation.DragonReputation;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.Vec3;

/** Only the server owns the personal history for this dragon. */
final class DragonBonds {
  private record Memory(int trust, long nextCare) {}

  private static final Memory STRANGER = new Memory(0, 0);
  private static final TagKey<Item> FOOD =
      TagKey.create(
          Registries.ITEM,
          ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "dragon_offerings"));
  private final DragonAnimal dragon;
  private final Map<UUID, Memory> players = new HashMap<>();

  DragonBonds(DragonAnimal dragon) {
    this.dragon = dragon;
  }

  int trust(UUID player) {
    return players.getOrDefault(player, STRANGER).trust();
  }

  void harmedBy(ServerPlayer player) {
    var temperament = dragon.getPersonality();
    int loss =
        16 + temperament.value(Trait.AGGRESSION) / 10 - temperament.value(Trait.LOYALTY) / 20;
    players.put(
        player.getUUID(),
        new Memory(
            Math.max(0, trust(player.getUUID()) - loss), dragon.level().getGameTime() + 1200));
  }

  private boolean rejects(ServerPlayer player) {
    return DragonReputation.get(player.server).score(player.getUUID())
            <= DragonAnimal.ATTACK_ON_SIGHT
        || NestEggs.isWanted(dragon, player);
  }

  @Nullable
  private String distress() {
    var personality = dragon.getPersonality();
    int courage = personality.value(Trait.COURAGE);
    float health = dragon.getMaxHealth();
    if (dragon.getHealth() <= health * (0.50F - 0.003F * courage)) return "wounded";
    if (courage < 60
        && (dragon.isFullyFrozen()
            || (dragon.isOnFire()
                && !dragon.fireImmune()
                && !dragon.hasEffect(MobEffects.FIRE_RESISTANCE)))) return "panic";
    if (dragon.getHunger() <= 2 + personality.value(Trait.GREED) / 25) return "hungry";
    return null;
  }

  void checkRider(float healthLost) {
    if (!(dragon.getFirstPassenger() instanceof ServerPlayer rider) || !dragon.isAlive()) return;
    String reason;
    if (rejects(rider)
        || dragon.getTarget() == rider
        || (dragon.getTarget() instanceof ServerPlayer thief && NestEggs.isWanted(dragon, thief))) {
      reason = "hostile";
    } else if (dragon.getGrowthStage() < DragonAnimal.ADULT_STAGE
        || trust(rider.getUUID()) < dragon.getPersonality().trustToKeepRider()) {
      reason = "trust";
    } else {
      reason = distress();
      if (reason == null && healthLost > 0) {
        float chance = dragon.getPersonality().impactBuckChance(healthLost / dragon.getMaxHealth());
        if (chance >= 1 || (chance > 0 && dragon.getRandom().nextFloat() < chance))
          reason = "impact";
      }
    }
    if (reason == null) return;
    rider.stopRiding();
    if (rider.getVehicle() == dragon) return; // A Forge dismount listener can veto the separation.
    Vec3 side = Vec3.directionFromRotation(0, dragon.getYRot() + 90);
    if (side.dot(rider.position().subtract(dragon.position())) < 0) side = side.scale(-1);
    rider.push(0.4 * side.x, 0.22, 0.4 * side.z);
    rider.hurtMarked = true;
    rider.displayClientMessage(Component.translatable("bond.dragonous.buck." + reason), true);
  }

  InteractionResult interact(Player user, InteractionHand hand) {
    var held = user.getItemInHand(hand);
    boolean empty = held.isEmpty();
    if (empty && (hand != InteractionHand.MAIN_HAND || !user.getOffhandItem().isEmpty()))
      return InteractionResult.PASS;
    boolean feeding = held.is(FOOD);
    var potion = PotionUtils.getPotion(held);
    boolean healing =
        held.is(Items.POTION) && (potion == Potions.HEALING || potion == Potions.STRONG_HEALING);
    if (!empty && !feeding && !healing) return InteractionResult.PASS;
    if (!(user instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
    if (!player.isAlive() || player.isSpectator() || !player.canReach(dragon, 0))
      return InteractionResult.PASS;
    // A hungry animal may take a peace offering even from a disliked player. Egg theft takes
    // priority.
    if (NestEggs.isWanted(dragon, player)
        || (!feeding
            && (DragonReputation.get(player.server).score(player.getUUID())
                    <= DragonAnimal.ATTACK_ON_SIGHT
                || dragon.getTarget() != null))
        || dragon.isVehicle()
        || !dragon.getMainHandItem().isEmpty()) return reply(player, "wary");
    if (empty && !player.isShiftKeyDown()) {
      if (dragon.getGrowthStage() < DragonAnimal.ADULT_STAGE) return reply(player, "young");
      if (trust(player.getUUID()) < dragon.getPersonality().ridingTrust())
        return reply(player, "standing");
      if (dragon.hungryForHunt() || dragon.isLeashed() || distress() != null)
        return reply(player, "unready");
      if (!player.startRiding(dragon)) return reply(player, "unready");
      dragon.getNavigation().stop();
      return reply(player, "mounted");
    }
    var id = player.getUUID();
    var now = dragon.level().getGameTime();
    if (players.getOrDefault(id, STRANGER).nextCare() > now) return reply(player, "wait");
    var temperament = dragon.getPersonality();
    int gain;
    int fame;
    String response;
    if (feeding) {
      if (dragon.getHunger() >= DragonAnimal.MAX_HUNGER) return reply(player, "full");
      dragon.setHunger(dragon.getHunger() + 4);
      if (!player.getAbilities().instabuild) held.shrink(1);
      gain = 5 + temperament.value(Trait.GREED) / 20;
      fame = 2;
      response = "fed";
    } else if (healing) {
      float before = dragon.getHealth();
      if (before >= dragon.getMaxHealth()) return reply(player, "healthy");
      dragon.heal(potion == Potions.STRONG_HEALING ? 8 : 4);
      if (dragon.getHealth() <= before) return reply(player, "healthy");
      if (!player.getAbilities().instabuild)
        player.setItemInHand(
            hand, ItemUtils.createFilledResult(held, player, new ItemStack(Items.GLASS_BOTTLE)));
      gain = 10;
      fame = 2;
      response = "healed";
    } else {
      gain = 2 + temperament.value(Trait.CURIOSITY) / 25;
      fame = 1;
      response = "greeted";
    }
    players.put(
        id,
        new Memory(
            Math.min(100, trust(id) + gain), now + 600 - 3 * temperament.value(Trait.SOCIABILITY)));
    DragonReputation.get(player.server).adjust(id, fame);
    player
        .serverLevel()
        .sendParticles(
            ParticleTypes.HAPPY_VILLAGER,
            dragon.getX(),
            dragon.getY() + dragon.getBbHeight(),
            dragon.getZ(),
            4,
            0.25,
            0.12,
            0.25,
            0);
    return reply(player, response);
  }

  private InteractionResult reply(ServerPlayer player, String key) {
    player.displayClientMessage(
        Component.translatable(
            "bond.dragonous.feedback",
            Component.translatable("bond.dragonous." + key),
            trust(player.getUUID()),
            dragon.getPersonality().ridingTrust(),
            DragonReputation.get(player.server).score(player.getUUID())),
        true);
    return InteractionResult.CONSUME;
  }

  void save(CompoundTag tag) {
    if (players.isEmpty()) return;
    var list = new ListTag();
    players.forEach(
        (id, memory) -> {
          var entry = new CompoundTag();
          entry.putUUID("Player", id);
          entry.putInt("Trust", memory.trust());
          entry.putLong("NextCare", memory.nextCare());
          list.add(entry);
        });
    tag.put("Bonds", list);
  }

  void load(CompoundTag tag) {
    players.clear();
    for (Tag value : tag.getList("Bonds", Tag.TAG_COMPOUND)) {
      var entry = (CompoundTag) value;
      if (entry.hasUUID("Player"))
        players.put(
            entry.getUUID("Player"),
            new Memory(Mth.clamp(entry.getInt("Trust"), 0, 100), entry.getLong("NextCare")));
    }
  }
}
