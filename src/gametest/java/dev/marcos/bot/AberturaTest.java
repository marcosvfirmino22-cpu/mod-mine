package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class AberturaTest {
    private static Bot ajudante(GameTestHelper t,int x,int y,int z) {
        var mob=t.spawn(EntityTypes.EVOKER,x,y,z);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.setSeguindo(false);
        b.vooHabilitado(false);
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,32));
        return b;
    }

    private static void encher(GameTestHelper t,int x1,int x2,int y1,int y2,int z1,int z2,Block bloco) {
        for (int x=x1;x<=x2;x++) for (int y=y1;y<=y2;y++) for (int z=z1;z<=z2;z++) t.setBlock(x,y,z,bloco);
    }

    /** Abre o caminho até o alvo ficar ao alcance, sem dano. */
    private static void chegar(GameTestHelper t,Bot b,BlockPos relativo) {
        var mob=(Mob)b.corpo();
        var alvo=t.absolutePos(relativo);
        var ponte=new Ponte(b.bolsa);
        float vida=mob.getHealth();
        boolean[] abriu={false};
        t.onEachTick(()->{
            t.assertTrue(mob.getHealth()==vida,"Levou dano em "+mob.position());
            if (!abriu[0]) {
                if (!mob.onGround()) return;
                t.assertTrue(ponte.abrir(alvo),"Não achou caminho de "+mob.blockPosition()+" até "+alvo);
                abriu[0]=true;
            } else if (ponte.ativa()) {
                t.assertTrue(ponte.viajar(alvo),"Falhou: "+ponte.erro()+" em "+mob.position());
            } else if (mob.onGround()) {
                t.assertTrue(Quebra.pontoDeCorte(t.getLevel(),mob,alvo)!=null,"Sem alcance ao alvo em "+mob.position());
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=1500) public void atravessaParede(GameTestHelper t) {
        encher(t,0,7,10,10,0,7,Blocks.STONE);
        encher(t,3,5,11,14,0,7,Blocks.STONE);
        t.setBlock(5,11,3,Blocks.IRON_ORE);
        chegar(t,ajudante(t,1,11,3),new BlockPos(5,11,3));
    }

    @GameTest(maxTicks=1500) public void sobeAteMinerioAlto(GameTestHelper t) {
        encher(t,0,7,10,10,0,7,Blocks.STONE);
        t.setBlock(4,18,3,Blocks.IRON_ORE);
        chegar(t,ajudante(t,3,11,3),new BlockPos(4,18,3));
    }

    @GameTest(maxTicks=1500) public void desceAteMinerioEnterrado(GameTestHelper t) {
        encher(t,0,7,4,10,0,7,Blocks.STONE);
        t.setBlock(5,6,3,Blocks.IRON_ORE);
        chegar(t,ajudante(t,1,11,3),new BlockPos(5,6,3));
    }

    private static void cercado(GameTestHelper t,Block parede) {
        encher(t,0,7,10,10,0,7,Blocks.OAK_PLANKS);
        encher(t,0,4,11,14,1,5,parede);
        encher(t,1,3,11,13,2,4,Blocks.AIR);
        t.setBlock(6,11,3,Blocks.IRON_ORE);
    }

    @GameTest public void naoQuebraConstrucaoDoJogador(GameTestHelper t) {
        cercado(t,Blocks.OAK_PLANKS);
        var b=ajudante(t,2,11,3);
        t.runAfterDelay(5,()->{
            t.assertTrue(!new Ponte(b.bolsa).abrir(t.absolutePos(new BlockPos(6,11,3))),"Planejou quebrar tábuas");
            b.remover();
            t.succeed();
        });
    }

    @GameTest public void naoAbreParaLava(GameTestHelper t) {
        cercado(t,Blocks.OAK_PLANKS);
        // A única parede natural segura lava do outro lado.
        encher(t,4,4,11,13,2,4,Blocks.STONE);
        encher(t,5,5,11,13,2,4,Blocks.LAVA);
        var b=ajudante(t,2,11,3);
        t.runAfterDelay(5,()->{
            t.assertTrue(!new Ponte(b.bolsa).abrir(t.absolutePos(new BlockPos(6,11,3))),"Planejou liberar lava");
            b.remover();
            t.succeed();
        });
    }

    @GameTest public void respeitaCavarDesligado(GameTestHelper t) {
        encher(t,0,7,10,10,0,7,Blocks.STONE);
        encher(t,3,5,11,14,0,7,Blocks.STONE);
        t.setBlock(5,11,3,Blocks.IRON_ORE);
        var b=ajudante(t,1,11,3);
        b.bolsa.cavar=false;
        t.runAfterDelay(5,()->{
            t.assertTrue(!new Ponte(b.bolsa).abrir(t.absolutePos(new BlockPos(5,11,3))),"Ignorou cavar desligado");
            b.remover();
            t.succeed();
        });
    }

    @GameTest(maxTicks=6000) public void cortaArvoreAltaInteira(GameTestHelper t) {
        encher(t,0,7,0,0,0,7,Blocks.STONE);
        for (int y=1;y<=12;y++) t.setBlock(4,y,4,Blocks.OAK_LOG);
        t.setBlock(4,13,4,Blocks.OAK_LEAVES);
        t.setBlock(5,3,4,Blocks.OAK_LEAVES);
        var b=ajudante(t,2,1,4);
        b.receberMachado(new ItemStack(Items.IRON_AXE));
        b.bolsa.raio=32;
        var tarefa=new CortarMadeira(b.bolsa,12,Madeira.CARVALHO);
        var mob=(Mob)b.corpo();
        float vida=mob.getHealth();
        t.onEachTick(()->{
            var estado=tarefa.tick();
            t.assertTrue(mob.getHealth()==vida,"Levou dano em "+mob.position());
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO,"Pausou: "+tarefa.bloqueio()+" • "+mob.position()
                +" • coletados "+tarefa.juntados());
            if (estado==Trabalho.Estado.TERMINOU) {
                tarefa.cancelar();
                b.remover();
                t.succeed();
            }
        });
    }
}
