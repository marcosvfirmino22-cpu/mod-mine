package dev.marcos.bot;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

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
                .then(Commands.literal("madeira")
                    .then(Commands.argument("quantidade", IntegerArgument.integer(1, 64))
                        .executes(BotMod::madeira)))
                .then(Commands.literal("machado").executes(BotMod::machado))
                .then(Commands.literal("remover").executes(BotMod::remover))));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            BOTS.entrySet().removeIf(entrada -> {
                Bot bot = entrada.getValue();
                ServerPlayer dono = server.getPlayerList().getPlayer(entrada.getKey());
                if (!bot.vivo()) {
                    // O que ele carregava cai onde ele estava.
                    bot.devolverTudo(item -> Block.popResource(bot.corpo().level(), bot.corpo().blockPosition(), item));
                    return true;
                }
                if (dono != null && dono.isAlive()) { // dono morto perderia os itens
                    bot.tick(dono, item -> dar(dono, item),
                        texto -> dono.sendSystemMessage(Component.literal(texto)));
                }
                return false;
            });
        });

        // Antes de o jogador sair ou o mundo fechar, devolve os itens e remove o bot.
        ServerPlayConnectionEvents.DISCONNECT.register((conexao, server) -> dispensar(conexao.getPlayer()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            server.getPlayerList().getPlayers().forEach(BotMod::dispensar);
            BOTS.values().forEach(Bot::remover);
            BOTS.clear();
        });
    }

    private static void dar(ServerPlayer dono, ItemStack item) {
        ItemStack resto = item.copy();
        dono.getInventory().add(resto);
        if (!resto.isEmpty()) Block.popResource(dono.level(), dono.blockPosition(), resto);
    }

    private static void dispensar(ServerPlayer dono) {
        Bot bot = BOTS.remove(dono.getUUID());
        if (bot == null) return;
        bot.devolverTudo(item -> dar(dono, item));
        bot.remover();
    }

    private static int madeira(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Bot bot = BOTS.get(c.getSource().getPlayerOrException().getUUID());
        if (bot == null) return Bot.avisar(c, "Você não tem um bot. Use /bot chamar.");
        bot.pegarMadeira(IntegerArgument.getInteger(c, "quantidade"));
        return Bot.avisar(c, "Vou procurar madeira.");
    }

    private static int machado(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer dono = c.getSource().getPlayerOrException();
        Bot bot = BOTS.get(dono.getUUID());
        if (bot == null) return Bot.avisar(c, "Você não tem um bot. Use /bot chamar.");
        ItemStack naMao = dono.getMainHandItem();
        if (!Bot.ehMachado(naMao)) return Bot.avisar(c, "Segure um machado e use /bot machado.");
        ItemStack antigo = bot.receberMachado(naMao);
        naMao.setCount(0);
        if (!antigo.isEmpty()) dar(dono, antigo);
        return Bot.avisar(c, "Obrigado pelo machado.");
    }

    private static int chamar(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        dispensar(player);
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
        dispensar(c.getSource().getPlayerOrException());
        return Bot.avisar(c, "Bot removido.");
    }
}
