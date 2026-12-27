package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public class PainelTest {
    @GameTest
    public void obrasEPausaNoCelular(GameTestHelper t) {
        var p=(ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        var inicial=com.google.gson.JsonParser.parseString(Painel.responder(p,"chamar")).getAsJsonObject();
        var bot=BotMod.atual(p);
        t.assertTrue(inicial.get("obras").getAsBoolean() && bot.dimensao().equals(inicial.get("dimensao").getAsString()),
            "Obras ou dimensão incorretas no celular");
        var pausa=com.google.gson.JsonParser.parseString(Painel.responder(p,"pausar")).getAsJsonObject();
        t.assertTrue(pausa.get("pausado").getAsBoolean() && bot.pausado(),"Seguir não pausou");
        Painel.responder(p,"continuar");
        t.assertTrue(!bot.pausado(),"Não retomou");
        bot.pausar("Sem apoio.",s->{});
        Painel.responder(p,"pausar");
        t.assertTrue(bot.status().contains("Sem apoio."),"Perdeu o motivo da pausa");
        Painel.responder(p,"obras nao");
        Painel.responder(p,"liquidos nao");
        var retorno=com.google.gson.JsonParser.parseString(Painel.responder(p,"chamar")).getAsJsonObject();
        t.assertTrue(!retorno.get("liquidos").getAsBoolean() && retorno.get("cavar").getAsBoolean(),
            "Não preservou contenção independente de abrir caminho");
        t.assertTrue(!retorno.get("obras").getAsBoolean(),"Chamar reativou as obras");
        Painel.responder(p,"remover");
        t.succeed();
    }

    @GameTest
    public void iniciarDentroDaChunk(GameTestHelper t) {
        var p=(ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        var pos=t.absolutePos(new BlockPos(2,1,2));
        p.snapTo(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5,0,0);
        BotMod.executar(p,"chamar");
        var bot=BotMod.atual(p);
        int x=pos.getX()>>4, z=pos.getZ()>>4, y=pos.getY()-1;
        try {
            Painel.responder(p,"aqui");
            t.assertTrue(bot.selecao!=null && Escavar.contem(bot.selecao,pos) && !bot.ocupado(),
                "Selecionar onde estou deve aguardar confirmação");
            Painel.responder(p,"iniciar "+(x+1)+" "+z+" "+y);
            t.assertTrue(!bot.ocupado(),"Aceitou a confirmação de outra chunk");
            Painel.responder(p,"iniciar "+x+" "+z+" "+y);
            t.assertTrue(bot.ocupado() && bot.selecao==null && bot.status().contains(" até "+y+" •"),
                "O celular não iniciou na própria chunk com o Y solicitado");
            BotMod.executar(p,"parar");
            BotMod.executar(p,"selecionar "+x+" "+z);
            BotMod.executar(p,"iniciar "+(p.level().getMinY()-1));
            t.assertTrue(!bot.ocupado() && bot.selecao!=null,"Aceitou profundidade inválida");
            BotMod.executar(p,"iniciar");
            t.assertTrue(bot.ocupado() && bot.selecao==null && bot.status().contains(" até "+p.level().getMinY()+" •"),
                "O comando sem Y não iniciou de dentro da chunk");
        } finally {
            BotMod.executar(p,"remover");
        }
        t.succeed();
    }

    @GameTest
    public void pisoEntreDoisBlocos(GameTestHelper t) {
        var p=(ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        var piso=t.absolutePos(new BlockPos(2,0,2));
        p.snapTo(piso.getX()+0.95,piso.getY()+1,piso.getZ()+0.5,0,0);
        t.assertTrue(Caminho.apoia(p,piso) && Caminho.apoia(p,piso.east())
            && !Caminho.apoia(p,piso.west()),"Proteja os dois blocos sob os pés na divisa");
        p.snapTo(piso.getX()+1.5,piso.getY()+1,piso.getZ()+0.5,0,0);
        t.assertTrue(!Caminho.apoia(p,piso) && Caminho.apoia(p,piso.east()),
            "Mover um bloco deve liberar o piso anterior");
        t.succeed();
    }

    @GameTest
    public void painelDoDono(GameTestHelper t) {
        var p=(ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        // O jogador simulado não recebe um ouvinte de rede por padrão.
        // O menu precisa dele para enfileirar o pacote de abertura da tela.
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(t.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),p,
            net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false));
        var pos=t.absolutePos(new BlockPos(2,1,2));
        p.snapTo(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5,0,0);
        Painel.responder(p,"chamar");
        var a=BotMod.atual(p);
        var corpo=a.corpo();
        a.bolsa.setItem(4,new ItemStack(Items.BREAD,6));
        var estado=com.google.gson.JsonParser.parseString(Painel.responder(p,"estado")).getAsJsonObject();
        var slots=estado.getAsJsonArray("slots");
        t.assertTrue(slots.size()==41 && slots.get(4).getAsJsonObject().get("qtd").getAsInt()==6,"Mochila não sincronizada");
        t.assertTrue(estado.has("hora") && estado.has("dimensao") && estado.has("vida")
            && estado.has("distancia") && estado.has("notificacao"),"Estado visual do celular não sincronizado");
        Painel.responder(p,"inventario");
        t.assertTrue(p.containerMenu instanceof MenuBot,"Não abriu a tela no jogo");
        p.closeContainer();
        Painel.responder(p,"aqui");
        t.assertTrue(a.selecao!=null && !a.ocupado(),"Selecionar iniciou escavação");
        Painel.responder(p,"iniciar "+((pos.getX()>>4)+1)+" "+(pos.getZ()>>4)+" 3");
        t.assertTrue(!a.ocupado(),"Confirmação indevida");
        Painel.responder(p,"lista TERRA:4,FERRO:6");
        for (var tipo:Aparencia.values()) {
            Painel.responder(p,"visual "+tipo.name());
            t.assertTrue(corpo==a.corpo() && a.ocupado() && !corpo.isNoGravity()
                && Aparencia.ler(corpo)==tipo, "Mudou o corpo ou a tarefa ao trocar aparência");
        }
        Painel.responder(p,"visual ZOMBIE");
        Painel.responder(p,"kill @e");
        Painel.responder(p,"chamar");
        var b=BotMod.atual(p);
        t.assertTrue(b.aparencia()==Aparencia.PAPAGAIO && b.bolsa.getItem(4).getCount()==6
            && b.pedido.linhas.size()==2 && b.ocupado(),"Falha ao restaurar aparência, pedido ou comida");
        Painel.responder(p,"parar");
        for (String pedido:new String[]{"FERRO:0","FERRO:1,FERRO:5","TNT:1",
                "FERRO:1,OURO:2,TERRA:4,CARVAO:5,COBRE:6,ACACIA:1,ESCURO:2,SELVA:4,AREIA:3,ARGILA:5,CASCALHO:2"})
            t.assertTrue(!Painel.responder(p,"lista "+pedido).isEmpty() && !b.ocupado(),"Aceitou lista inválida");
        Painel.responder(p,"lista FERRO:1,OURO:2,TERRA:4,CARVAO:5,COBRE:6,ACACIA:1,ESCURO:2,SELVA:4,AREIA:3,ARGILA:5");
        t.assertTrue(b.pedido.linhas.size()==10 && b.ocupado(),"Recusou dez linhas distintas");
        Painel.responder(p,"remover");
        t.succeed();
    }

    @GameTest(maxTicks=200)
    public void pedidoEBauCheio(GameTestHelper t) {
        for(int x=0;x<8;x++) for(int z=0;z<8;z++) t.setBlock(x,0,z,Blocks.STONE);
        t.setBlock(4,1,3,Blocks.DIRT);
        t.setBlock(3,1,4,Blocks.GRANITE);
        t.setBlock(1,1,3,Blocks.BARREL);
        var mob=t.spawn(EntityTypes.EVOKER,2,1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(6,new ItemStack(Items.DIRT,4));
        var bau=t.absolutePos(new BlockPos(1,1,3));
        b.marcarBau(bau);
        var caixa=Deposito.abrir(b.bolsa,bau);
        for (int i=0;i<caixa.getContainerSize();i++) caixa.setItem(i,new ItemStack(Items.GLASS,64));
        b.iniciar(Pedido.ler(b.bolsa,"TERRA:1,GRANITO:1"));
        var dono=t.spawn(EntityTypes.ARMOR_STAND,7,1,7);
        boolean[] cheio={false};
        t.onEachTick(()->{
            b.tick(dono,s->t.assertTrue(false,"Entrega incorreta"),s->{});
            if (b.status().contains("Baú cheio")) {
                t.assertTrue(b.bolsa.temCarga(),"Sumiu a carga");
                cheio[0]=true;
                caixa.clearContent();
                b.continuar();
            }
            if (!b.ocupado()) {
                t.assertTrue(cheio[0] && caixa.countItem(Items.DIRT)==1 && caixa.countItem(Items.GRANITE)==1
                    && b.bolsa.copia().countItem(Items.DIRT)==4 && b.pedido.linhas.stream().allMatch(l->l.falta()==0),
                    "Erro no pedido, depósito ou contagem");
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=120)
    public void semSaidaNaoQuebra(GameTestHelper t) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,2,1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var canto=Escavar.canto(mob.getBlockX()>>4,mob.getBlockZ()>>4);
        var piso=canto.offset(7,n.getMaxY()-45,7);
        n.setBlockAndUpdate(piso,Blocks.DIRT.defaultBlockState());
        n.setBlockAndUpdate(piso.east(),Blocks.DIRT.defaultBlockState());
        mob.snapTo(piso.getX()+0.5,piso.getY()+1,piso.getZ()+0.5,0,0);
        var tarefa=new Escavar(b.bolsa,canto,piso.getY());
        t.onEachTick(()->{
            if(t.getTick()<10) return;
            if (tarefa.tick()==Trabalho.Estado.PAUSADO) {
                t.assertTrue(tarefa.bloqueio().contains("caminho seguro") && !mob.isNoGravity()
                    && n.getBlockState(piso.east()).is(Blocks.DIRT) && !b.bolsa.temCarga(), "Escavou sem retorno ou pausou por outro motivo: "+tarefa.bloqueio());
                n.removeBlock(piso,false);
                n.removeBlock(piso.east(),false);
                mob.discard();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=180)
    public void faltaFerramentaERestauraPedido(GameTestHelper t) {
        for(int x=0;x<8;x++) for(int z=0;z<8;z++) t.setBlock(x,0,z,Blocks.STONE);
        t.setBlock(3,1,2,Blocks.DIRT);
        t.setBlock(4,1,3,Blocks.IRON_ORE);
        var mob=t.spawn(EntityTypes.EVOKER,2,1,3);
        Bot.prepararCorpo(mob);
        Bot[] bot={new Bot(mob)};
        bot[0].bolsa.setItem(6,new ItemStack(Items.BREAD,7));
        bot[0].iniciar(Pedido.ler(bot[0].bolsa,"TERRA:1,FERRO:1"));
        var dono=t.spawn(EntityTypes.ARMOR_STAND,1,1,4);
        boolean[] restaurou={false};
        var caixa=new net.minecraft.world.SimpleContainer(3);
        t.onEachTick(()->{
            var b=bot[0];
            b.tick(dono,caixa::addItem,s->{});
            if (!restaurou[0] && b.status().contains("Falta ferramenta")) {
                var dados=b.salvar();
                b.remover();
                var novo=t.spawn(EntityTypes.EVOKER,2,1,3);
                Bot.prepararCorpo(novo);
                var copia=bot[0]=new Bot(novo);
                copia.carregar(dados);
                t.assertTrue(copia.pedido.linhas.get(0).coletado==1 && copia.pedido.linhas.get(1).coletado==0,
                    "Contabilizou ferro sem quebrar ou perdeu a terra");
                t.assertBlockPresent(Blocks.IRON_ORE,new BlockPos(4,1,3));
                copia.bolsa.setItem(2,new ItemStack(Items.IRON_PICKAXE));
                t.assertTrue(copia.continuar(),"Não retomou a fila salva");
                restaurou[0]=true;
            }
            if (!bot[0].ocupado()) {
                t.assertTrue(restaurou[0] && caixa.countItem(Items.RAW_IRON)==1 && caixa.countItem(Items.DIRT)==1
                    && bot[0].bolsa.getItem(6).getCount()==7,"Perdeu a coleta ou consumiu provisões");
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=10500)
    public void escadaRealComRetorno(GameTestHelper t) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,2,1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var canto=Escavar.canto(mob.getBlockX()>>4,mob.getBlockZ()>>4);
        var topo=canto.offset(0,n.getMaxY()-12,0);
        var borda=topo.west();
        for(int i=0;i<35;i++) b.bolsa.setItem(i,new ItemStack(Items.GLASS,64));
        b.bolsa.setItem(Mochila.MAO,new ItemStack(Items.DIAMOND_SHOVEL));
        var dono=t.spawn(EntityTypes.ARMOR_STAND,4,1,4);
        var bau=borda.west(7).above();
        b.marcarBau(bau);
        b.iniciar(new Escavar(b.bolsa,canto,topo.getY()-2));
        boolean[] descarregou={false}, voltou={false};
        boolean[] desceu={false};
        t.onEachTick(()->{
            if(t.getTick()<4500) return;
            if(t.getTick()==4500) {
                for(int i=0;i<40;i++) for(int j=0;j<=3;j++)
                    n.setBlockAndUpdate(topo.offset(i%10,-j,i/10),(j==3?Blocks.STONE:Blocks.DIRT).defaultBlockState());
                for (int i=0;i<=7;i++) n.setBlockAndUpdate(borda.west(i),Blocks.STONE.defaultBlockState());
                n.setBlockAndUpdate(bau,Blocks.CHEST.defaultBlockState());
                mob.snapTo(borda.getX()+0.5,borda.getY()+1,borda.getZ()+0.5,0,0);
            }
            if(t.getTick()<4505)return;
            b.tick(dono,s->t.assertTrue(false,"Entregou ao dono"),s->{});
            t.assertTrue(!mob.isNoGravity() && mob.getY()>=topo.getY()-2.1,"Voo ou queda no poço");
            if(mob.getY()<=topo.getY()-1.9 && mob.onGround()) desceu[0]=true;
            t.assertTrue(!b.status().contains("Pausa"),b.status()+" "+mob.position());
            var caixa=Deposito.abrir(b.bolsa,bau);
            int entregues=caixa.countItem(Items.DIRT);
            if(entregues==64 && !descarregou[0]){
                t.assertTrue(mob.blockPosition().distSqr(bau)<=12,"Depósito à distância");
                descarregou[0]=true;
            }
            if(descarregou[0] && Escavar.contem(canto,mob.blockPosition())) voltou[0]=true;
            if(!b.ocupado()) {
                t.assertTrue(desceu[0] && descarregou[0] && voltou[0] && n.getBlockState(topo.below()).is(Blocks.DIRT)
                    && n.getBlockState(topo.east().below(2)).is(Blocks.DIRT)
                    && entregues==118 && !b.bolsa.temCarga() && caixa.countItem(Items.GLASS)==0,"Não preservou os dois degraus ou não voltou à borda");
                mob.discard();
                System.out.println("ESCADA_OK 118 blocos, três camadas, dois degraus, duas viagens ao baú");
                caixa.clearContent();
                n.removeBlock(bau,false);
                for(int i=0;i<=7;i++) n.removeBlock(borda.west(i),false);
                for(int i=0;i<40;i++) for(int j=0;j<=3;j++) n.removeBlock(topo.offset(i%10,-j,i/10),false);
                t.succeed();
            }
        });
    }
}
