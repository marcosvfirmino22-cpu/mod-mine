package dev.marcos.bot;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class RampaTest {
    private enum Caso { SUBIDA, OUTRA, CURVA, ESTOQUE, SALVAR, VOO, OBSTACULO, PROFUNDA }

    @GameTest(maxTicks=1200) public void refazQuatroDegraus(GameTestHelper t) { testar(t,Caso.SUBIDA); }
    @GameTest(maxTicks=1200) public void escadaNaParedeNorte(GameTestHelper t) { testar(t,Caso.OUTRA); }
    @GameTest(maxTicks=1200) public void reconectaPorPonteComCurva(GameTestHelper t) { testar(t,Caso.CURVA); }
    @GameTest(maxTicks=1200) public void semEstoqueNaoComeca(GameTestHelper t) { testar(t,Caso.ESTOQUE); }
    @GameTest(maxTicks=1200) public void retomaEscadaPelaMetade(GameTestHelper t) { testar(t,Caso.SALVAR); }
    @GameTest(maxTicks=1200) public void voaSomenteSemReparo(GameTestHelper t) { testar(t,Caso.VOO); }

    @GameTest(maxTicks=1200) public void protegeBauQueSurgeNaObra(GameTestHelper t) { testar(t,Caso.OBSTACULO); }

    @GameTest(maxTicks=1200) public void desnivelDeDozeBlocos(GameTestHelper t) { testar(t,Caso.PROFUNDA); }

    private void testar(GameTestHelper t,Caso caso) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,2,1,2);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,1,1,1);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.setSeguindo(false);
        bot.vooHabilitado(caso!=Caso.ESTOQUE);
        var bolsa=bot.bolsa;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        int cx=mob.getBlockX()>>4;
        var canto=Escavar.canto(cx+Math.floorMod(caso.ordinal()-cx,Caso.values().length),(mob.getBlockZ()>>4)+3);
        int y=185;
        boolean curva=caso==Caso.CURVA, outra=caso==Caso.OUTRA, voo=caso==Caso.VOO;
        int altura=caso==Caso.PROFUNDA?12:5;
        int custo=curva?9:2*(altura-1);
        var inicio=canto.offset(curva?5:altura-1,y,curva || outra?4:0);
        var antiga=canto.offset(-1,curva?y:y+altura,outra?4:0);
        var fim=outra?canto.offset(4,y+5,-1):antiga;
        var minerio=inicio.south();
        var pontos=new HashSet<BlockPos>();
        java.util.function.BiConsumer<BlockPos,Block> por=(pos,bloco)->{
            n.setBlockAndUpdate(pos,bloco.defaultBlockState());
            pontos.add(pos);
        };
        bolsa.regioes.acompanhar(n,inicio);
        por.accept(inicio.below(),Blocks.BEDROCK);
        por.accept(antiga.below(),Blocks.BEDROCK);
        if (outra) {
            por.accept(fim.below(),Blocks.BEDROCK);
            for (int z=0;z<=8;z++) for (int h=-1;h<=6;h++) por.accept(canto.offset(3,y+h,z),Blocks.BEDROCK);
        }
        if (caso==Caso.SUBIDA) por.accept(minerio,Blocks.IRON_ORE);
        int disponiveis=voo?0:caso==Caso.ESTOQUE?7:custo;
        if (disponiveis>0) bolsa.guardar(new ItemStack(Items.COBBLESTONE,disponiveis),true);
        bolsa.guardar(new ItemStack(Items.STONE,10)); // reserva de pedido
        mob.snapTo(inicio.getX()+.5,y,inicio.getZ()+.5,0,0);
        dono.snapTo(fim.getX()-.5,fim.getY(),fim.getZ()+.5,0,0);
        dono.setNoGravity(true);
        var salvo=new CompoundTag();
        new Escavar(bolsa,canto,y-1).salvar(salvo);
        salvo.putInt("camada",caso==Caso.SUBIDA?y+4:y-2);
        salvo.putLong("saidaPe",antiga.asLong());
        salvo.putInt("escada",outra?56:0);
        var trabalhos=new Escavar[]{Escavar.restaurar(bolsa,salvo)};
        if (voo) bot.iniciar(trabalhos[0]);
        float vida=mob.getHealth();
        boolean[] retomou={false},voou={false},bloqueou={false};
        t.onEachTick(()->{
            if (t.getTick()<8) return;
            bolsa.regioes.acompanhar(n,mob.blockPosition());
            var tarefa=trabalhos[0];
            Trabalho.Estado estado;
            if (voo) {
                bot.tick(dono,item->{},texto->{});
                voou[0]|=bot.vooAtivo();
                estado=bot.pausado()?Trabalho.Estado.PAUSADO:bot.ocupado()?Trabalho.Estado.TRABALHANDO:Trabalho.Estado.TERMINOU;
            } else estado=tarefa.tick();
            String msg=caso+" "+tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position()+" saldo "+Ponte.blocos(bolsa)+" tick "+t.getTick();
            t.assertTrue(t.getTick()<1160 && mob.getHealth()==vida && (voo || !mob.isNoGravity())
                && n.getBlockState(antiga.below()).is(Blocks.BEDROCK) && n.getBlockState(fim.below()).is(Blocks.BEDROCK),msg);
            if (!voo) t.assertTrue(bolsa.countItem(Items.STONE)==10,msg);
            if (caso==Caso.ESTOQUE && !retomou[0]) {
                t.assertTrue(Ponte.blocos(bolsa)==7,msg);
                if (estado==Trabalho.Estado.PAUSADO) {
                    t.assertTrue(tarefa.bloqueio().contains("8 blocos"),msg);
                    bolsa.guardar(new ItemStack(Items.COBBLESTONE),true);
                    tarefa.retomar();
                    retomou[0]=true;
                } else t.assertTrue(estado==Trabalho.Estado.TRABALHANDO,msg);
                return;
            }
            if (caso==Caso.OBSTACULO && !retomou[0]) {
                var futuro=canto.offset(1,y+2,0);
                if (!bloqueou[0] && Ponte.blocos(bolsa)==6) {
                    por.accept(futuro,Blocks.CHEST);
                    bloqueou[0]=true;
                }
                if (bloqueou[0]) t.assertTrue(n.getBlockState(futuro).is(Blocks.CHEST),msg);
                if (estado==Trabalho.Estado.PAUSADO) {
                    t.assertTrue(bloqueou[0] && Ponte.blocos(bolsa)==6,msg);
                    n.removeBlock(futuro,false);
                    tarefa.retomar();
                    retomou[0]=true;
                } else t.assertTrue(estado==Trabalho.Estado.TRABALHANDO,msg);
                return;
            }
            if (caso==Caso.SALVAR && !retomou[0] && Ponte.blocos(bolsa)==5) {
                tarefa.salvar(salvo);
                tarefa.cancelar();
                trabalhos[0]=Escavar.restaurar(bolsa,salvo);
                trabalhos[0].retomar();
                retomou[0]=true;
                return;
            }
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO,msg);
            if (estado!=Trabalho.Estado.TERMINOU) return;
            t.assertTrue(mob.onGround() && mob.blockPosition().equals(fim) && !mob.isNoGravity() && voou[0]==voo,msg);
            if (!voo) {
                t.assertTrue(new Caminho(n,canto,fim).voltarPossivel(inicio,null) && Ponte.blocos(bolsa)==0,msg);
                if (caso==Caso.SALVAR || caso==Caso.ESTOQUE) t.assertTrue(retomou[0],msg);
                if (caso==Caso.SUBIDA) t.assertTrue(bolsa.countItem(Items.RAW_IRON)==1,msg);
                tarefa.salvar(salvo);
                var recarregada=Escavar.restaurar(bolsa,salvo);
                int total=0;
                for (var p:BlockPos.betweenClosed(canto.above(y-1),canto.offset(15,y+altura,15))) {
                    if (n.getBlockState(p).is(Blocks.COBBLESTONE)) {
                        t.assertTrue(recarregada.degrau(p),msg);
                        pontos.add(p.immutable());
                        total++;
                    }
                }
                t.assertTrue(total==custo,msg);
            } else t.assertTrue(bot.aparencia()==Aparencia.STEVE,msg);
            System.out.println("RAMPA_OK "+msg);
            bot.remover();
            dono.discard();
            for (var p:pontos) n.removeBlock(p,false);
            t.succeed();
        });
    }
}
