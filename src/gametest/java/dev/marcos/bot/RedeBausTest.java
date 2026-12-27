package dev.marcos.bot;

import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public class RedeBausTest {
    private static Bot bot(GameTestHelper t) {
        for (int x=0;x<8;x++) for (int z=0;z<8;z++) t.setBlock(x,0,z,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,3,1,3);
        Bot.prepararCorpo(mob);
        return new Bot(mob);
    }

    private static Container barril(GameTestHelper t,Bot b,int x,int z) {
        t.setBlock(x,1,z,Blocks.BARREL);
        var p=t.absolutePos(new BlockPos(x,1,z));
        t.assertTrue(b.marcarBau(p),"Não cadastrou o barril");
        return Deposito.abrir(b.bolsa,p);
    }

    private static void encher(Container caixa) {
        for (int i=0;i<caixa.getContainerSize();i++) caixa.setItem(i,new ItemStack(Items.GLASS,64));
    }

    @GameTest
    public void dezDestinosEMigracao(GameTestHelper t) {
        var b=bot(t);
        var inicio=t.absolutePos(new BlockPos(0,1,1));
        var antigo=b.salvar();
        antigo.putLong("bau",inicio.asLong());
        antigo.putString("base",b.dimensao());
        b.carregar(antigo);
        t.assertTrue(b.rede.total()==1 && inicio.equals(b.rede.atual()),"Perdeu o destino da 0.16.1");
        t.assertTrue(!b.marcarBau(inicio),"Duplicou o destino");
        for (int i=1;i<10;i++) barril(t,b,i%6,1+4*(i/6));
        t.assertTrue(!b.marcarBau(inicio.south(5)) && b.rede.total()==10,"Não respeitou o limite");
        var salvo=b.salvar();
        b.marcarBau(null);
        b.carregar(salvo);
        t.assertTrue(b.rede.total()==10 && b.rede.local(9).equals(t.absolutePos(new BlockPos(3,1,5))),
            "Perdeu os depósitos ou sua ordem");
        var ultimo=b.rede.local(9);
        b.removerBau(2,null);
        t.assertTrue(b.rede.total()==9 && b.rede.local(8).equals(ultimo) && b.marcarBau(inicio.south(5)),
            "Não reaproveitou a vaga");
        t.succeed();
    }

    @GameTest
    public void armazemDoCelular(GameTestHelper t) {
        var p=(ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        var pos=t.absolutePos(new BlockPos(2,1,2));
        p.snapTo(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5,0,90);
        p.setXRot(90);
        BotMod.executar(p,"chamar");
        var b=BotMod.atual(p);
        try {
            var alvo=pos.below();
            t.getLevel().setBlockAndUpdate(alvo,Blocks.BARREL.defaultBlockState());
            var hit=p.pick(p.blockInteractionRange(),1,false);
            t.assertTrue(hit instanceof net.minecraft.world.phys.BlockHitResult bloco && bloco.getBlockPos().equals(alvo),
                "Mira fora do barril • "+hit.getLocation()+" • "+p.getViewVector(1)+" • alvo "+alvo);
            t.assertTrue(Deposito.abrir(b.bolsa,alvo)!=null,
                "Barril indisponível • permissão "+b.bolsa.podeQuebrar(t.getLevel(),alvo)
                +" • "+t.getLevel().getBlockState(alvo)+" • "+t.getLevel().getBlockEntity(alvo));
            var dados=JsonParser.parseString(Painel.responder(p,"bau")).getAsJsonObject();
            var baus=dados.getAsJsonArray("baus");
            t.assertTrue(baus.size()==1 && b.rede.atual().equals(alvo)
                && dados.get("limiteBaus").getAsInt()==10,"Falha ao vincular pela mira • "+dados.get("mensagem"));
            String id=baus.get(0).getAsJsonObject().get("id").getAsString();
            Painel.responder(p,"bau");
            var frente=pos.south(2);
            t.getLevel().setBlockAndUpdate(frente,Blocks.BARREL.defaultBlockState());
            p.setYRot(0);
            p.setYHeadRot(0);
            p.setXRot(30);
            var mira=p.pick(p.blockInteractionRange(),1,false);
            t.assertTrue(mira instanceof net.minecraft.world.phys.BlockHitResult ponto && ponto.getBlockPos().equals(frente),
                "Mira inclinada fora do barril • "+mira.getLocation()+" • "+p.getEyePosition()+" • "+p.getViewVector(1)+" • alvo "+frente);
            var segundo=JsonParser.parseString(Painel.responder(p,"bau")).getAsJsonObject();
            t.assertTrue(segundo.getAsJsonArray("baus").size()==2 && b.rede.local(1).equals(frente),
                "Não cadastrou o barril à frente • "+segundo.get("mensagem"));
            t.assertTrue(b.rede.total()==2 && BotMod.executar(p,"baus").contains(alvo.toShortString()),
                "Lista incorreta ou destino repetido");
            Painel.responder(p,"desvincular 2 "+id);
            t.assertTrue(b.rede.total()==2,"Confirmação desatualizada removeu outro local");
            Painel.responder(p,"desvincular 1 "+id);
            t.assertTrue(b.rede.total()==1 && !b.rede.atual().equals(alvo),"Não removeu só o selecionado");
            var fonte=p.createCommandSourceStack().withSuppressedOutput();
            t.getLevel().getServer().getCommands().performPrefixedCommand(fonte,"bot bau remover 1");
            t.assertTrue(b.rede.total()==0 && b.status().contains("Entrega ao dono"),"Não voltou ao dono");
        } finally {
            BotMod.executar(p,"remover");
        }
        t.succeed();
    }

    @GameTest(maxTicks=200)
    public void entregaParcialSemDuplicar(GameTestHelper t) {
        var b=bot(t);
        var primeiro=barril(t,b,2,3);
        encher(primeiro);
        primeiro.setItem(0,new ItemStack(Items.DIRT,62));
        barril(t,b,3,2);
        t.setBlock(3,1,2,Blocks.AIR);
        var ultimo=barril(t,b,6,3);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,7,1,7);
        b.bolsa.setItem(4,new ItemStack(Items.DIRT,8));
        b.bolsa.guardar(new ItemStack(Items.DIRT,7));
        var salvo=b.salvar();
        salvo.putBoolean("entrega",true);
        b.carregar(salvo);
        t.assertTrue(b.continuar(),"Não retomou a entrega salva");
        t.onEachTick(()->{
            b.tick(dono,s->t.assertTrue(false,"Desviou a entrega ao jogador"),s->{});
            if (b.ocupado()) return;
            t.assertTrue(primeiro.countItem(Items.DIRT)==64 && ultimo.countItem(Items.DIRT)==5
                && b.bolsa.copia().countItem(Items.DIRT)==8 && !b.bolsa.temCarga(),
                "Perdeu ou duplicou carga após depósito parcial e barril removido");
            t.succeed();
        });
    }

    @GameTest(maxTicks=240)
    public void redeCheiaERetomada(GameTestHelper t) {
        var b=bot(t);
        var primeiro=barril(t,b,2,3);
        var segundo=barril(t,b,4,3);
        encher(primeiro);
        encher(segundo);
        t.setBlock(3,1,4,Blocks.DIRT);
        b.iniciar(Pedido.ler(b.bolsa,"TERRA:1"));
        var dono=t.spawn(EntityTypes.ARMOR_STAND,7,1,7);
        boolean[] retomou={false};
        t.onEachTick(()->{
            b.tick(dono,s->t.assertTrue(false,"Entrega ao dono com a rede cheia"),s->{});
            if (b.pausado()) {
                t.assertTrue(!retomou[0] && b.status().contains("depósitos estão cheios") && b.bolsa.temCarga(),
                    "Faltou guardar a carga ou indicar rede cheia • "+b.status());
                primeiro.clearContent();
                retomou[0]=b.continuar();
            }
            if (!b.ocupado()) {
                t.assertTrue(retomou[0] && primeiro.countItem(Items.DIRT)==1 && !b.bolsa.temCarga(),
                    "Não voltou ao primeiro depósito após liberar espaço");
                t.succeed();
            }
        });
    }
}
