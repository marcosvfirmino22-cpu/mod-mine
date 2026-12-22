package dev.marcos.bot;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Registra os comandos /bot e atualiza os bots a cada tick do jogo. */
public class BotMod implements ModInitializer {
    // Um bot por jogador.
    private static final Map<UUID, Bot> BOTS = new HashMap<>();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            dispatcher.register(Commands.literal("bot")
                .then(Commands.literal("chamar").executes(BotMod::chamar))
                .then(Commands.literal("seguir").executes(c -> mudar(c, true)))
                .then(Commands.literal("parar").executes(c -> mudar(c, false)))
                .then(Commands.literal("remover").executes(BotMod::remover))));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            BOTS.values().removeIf(bot -> !bot.vivo());
            BOTS.forEach((id, bot) -> {
                ServerPlayer dono = server.getPlayerList().getPlayer(id);
                if (dono != null) bot.tick(dono);
            });
        });

        // Remove os bots antes de o mundo ser salvo, para não sobrar um Invocador solto.
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            BOTS.values().forEach(Bot::remover);
            BOTS.clear();
        });
    }

    private static int chamar(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        Bot antigo = BOTS.remove(player.getUUID());
        if (antigo != null) antigo.remover();
        Bot novo = Bot.criar(player);
        if (novo == null) return Bot.avisar(c, "Não consegui criar o bot aqui.");
        BOTS.put(player.getUUID(), novo);
        return Bot.avisar(c, "Bot chamado. Ele vai te seguir.");
    }

    private static int mudar(CommandContext<CommandSourceStack> c, boolean seguir) throws CommandSyntaxException {
        Bot bot = BOTS.get(c.getSource().getPlayerOrException().getUUID());
        if (bot == null) return Bot.avisar(c, "Você não tem um bot. Use /bot chamar.");
        bot.setSeguindo(seguir);
        return Bot.avisar(c, seguir ? "Seguindo você." : "Parado.");
    }

    private static int remover(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Bot bot = BOTS.remove(c.getSource().getPlayerOrException().getUUID());
        if (bot != null) bot.remover();
        return Bot.avisar(c, "Bot removido.");
    }
}
