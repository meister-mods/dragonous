package io.github.meistermods.dragonous.reputation;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.meistermods.dragonous.Dragonous;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonous.MOD_ID)
public final class ReputationCommand {
  @SubscribeEvent
  public static void register(RegisterCommandsEvent event) {
    event
        .getDispatcher()
        .register(
            Commands.literal(Dragonous.MOD_ID)
                .then(
                    Commands.literal("reputation").executes(context -> show(context.getSource()))));
  }

  private static int show(CommandSourceStack source) throws CommandSyntaxException {
    var player = source.getPlayerOrException();
    int score = DragonReputation.get(source.getServer()).score(player.getUUID());
    source.sendSuccess(() -> Component.translatable("command.dragonous.reputation", score), false);
    return Command.SINGLE_SUCCESS;
  }

  private ReputationCommand() {}
}
