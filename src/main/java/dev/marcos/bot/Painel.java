package dev.marcos.bot;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.net.Inet4Address;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Todo acesso a jogadores, inventário e mundo ocorre na thread do servidor. */
final class Painel {
    private RedeLocal rede;
    private UUID dono;
    private long geracao;
    private final AtomicInteger fila=new AtomicInteger();

    private int avisar(ServerPlayer p,String mensagem) {
        p.sendSystemMessage(Component.literal(mensagem));
        return 1;
    }

    int abrir(ServerPlayer p,int indice) {
        var server=p.level().getServer();
        var perfil=server.getSingleplayerProfile();
        if (server.isDedicatedServer() || perfil==null || !perfil.id().equals(p.getUUID()))
            return avisar(p,"Somente o dono do mundo local pode abrir o painel.");
        try {
            var redes=RedeLocal.redes();
            if (redes.isEmpty()) return avisar(p,"Nenhuma rede IPv4 privada encontrada. Confira o Wi-Fi ou cabo.");
            if (redes.size()>1 && indice==0 || indice>redes.size()) {
                for (int i=0;i<redes.size();i++) avisar(p,"/bot painel "+(i+1)+" • "+redes.get(i).getAddress().getHostAddress());
                return avisar(p,"Escolha o número do IP da rede do celular.");
            }
            var local=redes.get(Math.max(0,indice-1));
            parar();
            long sessao=geracao;
            UUID id=p.getUUID();
            rede=new RedeLocal((Inet4Address)local.getAddress(),local.getNetworkPrefixLength(),8787,acao -> {
                var resposta=new CompletableFuture<String>();
                if (fila.incrementAndGet()>3) {
                    fila.decrementAndGet();
                    return CompletableFuture.failedFuture(new IllegalStateException());
                }
                server.execute(() -> {
                    try {
                        if (resposta.isDone()) return;
                        var jogador=server.getPlayerList().getPlayer(id);
                        if (sessao!=geracao || jogador==null || rede==null || rede.expirou()) {
                            resposta.cancel(false);
                            return;
                        }
                        resposta.complete(responder(jogador,acao));
                    } catch (RuntimeException e) { resposta.completeExceptionally(e); }
                    finally { fila.decrementAndGet(); }
                });
                return resposta;
            });
            dono=id;
            avisar(p,"Painel • http://"+rede.host+"/ • Código de 3 minutos: "+rede.codigo);
            return avisar(p,"Use só em rede confiável. HTTP sem criptografia. Para encerrar, /bot painel fechar.");
        } catch (IOException | SecurityException e) {
            parar();
            return avisar(p,"Não consegui abrir o painel. Confira a rede e se a porta 8787 está livre.");
        }
    }

    int fechar(ServerPlayer p) {
        if (!p.getUUID().equals(dono)) return avisar(p,"Você não possui um painel aberto.");
        parar();
        return avisar(p,"Painel encerrado.");
    }
    void verificar() { if (rede!=null && rede.expirou()) parar(); }
    void desconectar(ServerPlayer p) { if (p.getUUID().equals(dono)) parar(); }
    void parar() {
        geracao++;
        if (rede!=null) rede.close();
        rede=null;
        dono=null;
    }

    private static String hora(long ticks) {
        long minutos=(ticks*60)/1000;
        long horas=(6+minutos/60)%24;
        long resto=minutos%60;
        return String.format(java.util.Locale.ROOT,"%02d:%02d",horas,resto);
    }

    static String responder(ServerPlayer p,String acao) {
        var dados=new JsonObject();
        var bot=BotMod.atual(p);
        String retorno="";
        if (!acao.equals("estado")) {
            // Confirmação do celular inclui a seleção mostrada na tela.
            var args=acao.split(" ",-1);
            if (args[0].equals("iniciar")) {
                if (args.length!=4 || bot==null || bot.selecao==null
                        || !args[1].equals(String.valueOf(bot.selecao.getX()>>4))
                        || !args[2].equals(String.valueOf(bot.selecao.getZ()>>4)))
                    retorno="Seleção alterada. Confira os limites antes de iniciar.";
                else retorno=BotMod.executar(p,"iniciar "+args[3]);
            } else retorno=BotMod.executar(p,acao);
            bot=BotMod.atual(p);
        }
        dados.addProperty("mensagem",retorno);
        dados.addProperty("cx",p.getBlockX()>>4);
        dados.addProperty("cz",p.getBlockZ()>>4);
        dados.addProperty("y",p.getBlockY());
        dados.addProperty("min",p.level().getMinY());
        dados.addProperty("max",p.level().getMaxY());
        dados.addProperty("hora",hora(p.level().getOverworldClockTime()%24000));
        var visuais=new JsonObject();
        for (var a:Aparencia.values()) visuais.addProperty(a.name(),a.nome);
        dados.add("visuais",visuais);
        var recursos=new JsonObject();
        for (var r:Pedido.Recurso.values()) recursos.addProperty(r.name(),r.nome);
        dados.add("recursos",recursos);
        var madeiras=new JsonObject();
        for (var m:Madeira.values()) madeiras.addProperty(m.name(),m==Madeira.QUALQUER ? "Mais próxima" : recursos.get(m.name()).getAsString());
        dados.add("madeiras",madeiras);
        var slots=new JsonArray();
        var linhas=new JsonArray();
        dados.add("slots",slots);
        dados.add("linhas",linhas);
        boolean ativo=bot!=null && bot.vivo();
        String status=ativo ? bot.status() : "Chame o ajudante para começar.";
        dados.addProperty("ativo",ativo);
        dados.addProperty("status",status);
        if (ativo) {
            var baus=new JsonArray();
            for (int i=0;i<bot.rede.total();i++) {
                var local=bot.rede.local(i);
                var destino=new JsonObject();
                destino.addProperty("pos",local.toShortString());
                // O navegador não representa todas as coordenadas empacotadas com precisão numérica.
                destino.addProperty("id",Long.toString(local.asLong()));
                baus.add(destino);
            }
            dados.add("baus",baus);
            dados.addProperty("limiteBaus",RedeBaus.LIMITE);
            dados.addProperty("bauAtual",bot.rede.numero());
            dados.addProperty("base",bot.rede.dimensao());
            dados.addProperty("raio",bot.bolsa.raio);
            dados.addProperty("blocosObra",Ponte.blocos(bot.bolsa));
            dados.addProperty("obras",bot.bolsa.construirAoSeguir);
            dados.addProperty("voo",bot.vooHabilitado());
            dados.addProperty("cavar",bot.bolsa.cavar);
            dados.addProperty("liquidos",bot.bolsa.conterLiquidos);
            dados.addProperty("blocosSecos",Ponte.blocos(bot.bolsa,false));
            dados.addProperty("visual",bot.aparencia().name());
            dados.addProperty("pos",bot.corpo().blockPosition().toShortString());
            dados.addProperty("ocupado",bot.ocupado());
            dados.addProperty("vida",Math.max(0,Math.round(bot.corpo().getHealth())));
            dados.addProperty("vidaMax",Math.max(1,Math.round(bot.corpo().getMaxHealth())));
            dados.addProperty("dimensao",bot.dimensao());
            if (p.level()==bot.corpo().level())
                dados.addProperty("distancia",Math.round(Math.sqrt(p.distanceToSqr(bot.corpo()))));
            dados.addProperty("pausado",bot.pausado());
            dados.addProperty("notificacao",status);
            if (bot.selecao!=null) {
                dados.addProperty("selecao",Escavar.limites(bot.selecao));
                dados.addProperty("x",bot.selecao.getX()>>4);
                dados.addProperty("z",bot.selecao.getZ()>>4);
            }
            for (int i=0;i<41;i++) {
                var s=bot.bolsa.getItem(i);
                var slot=new JsonObject();
                slot.addProperty("slot",i+1);
                slot.addProperty("qtd",s.getCount());
                slot.addProperty("nome",s.isEmpty()?"":s.getHoverName().getString());
                slot.addProperty("id",s.isEmpty()?"":BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
                if (s.isDamageableItem()) slot.addProperty("usos",s.getMaxDamage()-s.getDamageValue());
                slots.add(slot);
            }
            if (bot.pedido!=null) for (var l:bot.pedido.linhas) {
                var linha=new JsonObject();
                linha.addProperty("nome",l.recurso.nome);
                linha.addProperty("pedido",l.quantidade);
                linha.addProperty("coletado",l.coletado);
                linha.addProperty("falta",l.falta());
                linhas.add(linha);
            }
        }
        return dados.toString();
    }
}
