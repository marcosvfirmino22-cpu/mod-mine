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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Comandos, vínculo com o dono e salvamento. */
public class BotMod implements ModInitializer {
    private static final Map<UUID, Bot> BOTS = new HashMap<>();
    private static final AttachmentType<CompoundTag> DADOS = AttachmentRegistry.create(
        Identifier.fromNamespaceAndPath("botmod", "ajudante"), b -> b.persistent(CompoundTag.CODEC).copyOnDeath());

    @Override public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var quantidade = Commands.argument("quantidade", IntegerArgument.integer(1, 4096))
                .executes(c -> madeira(c, Madeira.QUALQUER));
            for (Madeira tipo : Madeira.values()) quantidade.then(Commands.literal(tipo.nome).executes(c -> madeira(c, tipo)));
            for (String nome : new String[]{"abeto", "pinus", "manguezal", "tropical", "carvalho_claro", "acácia", "bétula", "carvalho_pálido"})
                quantidade.then(Commands.literal(nome).executes(c -> madeira(c, Madeira.ler(nome))));
            var oficina = Commands.literal("fabricar");
            for (var tipo : Oficina.Tipo.values()) {
                var ferramenta = Commands.literal(tipo.nome).executes(c -> fabricar(c, tipo, Oficina.Material.PEDRA));
                for (var material : Oficina.Material.values()) ferramenta.then(Commands.literal(material.nome)
                    .executes(c -> fabricar(c, tipo, material)));
                oficina.then(ferramenta);
            }
            dispatcher.register(Commands.literal("bot")
                .then(Commands.literal("chamar").executes(BotMod::chamar))
                .then(Commands.literal("remover").executes(BotMod::remover))
                .then(Commands.literal("seguir").executes(c -> acao(c, "seguir")))
                .then(Commands.literal("parar").executes(c -> acao(c, "parar")))
                .then(Commands.literal("cancelar").executes(c -> acao(c, "parar")))
                .then(Commands.literal("pausar").executes(c -> acao(c, "pausar")))
                .then(Commands.literal("continuar").executes(c -> acao(c, "continuar")))
                .then(Commands.literal("status").executes(c -> acao(c, "status")))
                .then(Commands.literal("inventario").executes(c -> acao(c, "inventario")))
                .then(Commands.literal("madeira").then(quantidade))
                .then(Commands.literal("machado").executes(c -> acao(c, "machado")))
                .then(Commands.literal("bau").executes(c -> acao(c, "bau"))
                    .then(Commands.literal("remover").executes(c -> acao(c, "desvincular"))))
                .then(oficina)
                .then(Commands.literal("chunk")
                    .then(Commands.literal("selecionar").executes(c -> selecionar(c, true))
                        .then(Commands.argument("x", IntegerArgument.integer(-1875000, 1874999))
                            .then(Commands.argument("z", IntegerArgument.integer(-1875000, 1874999))
                                .executes(c -> selecionar(c, false)))))
                    .then(Commands.literal("iniciar").executes(c -> escavar(c, true))
                        .then(Commands.argument("fundo", IntegerArgument.integer())
                            .executes(c -> escavar(c, false))))));
        });

        UseEntityCallback.EVENT.register((p, mundo, mao, entidade, hit) -> {
            if (!Bot.ehAjudante(entidade) || mao != InteractionHand.MAIN_HAND || p.isSpectator()) return InteractionResult.PASS;
            if (p instanceof ServerPlayer jogador) {
                var bot = BOTS.get(p.getUUID());
                if (bot != null && bot.corpo() == entidade) bot.abrir(jogador);
            }
            return InteractionResult.SUCCESS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> BOTS.entrySet().removeIf(entrada -> {
            Bot bot = entrada.getValue();
            var dono = server.getPlayerList().getPlayer(entrada.getKey());
            if (dono == null) return false;
            if (!bot.vivo()) {
                guardar(dono, bot);
                return true;
            }
            if (dono.isAlive() && !dono.isSpectator() && bot.corpo().level() == dono.level()) {
                bot.tick(dono, item -> dar(dono, item), s -> dono.sendSystemMessage(Component.literal(s)));
            } else bot.interromper();
            return false;
        }));

        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> {
            for (var p : server.getPlayerList().getPlayers()) {
                var bot = BOTS.get(p.getUUID());
                if (bot != null && bot.vivo()) p.setAttached(DADOS, bot.salvar());
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((conexao, server) -> sair(conexao.getPlayer()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            server.getPlayerList().getPlayers().forEach(BotMod::sair);
            BOTS.clear();
        });
    }

    private static void sair(ServerPlayer dono) {
        Bot bot = BOTS.remove(dono.getUUID());
        if (bot == null) return;
        guardar(dono, bot);
        if (bot.vivo()) bot.remover();
    }

    private static void guardar(ServerPlayer dono, Bot bot) {
        // Descarte de uma entidade viva não passa pela rotina de morte que solta a armadura.
        var motivo = bot.corpo().getRemovalReason();
        if (bot.vivo() || (bot.corpo().getHealth() > 0 && (motivo == Entity.RemovalReason.UNLOADED_TO_CHUNK
                || motivo == Entity.RemovalReason.UNLOADED_WITH_PLAYER || motivo == Entity.RemovalReason.DISCARDED))) {
            dono.setAttached(DADOS, bot.salvar());
        } else {
            dono.removeAttached(DADOS);
            bot.devolverTudo(item -> Block.popResource(bot.corpo().level(), bot.corpo().blockPosition(), item));
        }
    }

    private static void dar(ServerPlayer dono, ItemStack item) {
        ItemStack resto = item.copy();
        dono.getInventory().add(resto);
        if (!resto.isEmpty()) Block.popResource(dono.level(), dono.blockPosition(), resto);
    }

    static Bot atual(ServerPlayer p) { return BOTS.get(p.getUUID()); }

    private static Bot obter(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        var bot = atual(p);
        if (p.isSpectator() || !p.isAlive()) Bot.avisar(c, "Você precisa estar vivo e fora do modo espectador.");
        else if (bot == null || !bot.vivo() || bot.corpo().level() != p.level()) Bot.avisar(c, "Use /bot chamar nesta dimensão.");
        else return bot;
        return null;
    }

    private static int chamar(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        if (p.isSpectator() || !p.isAlive()) return Bot.avisar(c, "Saia do modo espectador ou renasça primeiro.");
        Bot antigo = BOTS.get(p.getUUID());
        if (antigo != null && !antigo.vivo()) { sair(p); antigo = null; }
        if (p.containerMenu instanceof MenuBot) p.closeContainer();
        Bot novo = Bot.criar(p);
        if (novo == null) return Bot.avisar(c, "Não consegui criar o bot aqui.");
        var salvo = antigo == null ? p.getAttached(DADOS) : antigo.salvar();
        if (salvo != null) novo.carregar(salvo);
        if (antigo != null) antigo.remover();
        BOTS.put(p.getUUID(), novo);
        p.setAttached(DADOS, novo.salvar());
        return Bot.avisar(c, novo.ocupado() ? "Bot chamado. Confira /bot status e use /bot continuar." : "Bot chamado. Vou te seguir.");
    }

    private static int remover(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var bot = obter(c);
        if (bot == null) return 0;
        var p = c.getSource().getPlayerOrException();
        if (p.containerMenu instanceof MenuBot) p.closeContainer();
        BOTS.remove(p.getUUID());
        p.removeAttached(DADOS);
        bot.devolverTudo(item -> dar(p, item));
        bot.remover();
        return Bot.avisar(c, "Bot removido. Devolvi os itens.");
    }

    private static int madeira(CommandContext<CommandSourceStack> c, Madeira tipo) throws CommandSyntaxException {
        var bot = obter(c);
        if (bot == null) return 0;
        if (bot.ocupado()) return Bot.avisar(c, "Já tenho uma tarefa. Use /bot status ou /bot cancelar.");
        bot.iniciar(new CortarMadeira(bot.bolsa, IntegerArgument.getInteger(c, "quantidade"), tipo));
        return Bot.avisar(c, bot.status());
    }

    private static int fabricar(CommandContext<CommandSourceStack> c, Oficina.Tipo tipo, Oficina.Material material)
            throws CommandSyntaxException {
        var bot = obter(c);
        if (bot == null) return 0;
        bot.interromper();
        return Bot.avisar(c, Oficina.fabricar(bot.bolsa, tipo, material)
            ? "Fabriquei " + tipo.nome + " de " + material.nome + "."
            : "Faltam materiais ou espaço. Confira a bancada, madeira, gravetos e " + material.nome + ".");
    }

    private static int selecionar(CommandContext<CommandSourceStack> c, boolean aqui) throws CommandSyntaxException {
        var bot = obter(c);
        if (bot == null) return 0;
        var p = c.getSource().getPlayerOrException();
        bot.selecao = null;
        var canto = Escavar.canto(aqui ? p.getBlockX() >> 4 : IntegerArgument.getInteger(c, "x"),
            aqui ? p.getBlockZ() >> 4 : IntegerArgument.getInteger(c, "z"));
        if (!valida(bot, canto)) return Bot.avisar(c, "Escolha uma chunk carregada, dentro da borda, sem o baú vinculado.");
        bot.selecao = canto;
        return Bot.avisar(c, Escavar.limites(canto) + ". ATENÇÃO! A escavação destrói construções. Saia da área."
            + " /bot chunk iniciar vai até Y " + p.level().getMinY() + ". Para limitar use /bot chunk iniciar <Y>.");
    }

    private static boolean valida(Bot bot, BlockPos canto) {
        return !bot.bauNaArea(canto) && bot.bolsa.podeQuebrar((ServerLevel)bot.corpo().level(), canto)
            && bot.bolsa.podeQuebrar((ServerLevel)bot.corpo().level(), canto.offset(15, 0, 15));
    }

    private static int escavar(CommandContext<CommandSourceStack> c, boolean tudo) throws CommandSyntaxException {
        var bot = obter(c);
        if (bot == null) return 0;
        if (bot.ocupado()) return Bot.avisar(c, "Já tenho uma tarefa. Use /bot status ou /bot cancelar.");
        var p = c.getSource().getPlayerOrException();
        var mundo = p.level();
        var canto = bot.selecao;
        if (canto == null || !valida(bot, canto)) return Bot.avisar(c, "Primeiro use /bot chunk selecionar numa área válida.");
        if (Escavar.contem(canto, p.blockPosition())) return Bot.avisar(c, "Saia da chunk selecionada antes de iniciar.");
        int y = tudo ? mundo.getMinY() : IntegerArgument.getInteger(c, "fundo");
        if (y < mundo.getMinY() || y > mundo.getMaxY()) return Bot.avisar(c, "Y fora da altura do mundo.");
        bot.selecao = null;
        bot.iniciar(new Escavar(bot.bolsa, canto, y));
        return Bot.avisar(c, bot.status());
    }

    private static int acao(CommandContext<CommandSourceStack> c, String nome) throws CommandSyntaxException {
        var bot = obter(c);
        if (bot == null) return 0;
        var p = c.getSource().getPlayerOrException();
        switch (nome) {
            case "inventario" -> {
                if (bot.abrir(p)) return 1;
                return Bot.avisar(c, "Chegue a até 8 blocos do bot.");
            }
            case "parar", "seguir" -> {
                bot.setSeguindo(nome.equals("seguir"));
                bot.selecao = null;
            }
            case "pausar" -> {
                if (!bot.ocupado()) return Bot.avisar(c, "Sem tarefa em andamento.");
                bot.pausar("Pausa manual.", s -> {});
            }
            case "continuar" -> {
                if (bot.depositoEmRisco()) return Bot.avisar(c, "Confira se as duas metades do baú estão fora da escavação ou use /bot bau remover.");
                if (!bot.continuar()) return Bot.avisar(c, "Nenhuma tarefa pausada nesta dimensão.");
            }
            case "desvincular" -> bot.marcarBau(null);
            case "bau" -> {
                var hit = p.pick(p.blockInteractionRange(), 1, false);
                if (!(hit instanceof BlockHitResult bloco) || hit.getType() != HitResult.Type.BLOCK
                        || Deposito.abrir(bot.bolsa, bloco.getBlockPos()) == null)
                    return Bot.avisar(c, "Olhe para um baú ou barril acessível e use /bot bau.");
                if (!bot.marcarBau(bloco.getBlockPos()))
                    return Bot.avisar(c, "Escolha um baú totalmente fora da chunk de escavação.");
            }
            case "machado" -> {
                var mao = p.getMainHandItem();
                if (!Bot.ehMachado(mao)) return Bot.avisar(c, "Segure um machado e use /bot machado.");
                var antigo = bot.receberMachado(mao);
                mao.setCount(0);
                if (!antigo.isEmpty()) dar(p, antigo);
                return Bot.avisar(c, "Obrigado pelo machado.");
            }
        }
        return Bot.avisar(c, bot.status());
    }
}
