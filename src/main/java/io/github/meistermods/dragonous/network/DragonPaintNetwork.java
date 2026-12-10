package io.github.meistermods.dragonous.network;

import io.github.meistermods.dragonous.Dragonous;
import io.github.meistermods.dragonous.client.DragonPaintScreen;
import io.github.meistermods.dragonous.entity.DragonAnimal;
import io.github.meistermods.dragonous.entity.DragonAppearance;
import io.github.meistermods.dragonous.entity.DragonPalette;
import io.github.meistermods.dragonous.entity.DragonPart;
import io.github.meistermods.dragonous.entity.DragonPattern;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class DragonPaintNetwork {
  private static final String VERSION = "2";
  private static final SimpleChannel CHANNEL =
      NetworkRegistry.newSimpleChannel(
          ResourceLocation.fromNamespaceAndPath(Dragonous.MOD_ID, "paint"),
          () -> VERSION,
          VERSION::equals,
          VERSION::equals);
  // Opening requires a normal interaction. Let the same animal wander while its preview is open.
  private static final Map<ServerPlayer, UUID> OPEN_ANIMALS = new WeakHashMap<>();
  private static final double EDIT_DISTANCE_SQUARED = 32.0 * 32.0;

  public static void register() {
    CHANNEL
        .messageBuilder(Open.class, 0, NetworkDirection.PLAY_TO_CLIENT)
        .encoder((msg, buffer) -> buffer.writeVarInt(msg.entityId))
        .decoder(buffer -> new Open(buffer.readVarInt()))
        .consumerMainThread((msg, context) -> Client.open(msg.entityId))
        .add();
    CHANNEL
        .messageBuilder(Edit.class, 1, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Edit::encode)
        .decoder(Edit::decode)
        .consumerMainThread(Edit::handle)
        .add();
  }

  public static void open(ServerPlayer player, DragonAnimal animal) {
    OPEN_ANIMALS.put(player, animal.getUUID());
    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Open(animal.getId()));
  }

  public static void apply(int entityId, DragonAppearance before, DragonAppearance after) {
    var colors = new EnumMap<DragonPart, DragonPalette>(DragonPart.class);
    for (var part : DragonPart.values()) {
      if (before.palette(part) != after.palette(part)) colors.put(part, after.palette(part));
    }
    var pattern = before.pattern() == after.pattern() ? null : after.pattern();
    if (!colors.isEmpty() || pattern != null)
      CHANNEL.sendToServer(new Edit(entityId, colors, pattern));
  }

  private record Open(int entityId) {}

  private static final class Client {
    static void open(int entityId) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null
          && minecraft.level.getEntity(entityId) instanceof DragonAnimal animal) {
        minecraft.setScreen(new DragonPaintScreen(animal));
      }
    }
  }

  private record Edit(
      int entityId, EnumMap<DragonPart, DragonPalette> colors, @Nullable DragonPattern pattern) {
    void encode(FriendlyByteBuf buffer) {
      buffer.writeVarInt(entityId);
      for (var part : DragonPart.values()) {
        buffer.writeNullable(colors.get(part), FriendlyByteBuf::writeEnum);
      }
      buffer.writeNullable(pattern, FriendlyByteBuf::writeEnum);
    }

    static Edit decode(FriendlyByteBuf buffer) {
      int id = buffer.readVarInt();
      var colors = new EnumMap<DragonPart, DragonPalette>(DragonPart.class);
      for (var part : DragonPart.values()) {
        var palette = buffer.readNullable(b -> b.readEnum(DragonPalette.class));
        if (palette != null) colors.put(part, palette);
      }
      return new Edit(id, colors, buffer.readNullable(b -> b.readEnum(DragonPattern.class)));
    }

    void handle(Supplier<NetworkEvent.Context> context) {
      var player = context.get().getSender();
      if (player == null || player.isSpectator() || !player.isAlive()) return;
      UUID openedAnimal = OPEN_ANIMALS.remove(player);
      if (!(player.serverLevel().getEntity(entityId) instanceof DragonAnimal animal)
          || !animal.isAlive()
          || !animal.getUUID().equals(openedAnimal)
          || player.distanceToSqr(animal) > EDIT_DISTANCE_SQUARED) {
        player.displayClientMessage(Component.translatable("message.dragonous.out_of_reach"), true);
        return;
      }
      var appearance = animal.getAppearance();
      for (var entry : colors.entrySet()) {
        appearance = appearance.withPalette(entry.getKey(), entry.getValue());
      }
      if (pattern != null) appearance = appearance.withPattern(pattern);
      if (!appearance.equals(animal.getAppearance())) {
        animal.setAppearance(appearance);
        animal.playSound(SoundEvents.DYE_USE, 1.0F, 1.0F);
      }
    }
  }

  private DragonPaintNetwork() {}
}
