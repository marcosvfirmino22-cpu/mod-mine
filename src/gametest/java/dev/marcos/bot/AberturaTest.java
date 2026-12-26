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

    private static void paredeComLava(GameTestHelper t) {
        cercado(t,Blocks.OAK_PLANKS);
        // A única parede natural segura lava do outro lado.
        encher(t,4,4,11,13,2,4,Blocks.STONE);
        encher(t,5,5,11,13,2,4,Blocks.LAVA);
    }

    @GameTest public void semBlocosNaoAbreParaLava(GameTestHelper t) {
        paredeComLava(t);
        var b=ajudante(t,2,11,3);
        b.bolsa.setItem(1,ItemStack.EMPTY);
        t.runAfterDelay(5,()->{
            t.assertTrue(!new Ponte(b.bolsa).abrir(t.absolutePos(new BlockPos(6,11,3))),"Planejou liberar lava");
            b.remover();
            t.succeed();
        });
    }

    // A sala original é fechada. O bot não pode colocar atrás de uma parede intacta.
    @GameTest(maxTicks=500) public void naoTapaLavaAtrasDaParede(GameTestHelper t) {
        paredeComLava(t);
        var b=ajudante(t,2,11,3);
        var ponte=new Ponte(b.bolsa);
        var alvo=t.absolutePos(new BlockPos(6,11,3));
        t.onEachTick(()->{
            if (!b.corpo().onGround()) return;
            if (!ponte.ativa()) t.assertTrue(ponte.abrir(alvo),"Não planejou");
            if (ponte.viajar(alvo)) return;
            t.assertTrue(ponte.erro()!=null && ponte.erro().contains("visível"),"Motivo incorreto "+ponte.erro());
            t.assertTrue(Ponte.blocos(b.bolsa)==32,"Gastou atrás da parede");
            t.assertBlockPresent(Blocks.STONE,new BlockPos(4,11,3));
            t.assertBlockPresent(Blocks.LAVA,new BlockPos(5,11,3));
            b.remover();
            t.succeed();
        });
    }

    @GameTest(maxTicks=1000) public void tapaLavaAntesDeCavar(GameTestHelper t) {
        // Um corredor com acesso por cima da lava, sem passagem lateral.
        encher(t,0,7,18,18,2,4,Blocks.STONE);
        for (int z:new int[]{2,4}) encher(t,0,7,19,23,z,z,Blocks.GLASS);
        encher(t,0,7,21,21,3,3,Blocks.GLASS);
        t.setBlock(3,19,3,Blocks.LAVA);
        t.setBlock(4,19,3,Blocks.STONE);
        t.setBlock(6,19,3,Blocks.IRON_ORE);
        t.setBlock(2,19,3,Blocks.STONE);
        var b=ajudante(t,1,19,3);
        chegar(t,b,new BlockPos(6,19,3));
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

    private static void escavarComLiquido(GameTestHelper t,Block liquido) {
        var b=ajudante(t,2,1,2);
        var mundo=t.getLevel();
        var mob=b.corpo();
        // Reserve uma chunk diferente para cada cenário mesmo com testes simultâneos.
        int cx=mob.getBlockX()>>4;
        cx+=Math.floorMod((liquido==Blocks.WATER?0:1)-cx,3);
        var canto=Escavar.canto(cx,mob.getBlockZ()>>4);
        int y=mundo.getMaxY()-(liquido==Blocks.WATER ? 16 : 12);
        var inicio=canto.offset(-1,y,liquido==Blocks.WATER?4:11);
        var p=inicio.east(9);
        var minerio=inicio.east(5).north();
        for(int x=0;x<=11;x++) for(int z=-1;z<=1;z++)
            mundo.setBlockAndUpdate(inicio.offset(x,-1,z),Blocks.BEDROCK.defaultBlockState());
        for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL)
            mundo.setBlockAndUpdate(p.relative(d),Blocks.BEDROCK.defaultBlockState());
        mundo.setBlockAndUpdate(minerio,Blocks.IRON_ORE.defaultBlockState());
        mundo.setBlockAndUpdate(p,liquido.defaultBlockState());
        mob.snapTo(inicio.getX()+0.5,y,inicio.getZ()+0.5,0,0);
        b.bolsa.regioes.acompanhar(mundo,inicio);
        var tarefa=new Escavar(b.bolsa,canto,y);
        boolean[] tapou={false};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            b.bolsa.regioes.acompanhar(mundo,mob.blockPosition());
            var estado=tarefa.tick();
            String msg=tarefa.descricao()+" • "+tarefa.bloqueio()+" "+mob.position()+" relativo "+mob.blockPosition().subtract(inicio)
                +" chão="+mob.onGround()+" removido="+mob.isRemoved()+" idade="+mob.tickCount+" "+liquido+" "+mundo.getBlockState(p)+" "+mundo.getBlockState(minerio)+" tick "+t.getTick();
            t.assertTrue(t.getTick()<780,msg);
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO && mob.getHealth()==vida && !mob.isNoGravity(),msg);
            if (!tapou[0] && mundo.getBlockState(p).is(Blocks.COBBLESTONE)) {
                t.assertTrue(Ponte.blocos(b.bolsa)==31 && mob.blockPosition().distSqr(p)<25 && mob.onGround(),msg);
                tapou[0]=true;
            }
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(tapou[0] && mundo.getBlockState(p).isAir() && mundo.getBlockState(minerio).isAir()
                    && b.bolsa.countItem(Items.RAW_IRON)==1 && mob.blockPosition().equals(inicio),msg);
                for(int x=0;x<=11;x++) for(int z=-1;z<=1;z++)
                    mundo.removeBlock(inicio.offset(x,-1,z),false);
                for(var d:net.minecraft.core.Direction.Plane.HORIZONTAL) mundo.removeBlock(p.relative(d),false);
                System.out.println("CONTENCAO_OK "+msg);
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=800) public void escavacaoTapaAgua(GameTestHelper t) { escavarComLiquido(t,Blocks.WATER); }

    @GameTest(maxTicks=800) public void escavacaoTapaLava(GameTestHelper t) { escavarComLiquido(t,Blocks.LAVA); }

    @GameTest(maxTicks=600) public void recolheBarreiraQueSobrou(GameTestHelper t) {
        encher(t,0,7,10,10,0,7,Blocks.STONE);
        t.setBlock(4,11,3,Blocks.WATER);
        var b=ajudante(t,2,11,3);
        var quebra=new Quebra(b.bolsa);
        var p=t.absolutePos(new BlockPos(4,11,3));
        boolean[] tapou={false};
        t.onEachTick(()->{
            var mob=(Mob)b.corpo();
            if (!mob.onGround()) return;
            if (!tapou[0]) {
                t.assertTrue(Vedacao.tapar(b.bolsa,p),"Não tapou a água");
                tapou[0]=true;
                return;
            }
            if (quebra.esperar()) return;
            Vedacao.recolher(b.bolsa,quebra);
            // A barreira só sai depois que a correnteza ao redor secar.
            if (t.getLevel().getBlockState(p).isAir() && b.bolsa.barreiras.isEmpty()) {
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=6000) public void cortaArvoreAltaInteira(GameTestHelper t) {
        encher(t,0,7,0,0,0,7,Blocks.STONE);
        for (int y=1;y<=12;y++) t.setBlock(4,y,4,Blocks.OAK_LOG);
        // Persistent=false marca árvore natural; distância 1 evita apodrecer no teste.
        t.setBlock(4,13,4,Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE,1));
        // Persistent=false marca árvore natural; distância 1 evita apodrecer no teste.
        t.setBlock(5,3,4,Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE,1));
        var b=ajudante(t,2,1,4);
        b.receberMachado(new ItemStack(Items.IRON_AXE));
        b.bolsa.raio=32;
        var tarefa=new CortarMadeira(b.bolsa,12,Madeira.CARVALHO);
        var mob=(Mob)b.corpo();
        float vida=mob.getHealth();
        var rastro=new java.util.ArrayList<String>();
        t.onEachTick(()->{
            var estado=tarefa.tick();
            if (t.getTick()%300==0) rastro.add(t.getTick()+": "+mob.blockPosition().subtract(t.absolutePos(BlockPos.ZERO)).toShortString()
                +" t="+tarefa.juntados()+" blocos="+Ponte.blocos(b.bolsa)+" "+tarefa.descricao()+" "+tarefa.bloqueio());
            t.assertTrue(estado!=Trabalho.Estado.SEM_ARVORE,"Perdeu a árvore com "+tarefa.juntados());
            t.assertTrue(t.getTick()<5900,"Travou: "+String.join(" | ",rastro));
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
