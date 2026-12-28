package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.util.HashSet;

public class RotasTest {
    private static class Ilha {
        final GameTestHelper t;
        final Mob mob;
        final Bot b;
        final ServerLevel n;
        final BlockPos canto,entrada;
        final HashSet<BlockPos> colocados=new HashSet<>();
        final float vida;
        Escavar tarefa;

        Ilha(GameTestHelper t,int indice,int profundidade) {
            this.t=t;
            n=t.getLevel();
            mob=t.spawn(EntityTypes.EVOKER,1,1,2);
            Bot.prepararCorpo(mob);
            b=new Bot(mob);
            b.setSeguindo(false);
            b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
            vida=mob.getHealth();
            int cx=mob.getBlockX()>>4;
            // A área de AberturaTest pode ficar quatro chunks ao norte nesta bateria.
            canto=Escavar.canto(cx+Math.floorMod(indice-cx,6),(mob.getBlockZ()>>4)-(indice>=6?17:12));
            entrada=canto.offset(-1,n.getMaxY()-64,0);
            b.bolsa.regioes.acompanhar(n,entrada);
            por(entrada.below(),Blocks.BEDROCK);
            mover(entrada);
            tarefa=new Escavar(b.bolsa,canto,entrada.getY()-profundidade);
        }

        void mover(BlockPos p) { mob.snapTo(p.getX()+0.5,p.getY(),p.getZ()+0.5,0,0); }
        void por(BlockPos p,Block bloco) { n.setBlockAndUpdate(p,bloco.defaultBlockState()); colocados.add(p); }
        String msg() { return tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position()+" tick "+t.getTick(); }
        Trabalho.Estado rodar() {
            b.bolsa.regioes.acompanhar(n,mob.blockPosition());
            var r=tarefa.tick();
            t.assertTrue(t.getTick()<970 && !mob.isNoGravity() && mob.getHealth()==vida && n.getBlockState(entrada.below()).is(Blocks.BEDROCK),msg());
            return r;
        }
        void fim(String nome) {
            t.assertTrue(mob.onGround() && mob.blockPosition().equals(entrada),msg());
            System.out.println("ROTA_OK "+nome+" "+msg());
            b.remover();
            for (var p:colocados) n.removeBlock(p,false);
            t.succeed();
        }
    }

    @GameTest(maxTicks=1000) public void revisitaComOsBlocosQueMinerou(GameTestHelper t) { pendente(t,true); }
    @GameTest(maxTicks=1000) public void pendenteNaoContaComoConcluido(GameTestHelper t) { pendente(t,false); }

    private void pendente(GameTestHelper t,boolean minerar) {
        var i=new Ilha(t,minerar?0:1,1);
        var alto=i.entrada.east(2).above(9);
        i.por(alto,Blocks.IRON_ORE);
        for (int x=1;x<=6;x++) {
            i.por(i.entrada.east(x).below(),minerar?Blocks.STONE:Blocks.GLASS);
            i.por(i.entrada.east(x).below(2),Blocks.BEDROCK);
        }
        boolean[] salvo={false},pausou={false};
        t.onEachTick(()->{
            var estado=i.rodar();
            if (!salvo[0] && i.tarefa.descricao().contains("Pendentes")) {
                var nbt=new CompoundTag();
                i.tarefa.salvar(nbt);
                i.tarefa=Escavar.restaurar(i.b.bolsa,nbt);
                t.assertTrue(i.tarefa.descricao().contains("Pendentes 1"),i.msg());
                salvo[0]=true;
            }
            if (estado==Trabalho.Estado.PAUSADO) {
                t.assertTrue(!minerar && !pausou[0] && salvo[0] && i.tarefa.bloqueio().contains(alto.toShortString())
                    && i.n.getBlockState(alto).is(Blocks.IRON_ORE) && i.n.getBlockState(i.entrada.east().below()).isAir(),i.msg());
                i.b.bolsa.setItem(8,new ItemStack(Items.COBBLESTONE,10));
                i.tarefa.retomar();
                pausou[0]=true;
            }
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(salvo[0] && pausou[0]!=minerar && i.n.getBlockState(alto).isAir()
                    && i.b.bolsa.countItem(Items.RAW_IRON)==1 && !i.tarefa.descricao().contains("Pendentes"),i.msg());
                i.fim(minerar?"revisita":"retomada");
            }
        });
    }

    @GameTest(maxTicks=1000) public void reparaDegrauDaSaida(GameTestHelper t) {
        var i=new Ilha(t,2,2);
        var degrau=i.entrada.east().below(2);
        var inicio=degrau.east().above();
        i.por(inicio.below(),Blocks.BEDROCK);
        i.por(inicio.east(),Blocks.GOLD_ORE);
        i.mover(inicio);
        i.b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,3),true);
        var nbt=new CompoundTag();
        i.tarefa.salvar(nbt);
        nbt.putLong("saidaPe",i.entrada.asLong());
        nbt.putInt("escada",0);
        i.tarefa=Escavar.restaurar(i.b.bolsa,nbt);
        t.onEachTick(()->{
            var estado=i.rodar();
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO,i.msg());
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(i.n.getBlockState(degrau).is(Blocks.COBBLESTONE) && Ponte.blocos(i.b.bolsa)==2
                    && i.b.bolsa.countItem(Items.RAW_GOLD)==1,i.msg());
                i.colocados.add(degrau);
                i.fim("degrau");
            }
        });
    }

    @GameTest(maxTicks=1000) public void alvoAbaixoNaPrimeiraFileira(GameTestHelper t) {
        var i=new Ilha(t,3,2);
        // Mesma coluna local do print (X 17, Z -128 na chunk 1, -8).
        var alvo=i.entrada.east(2).below(2);
        var fora=alvo.north();
        i.por(fora,Blocks.DIAMOND_ORE);
        i.por(alvo,Blocks.IRON_ORE);
        i.por(alvo.west().above(),Blocks.BEDROCK);
        i.por(alvo.south().above(),Blocks.BEDROCK);
        i.por(alvo.south().west().above(),Blocks.BEDROCK);
        t.onEachTick(()->{
            var estado=i.rodar();
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO && i.n.getBlockState(fora).is(Blocks.DIAMOND_ORE),i.msg());
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(i.n.getBlockState(alvo).isAir() && i.b.bolsa.countItem(Items.RAW_IRON)==1,i.msg());
                i.fim("borda");
            }
        });
    }

    @GameTest(maxTicks=1000) public void ponteEmLParaAlvoDiagonal(GameTestHelper t) {
        var i=new Ilha(t,4,1);
        var alvo=i.entrada.offset(8,0,8);
        i.por(alvo,Blocks.IRON_ORE);
        i.b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,16),true);
        boolean[] curva={false};
        t.onEachTick(()->{
            var estado=i.rodar();
            curva[0]|=i.mob.getBlockX()>i.entrada.getX()+2 && i.mob.getBlockZ()>i.entrada.getZ()+2;
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO && i.n.getBlockState(i.entrada.south().below()).isAir(),i.msg());
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(curva[0] && i.b.bolsa.countItem(Items.RAW_IRON)==1 && Ponte.blocos(i.b.bolsa)==16,i.msg());
                i.fim("ponte em L");
            }
        });
    }

    @GameTest(maxTicks=1000) public void semReparoNaoArrisca(GameTestHelper t) {
        var i=new Ilha(t,5,2);
        var inicio=i.entrada.east(2).below();
        i.por(inicio.below(),Blocks.BEDROCK);
        i.por(inicio.east(),Blocks.GOLD_ORE);
        i.mover(inicio);
        i.b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,4));
        var nbt=new CompoundTag();
        i.tarefa.salvar(nbt);
        nbt.putLong("saidaPe",i.entrada.asLong());
        nbt.putInt("escada",0);
        i.tarefa=Escavar.restaurar(i.b.bolsa,nbt);
        t.onEachTick(()->{
            if (i.rodar()==Trabalho.Estado.PAUSADO) {
                t.assertTrue(i.tarefa.bloqueio().contains("degrau") && i.n.getBlockState(inicio.east()).is(Blocks.GOLD_ORE)
                    && i.b.bolsa.countItem(Items.COBBLESTONE)==4,i.msg());
                System.out.println("ROTA_OK pausa sem material livre "+i.msg());
                i.b.remover();
                for (var p:i.colocados) i.n.removeBlock(p,false);
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=1000) public void miraBloqueadaDuranteAObra(GameTestHelper t) {
        var i=new Ilha(t,6,1);
        var alvo=i.entrada.east(8);
        var obstaculo=alvo.west();
        i.por(alvo,Blocks.IRON_ORE);
        i.b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,12),true);
        boolean[] mudou={false},desobstruiu={false};
        t.onEachTick(()->{
            var estado=i.rodar();
            if (!mudou[0] && i.b.bolsa.ponte(i.entrada.east().below())) {
                i.por(obstaculo,Blocks.DIRT);
                i.por(obstaculo.above(),Blocks.BEDROCK);
                mudou[0]=true;
            }
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO,i.msg());
            if (mudou[0] && i.n.getBlockState(obstaculo).isAir() && i.n.getBlockState(alvo).is(Blocks.IRON_ORE))
                desobstruiu[0]=true;
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(desobstruiu[0] && i.b.bolsa.countItem(Items.RAW_IRON)==1 && i.b.bolsa.countItem(Items.DIRT)==1
                    && i.n.getBlockState(obstaculo.above()).is(Blocks.BEDROCK),i.msg());
                i.fim("nova mira");
            }
        });
    }
}
