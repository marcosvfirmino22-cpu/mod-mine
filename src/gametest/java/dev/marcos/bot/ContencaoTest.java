package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class ContencaoTest {
    private Bot criar(GameTestHelper t) {
        for(int x=0;x<=8;x++) for(int z=0;z<=6;z++) t.setBlock(x,65,z,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,1,66,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.setSeguindo(false);
        b.vooHabilitado(false);
        b.bolsa.raio=32;
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,8));
        return b;
    }

    @GameTest public void recusaDistanciaOcupacaoEBlocoEncharcado(GameTestHelper t) {
        var b=criar(t);
        var perto=t.absolutePos(new BlockPos(3,66,3));
        var longe=t.absolutePos(new BlockPos(8,66,3));
        t.runAfterDelay(5,()->{
            var n=t.getLevel();
            n.setBlockAndUpdate(longe,Blocks.WATER.defaultBlockState());
            t.assertTrue(!Vedacao.tapar(b.bolsa,longe),"Tapou água à distância");
            n.setBlockAndUpdate(perto,Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
            t.assertTrue(!Vedacao.tapar(b.bolsa,perto),"Substituiu laje encharcada");
            n.setBlockAndUpdate(perto,Blocks.WATER.defaultBlockState());
            b.bolsa.conterLiquidos=false;
            t.assertTrue(!Vedacao.tapar(b.bolsa,perto),"Ignorou a opção desligada");
            b.bolsa.conterLiquidos=true;
            t.spawn(EntityTypes.ARMOR_STAND,3,66,3);
            t.assertTrue(!Vedacao.tapar(b.bolsa,perto) && Ponte.blocos(b.bolsa)==8,"Soterrou uma entidade ou gastou material");
            n.removeBlock(longe,false);
            n.removeBlock(perto,false);
            b.remover();
            t.succeed();
        });
    }

    @GameTest public void protegeReservaETabuasNaLava(GameTestHelper t) {
        var b=criar(t);
        b.bolsa.setItem(1,new ItemStack(Items.OAK_PLANKS,16));
        b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,3));
        var p=t.absolutePos(new BlockPos(3,66,3));
        t.runAfterDelay(5,()->{
            var n=t.getLevel();
            n.setBlockAndUpdate(p,Blocks.LAVA.defaultBlockState());
            t.assertTrue(!Vedacao.tapar(b.bolsa,p),"Gastou tábuas ou carga de pedido na lava");
            b.bolsa.setItem(4,new ItemStack(Items.DIRT));
            t.assertTrue(Vedacao.tapar(b.bolsa,p) && n.getBlockState(p).is(Blocks.DIRT),"Não usou a terra");
            var salvo=b.salvar();
            b.bolsa.barreiras.clear();
            b.carregar(salvo);
            t.assertTrue(b.bolsa.barreiras.get(p)==Blocks.DIRT && b.bolsa.countItem(Items.COBBLESTONE)==3
                && b.bolsa.countItem(Items.OAK_PLANKS)==16,"Perdeu barreira ou carga após salvar");
            n.setBlockAndUpdate(p,Blocks.GLASS.defaultBlockState());
            t.assertTrue(!Vedacao.recolher(b.bolsa,new Quebra(b.bolsa)) && b.bolsa.barreiras.isEmpty()
                && n.getBlockState(p).is(Blocks.GLASS),"Removeu bloco substituído pelo jogador");
            b.remover();
            t.succeed();
        });
    }

    @GameTest(maxTicks=500) public void coletaComDoisLiquidosERetoma(GameTestHelper t) {
        var b=criar(t);
        var n=t.getLevel();
        var mob=b.corpo();
        var p=t.absolutePos(new BlockPos(3,66,3));
        var agua=p.north();
        var lava=p.south();
        n.setBlockAndUpdate(p,Blocks.IRON_ORE.defaultBlockState());
        for(var v:new BlockPos[]{agua,lava}) for(var dir:Direction.Plane.HORIZONTAL)
            if (!v.relative(dir).equals(p)) n.setBlockAndUpdate(v.relative(dir),Blocks.GLASS.defaultBlockState());
        n.setBlockAndUpdate(agua,Blocks.WATER.defaultBlockState());
        n.setBlockAndUpdate(lava,Blocks.LAVA.defaultBlockState());
        b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE));
        var tarefa=Pedido.ler(b.bolsa,"FERRO:1");
        boolean[] pausou={false};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            var estado=tarefa.tick();
            String msg=tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position();
            t.assertTrue(mob.getHealth()==vida && !mob.isInWater() && !mob.isInLava(),msg);
            if (estado==Trabalho.Estado.PAUSADO) {
                t.assertTrue(!pausou[0] && tarefa.bloqueio().contains("blocos") && n.getBlockState(p).is(Blocks.IRON_ORE)
                    && tarefa.linhas.getFirst().coletado==0,msg);
                b.bolsa.setItem(5,new ItemStack(Items.DIRT));
                pausou[0]=true;
                tarefa.retomar();
            }
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(pausou[0] && b.bolsa.countItem(Items.RAW_IRON)==1 && n.getBlockState(p).isAir()
                    && n.getFluidState(agua).isEmpty() && n.getFluidState(lava).isEmpty(),msg);
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=800) public void correnteNaDivisa(GameTestHelper t) {
        var b=criar(t);
        var n=t.getLevel();
        var mob=b.corpo();
        int cx=mob.getBlockX()>>4;
        var canto=Escavar.canto(cx+Math.floorMod(2-cx,3),mob.getBlockZ()>>4);
        int y=n.getMaxY()-45;
        var borda=canto.offset(0,y,8);
        var fonte=borda.west();
        var entrada=borda.offset(-1,0,-4);
        var minerio=borda.offset(3,0,-4);
        b.bolsa.regioes.acompanhar(n,entrada);
        for(int x=-2;x<=5;x++) for(int z=-5;z<=2;z++)
            n.setBlockAndUpdate(borda.offset(x,-1,z),Blocks.BEDROCK.defaultBlockState());
        for(int x=-1;x<=2;x++) for(int z:new int[]{-1,1})
            n.setBlockAndUpdate(borda.offset(x,0,z),Blocks.BEDROCK.defaultBlockState());
        for(int x:new int[]{-2,3}) n.setBlockAndUpdate(borda.offset(x,0,0),Blocks.BEDROCK.defaultBlockState());
        n.setBlockAndUpdate(minerio,Blocks.IRON_ORE.defaultBlockState());
        n.setBlockAndUpdate(fonte,Blocks.WATER.defaultBlockState());
        mob.snapTo(entrada.getX()+0.5,y,entrada.getZ()+0.5,0,0);
        var tarefa=new Escavar(b.bolsa,canto,y);
        boolean[] iniciou={false};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            b.bolsa.regioes.acompanhar(n,mob.blockPosition());
            if (!iniciou[0] && n.getFluidState(borda.east(2)).isEmpty()) {
                t.assertTrue(t.getTick()<180,"A corrente de teste não chegou à chunk.");
                return;
            }
            iniciou[0]=true;
            var estado=tarefa.tick();
            String msg=tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position()+" "+n.getBlockState(borda);
            t.assertTrue(t.getTick()<780 && estado!=Trabalho.Estado.PAUSADO && n.getFluidState(fonte).isSource()
                && !mob.isInWater() && mob.getHealth()==vida,msg);
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(n.getBlockState(borda).is(Blocks.COBBLESTONE) && n.getBlockState(borda.east()).isAir()
                    && n.getBlockState(borda.east(2)).isAir() && n.getBlockState(minerio).isAir()
                    && b.bolsa.countItem(Items.RAW_IRON)==1 && mob.blockPosition().equals(entrada),msg);
                n.removeBlock(fonte,false);
                for(int x=-2;x<=5;x++) for(int z=-5;z<=2;z++) {
                    n.removeBlock(borda.offset(x,0,z),false);
                    n.removeBlock(borda.offset(x,-1,z),false);
                }
                System.out.println("CONTENCAO_OK corrente externa "+msg);
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=150) public void barreiraComGrama(GameTestHelper t) {
        var b=criar(t);
        b.bolsa.setItem(1,new ItemStack(Items.DIRT));
        var p=t.absolutePos(new BlockPos(3,66,3));
        var n=t.getLevel();
        var quebra=new Quebra(b.bolsa);
        t.onEachTick(()->{
            if (t.getTick()<5) return;
            if (t.getTick()==5) {
                n.setBlockAndUpdate(p,Blocks.WATER.defaultBlockState());
                t.assertTrue(Vedacao.tapar(b.bolsa,p),"Não tapou");
                n.setBlockAndUpdate(p,Blocks.GRASS_BLOCK.defaultBlockState());
                t.assertTrue(b.bolsa.ponte(p) && b.bolsa.barreiras.get(p)==Blocks.DIRT,"Perdeu a origem");
                t.assertTrue(!Mochila.mesmoMaterial(n,p,Blocks.COBBLESTONE),"Identificou grama como pedra");
            }
            t.assertTrue(Vedacao.recolher(b.bolsa,quebra),"Não reconheceu a barreira");
            if (!n.getBlockState(p).isAir()) return;
            t.assertTrue(b.bolsa.countItem(Items.DIRT)==1 && !b.bolsa.ponte(p),"Saldo incorreto");
            System.out.println("APOIO_OK barreira com grama");
            b.remover();
            t.succeed();
        });
    }
}
