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

    private static final Painel painel = new Painel();

    @Override public void onInitialize() {
        Regioes.registrar();
        Celular.registrar();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            var quantidade = Commands.argument("quantidade", IntegerArgument.integer(1, 4096))
                .executes(c -> madeira(c, Madeira.QUALQUER));
            for (Madeira tipo : Madeira.values()) quantidade.then(Commands.literal(tipo.nome).executes(c -> madeira(c, tipo)));
            for (String nome : new String[]{"abeto", "pinus", "manguezal", "tropical", "carvalho_claro", "acácia", "bétula", "carvalho_pálido"})
                quantidade.then(Commands.literal(nome).executes(c -> madeira(c, Madeira.ler(nome))));
            var visual=Commands.literal("visual");
            for (Aparencia aparencia:Aparencia.values())
                visual.then(Commands.literal(aparencia.name()).executes(c->acao(c,"visual "+aparencia.name())));
            var oficina = Commands.literal("fabricar");
            for (var tipo : Oficina.Tipo.values()) {
                var ferramenta = Commands.literal(tipo.nome).executes(c -> fabricar(c, tipo, Oficina.Material.PEDRA));
                for (var material : Oficina.Material.values()) ferramenta.then(Commands.literal(material.nome)
                    .executes(c -> fabricar(c, tipo, material)));
                oficina.then(ferramenta);
            }
            dispatcher.register(Commands.literal("bot")
                .then(Commands.literal("celular").executes(c->Bot.avisar(c,Celular.entregar(c.getSource().getPlayerOrException()))))
                .then(Commands.literal("obras")
                    .then(Commands.literal("sim").executes(c->acao(c,"obras sim")))
                    .then(Commands.literal("nao").executes(c->acao(c,"obras nao"))))
                .then(Commands.literal("liquidos")
                    .then(Commands.literal("sim").executes(c->acao(c,"liquidos sim")))
                    .then(Commands.literal("nao").executes(c->acao(c,"liquidos nao"))))
                .then(Commands.literal("cavar")
                    .then(Commands.literal("sim").executes(c->acao(c,"cavar sim")))
                    .then(Commands.literal("nao").executes(c->acao(c,"cavar nao"))))
                .then(Commands.literal("voo")
                    .then(Commands.literal("sim").executes(c->acao(c,"voo sim")))
                    .then(Commands.literal("nao").executes(c->acao(c,"voo nao"))))
                .then(visual)
                .then(Commands.literal("raio").then(Commands.argument("blocos",IntegerArgument.integer(32,128))
                    .executes(c->acao(c,"raio "+IntegerArgument.getInteger(c,"blocos")))))
                .then(Commands.literal("painel").executes(c -> painel.abrir(c.getSource().getPlayerOrException(), 0))
                    .then(Commands.literal("fechar").executes(c -> painel.fechar(c.getSource().getPlayerOrException())))
                    .then(Commands.argument("rede", IntegerArgument.integer(1,32))
                        .executes(c -> painel.abrir(c.getSource().getPlayerOrException(), IntegerArgument.getInteger(c,"rede")))))
                .then(Commands.literal("chamar").executes(c -> acao(c, "chamar")))
                .then(Commands.literal("remover").executes(c -> acao(c, "remover")))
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
                    .then(Commands.literal("listar").executes(c -> acao(c,"baus")))
                    .then(Commands.literal("limpar").executes(c -> acao(c,"limpar_baus")))
                    .then(Commands.literal("remover").executes(c -> acao(c, "desvincular"))
                        .then(Commands.argument("numero",IntegerArgument.integer(1,RedeBaus.LIMITE))
                            .executes(c -> acao(c,"desvincular "+IntegerArgument.getInteger(c,"numero"))))))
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

        ServerTickEvents.END_SERVER_TICK.register(server -> painel.verificar());
        // Guarda a mochila a cada segundo. Se o jogo fechar com erro, a cópia salva fica quase em dia.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0) server.getPlayerList().getPlayers().forEach(BotMod::salvar);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> BOTS.entrySet().removeIf(entrada -> {
            Bot bot = entrada.getValue();
            var dono = server.getPlayerList().getPlayer(entrada.getKey());
            if (dono == null) { bot.bolsa.regioes.liberar(); return false; }
            if (!bot.vivo()) {
                guardar(dono, bot);
                return true;
            }
            if (dono.isAlive() && !dono.isSpectator() && bot.corpo().level() == dono.level()) {
                bot.tick(dono, item -> dar(dono, item), s -> dono.sendSystemMessage(Component.literal(s)));
            } else { bot.interromper(); bot.bolsa.regioes.liberar(); }
            return false;
        }));

        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> {
            server.getPlayerList().getPlayers().forEach(BotMod::salvar);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((conexao, server) -> {
            painel.desconectar(conexao.getPlayer());
            sair(conexao.getPlayer());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            painel.parar();
            server.getPlayerList().getPlayers().forEach(BotMod::sair);
            BOTS.clear();
            Regioes.encerrar();
        });
    }

    static void salvar(ServerPlayer p) {
        var bot = BOTS.get(p.getUUID());
        if (bot != null && bot.vivo()) p.setAttached(DADOS, bot.salvar());
    }

    static CompoundTag salvo(ServerPlayer p) { return p.getAttached(DADOS); }

    private static void sair(ServerPlayer dono) {
        Bot bot = BOTS.remove(dono.getUUID());
        if (bot == null) return;
        guardar(dono, bot);
        if (bot.vivo()) bot.remover();
    }

    private static void guardar(ServerPlayer dono, Bot bot) {
        bot.bolsa.regioes.liberar();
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

    private static int acao(CommandContext<CommandSourceStack> c, String nome) throws CommandSyntaxException {
        return Bot.avisar(c, executar(c.getSource().getPlayerOrException(),nome));
    }
    private static int madeira(CommandContext<CommandSourceStack> c, Madeira tipo) throws CommandSyntaxException {
        return acao(c,"madeira " + tipo.name() + " " + IntegerArgument.getInteger(c,"quantidade"));
    }
    private static int fabricar(CommandContext<CommandSourceStack> c, Oficina.Tipo tipo, Oficina.Material material)
            throws CommandSyntaxException {
        return acao(c,"fabricar " + tipo.name() + " " + material.name());
    }
    private static int selecionar(CommandContext<CommandSourceStack> c, boolean aqui) throws CommandSyntaxException {
        return acao(c,aqui ? "aqui" : "selecionar " + IntegerArgument.getInteger(c,"x") + " " + IntegerArgument.getInteger(c,"z"));
    }
    private static int escavar(CommandContext<CommandSourceStack> c, boolean tudo) throws CommandSyntaxException {
        return acao(c,tudo ? "iniciar" : "iniciar " + IntegerArgument.getInteger(c,"fundo"));
    }

    static int numero(String s,int min,int max) {
        int n=Integer.parseInt(s);
        if (n<min || n>max) throw new IllegalArgumentException();
        return n;
    }

    /** Vocabulário fechado compartilhado com o chat. Não há acesso ao dispatcher de comandos. */
    static String executar(ServerPlayer p, String texto) {
        if (p.isSpectator() || !p.isAlive()) return "Você precisa estar vivo e fora do modo espectador.";
        if (texto.equals("chamar")) return chamar(p);
        var bot = atual(p);
        if (bot==null || !bot.vivo() || bot.corpo().level()!=p.level()) return "Chame o bot nesta dimensão.";
        var a=texto.split(" ",-1);
        try {
            if (a.length==1) return switch (texto) {
                case "remover" -> remover(bot,p);
                case "baus" -> bot.rede.lista();
                case "limpar_baus" -> {
                    bot.marcarBau(null);
                    yield "Rede removida. Entrega ao dono.";
                }
                case "seguir","parar","inventario","status","pausar","continuar","desvincular","bau","machado" -> acao(bot,p,texto);
                case "aqui" -> selecionar(bot,p,p.getBlockX()>>4,p.getBlockZ()>>4);
                case "iniciar" -> escavar(bot,p,p.level().getMinY());
                default -> "Ação desconhecida.";
            };
            if (a.length==2) return switch (a[0]) {
                case "iniciar" -> escavar(bot,p,Integer.parseInt(a[1]));
                case "desvincular" -> bot.removerBau(numero(a[1],1,RedeBaus.LIMITE),null);
                case "obras" -> {
                    if (!a[1].equals("sim") && !a[1].equals("nao")) yield "Escolha sim ou nao.";
                    bot.obrasAoSeguir(a[1].equals("sim"));
                    yield bot.bolsa.construirAoSeguir ? "Construção ao seguir ativada." : "Construção ao seguir desativada.";
                }
                case "liquidos" -> {
                    if (!a[1].equals("sim") && !a[1].equals("nao")) yield "Escolha sim ou nao.";
                    bot.bolsa.conterLiquidos=a[1].equals("sim");
                    yield bot.bolsa.conterLiquidos ? "Contenção de água e lava ativada." : "Contenção desligada. Vou evitar os líquidos.";
                }
                case "cavar" -> {
                    if (!a[1].equals("sim") && !a[1].equals("nao")) yield "Escolha sim ou nao.";
                    bot.bolsa.cavar=a[1].equals("sim");
                    yield bot.bolsa.cavar ? "Abrir caminho ativado." : "Abrir caminho desativado.";
                }
                case "voo" -> {
                    if (!a[1].equals("sim") && !a[1].equals("nao")) yield "Escolha sim ou nao.";
                    bot.vooHabilitado(a[1].equals("sim"));
                    yield bot.vooHabilitado() ? "Transformação e voo automáticos ativados."
                        : "Transformação e voo automáticos desativados.";
                }
                case "raio" -> {
                    int raio=Integer.parseInt(a[1]);
                    if (!Busca.RAIOS.contains(raio)) yield "Escolha 32, 64, 96 ou 128 blocos.";
                    if (bot.ocupado()) yield "Altere o alcance depois de encerrar a tarefa atual.";
                    bot.bolsa.raio=raio;
                    yield "Alcance de coleta • "+raio+" blocos.";
                }
                case "visual" -> {
                    bot.aparencia(Aparencia.valueOf(a[1]));
                    yield "Aparência • " + bot.aparencia().nome;
                }
                case "lista" -> {
                    if (bot.ocupado()) yield "Já tenho uma tarefa. Conclua ou cancele antes de enviar uma lista.";
                    try { bot.iniciar(Pedido.ler(bot.bolsa,a[1])); }
                    catch (NumberFormatException e) { yield "Quantidade inválida."; }
                    catch (IllegalArgumentException e) { yield e.getMessage(); }
                    yield bot.status();
                }
                default -> "Ação desconhecida.";
            };
            if (a.length==3) return switch (a[0]) {
                // O celular confirma também a posição para não excluir outra linha após uma alteração.
                case "desvincular" -> bot.removerBau(numero(a[1],1,RedeBaus.LIMITE),Long.parseLong(a[2]));
                case "madeira" -> madeira(bot,Madeira.valueOf(a[1]),numero(a[2],1,4096));
                case "fabricar" -> fabricar(bot,Oficina.Tipo.valueOf(a[1]),Oficina.Material.valueOf(a[2]));
                case "selecionar" -> selecionar(bot,p,numero(a[1],-1875000,1874999),numero(a[2],-1875000,1874999));
                default -> "Ação desconhecida.";
            };
        } catch (IllegalArgumentException e) { return "Opção ou quantidade inválida."; }
        return "Ação desconhecida.";
    }

    private static String chamar(ServerPlayer p) {
        if (p.isSpectator() || !p.isAlive()) return "Saia do modo espectador ou renasça primeiro.";
        Bot antigo = BOTS.get(p.getUUID());
        if (antigo != null && !antigo.vivo()) { sair(p); antigo = null; }
        if (p.containerMenu instanceof MenuBot) p.closeContainer();
        Bot novo = Bot.criar(p);
        if (novo == null) return "Não consegui criar o bot aqui.";
        var salvo = antigo == null ? p.getAttached(DADOS) : antigo.salvar();
        if (salvo != null) novo.carregar(salvo);
        if (antigo != null) antigo.remover();
        BOTS.put(p.getUUID(), novo);
        novo.aoFecharMochila(() -> salvar(p));
        p.setAttached(DADOS, novo.salvar());
        return novo.ocupado() ? "Bot chamado. Confira /bot status e use /bot continuar." : "Bot chamado. Vou te seguir.";
    }

    private static String remover(Bot bot, ServerPlayer p) {
        if (p.containerMenu instanceof MenuBot) p.closeContainer();
        BOTS.remove(p.getUUID());
        p.removeAttached(DADOS);
        bot.devolverTudo(item -> dar(p, item));
        bot.remover();
        return "Bot removido. Devolvi os itens.";
    }

    private static String madeira(Bot bot, Madeira tipo, int quantidade) {
        if (bot.ocupado()) return "Já tenho uma tarefa. Use /bot status ou /bot cancelar.";
        bot.iniciar(new CortarMadeira(bot.bolsa, quantidade, tipo));
        return bot.status();
    }

    private static String fabricar(Bot bot, Oficina.Tipo tipo, Oficina.Material material) {
        bot.interromper();
        return Oficina.fabricar(bot.bolsa, tipo, material)
            ? "Fabriquei " + tipo.nome + " de " + material.nome + "."
            : "Faltam materiais ou espaço. Confira a bancada, madeira, gravetos e " + material.nome + ".";
    }

    private static String selecionar(Bot bot, ServerPlayer p, int x, int z) {
        bot.selecao = null;
        var canto = Escavar.canto(x,z);
        if (!valida(bot, canto)) return "Escolha uma chunk carregada, dentro da borda, sem depósitos vinculados.";
        bot.selecao = canto;
        return Escavar.limites(canto) + ". ATENÇÃO! A escavação destrói construções. Cuidado com os buracos."
            + " /bot chunk iniciar vai até Y " + p.level().getMinY() + ". Para limitar use /bot chunk iniciar <Y>.";
    }

    private static boolean valida(Bot bot, BlockPos canto) {
        return !bot.bauNaArea(canto) && bot.bolsa.podeQuebrar((ServerLevel)bot.corpo().level(), canto)
            && bot.bolsa.podeQuebrar((ServerLevel)bot.corpo().level(), canto.offset(15, 0, 15));
    }

    private static String escavar(Bot bot, ServerPlayer p, int y) {
        if (bot.ocupado()) return "Já tenho uma tarefa. Use /bot status ou /bot cancelar.";
        var mundo = p.level();
        var canto = bot.selecao;
        if (canto == null || !valida(bot, canto)) return "Primeiro use /bot chunk selecionar numa área válida.";
        if (y < mundo.getMinY() || y > mundo.getMaxY()) return "Y fora da altura do mundo.";
        bot.selecao = null;
        bot.iniciar(new Escavar(bot.bolsa, canto, y));
        return bot.status();
    }

    private static String acao(Bot bot,ServerPlayer p,String nome) {
        switch (nome) {
            case "inventario" -> {
                if (p.containerMenu != p.inventoryMenu) return "Feche o menu aberto no jogo.";
                if (bot.abrir(p)) return "Mochila aberta no Minecraft.";
                return "Chegue a até 8 blocos do bot.";
            }
            case "parar", "seguir" -> {
                bot.setSeguindo(nome.equals("seguir"));
                bot.selecao = null;
            }
            case "pausar" -> {
                if (bot.pausado()) return bot.status();
                if (!bot.podePausar()) return "Sem tarefa em andamento.";
                bot.pausar("Pausa manual.", s -> {});
            }
            case "continuar" -> {
                if (bot.depositoEmRisco()) return "Há um depósito na área de escavação. Confira as duas metades e use /bot bau listar.";
                if (!bot.continuar()) return "Nenhuma tarefa pausada nesta dimensão.";
            }
            case "desvincular" -> {
                if (bot.rede.total()>1) return "Use /bot bau listar e /bot bau remover <número> ou /bot bau limpar.";
                if (bot.rede.total()==0) return "Sem depósitos. Entrega ao dono.";
                return bot.removerBau(1,null);
            }
            case "bau" -> {
                var hit = p.pick(p.blockInteractionRange(), 1, false);
                if (!(hit instanceof BlockHitResult bloco) || hit.getType() != HitResult.Type.BLOCK
                        || Deposito.abrir(bot.bolsa, bloco.getBlockPos()) == null)
                    return "Olhe para um baú ou barril acessível e use /bot bau.";
                String erro=bot.adicionarBau(bloco.getBlockPos());
                if (erro!=null) return erro;
                return "Depósito "+bot.rede.total()+"/"+RedeBaus.LIMITE+" adicionado • "+bloco.getBlockPos().toShortString();
            }
            case "machado" -> {
                var mao = p.getMainHandItem().is(Celular.ITEM) ? p.getOffhandItem() : p.getMainHandItem();
                if (!Bot.ehMachado(mao)) return "Segure o machado na mão livre ou use /bot machado com ele na mão principal.";
                var antigo = bot.receberMachado(mao);
                mao.setCount(0);
                if (!antigo.isEmpty()) dar(p, antigo);
                return "Obrigado pelo machado.";
            }
        }
        return bot.status();
    }
}
