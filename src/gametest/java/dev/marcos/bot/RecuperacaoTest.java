package dev.marcos.bot;

import java.util.HashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class RecuperacaoTest {
    private enum Caso { DESVIO, PASSAGEM, REPARO, AGUA, VOO, DESLIGADO, FERRAMENTA, OBSTRUIDA, SEM_POUSO }

    @GameTest(maxTicks=1000) public void prefereDesvio(GameTestHelper t) { testar(t,Caso.DESVIO); }
    @GameTest(maxTicks=1000) public void ligaDuasMargens(GameTestHelper t) { testar(t,Caso.PASSAGEM); }
    @GameTest(maxTicks=1000) public void reparaPisoComUmBloco(GameTestHelper t) { testar(t,Caso.REPARO); }
    @GameTest(maxTicks=1000) public void vedaParaVoltar(GameTestHelper t) { testar(t,Caso.AGUA); }
    @GameTest(maxTicks=1000) public void voaPousaEMinera(GameTestHelper t) { testar(t,Caso.VOO); }
    @GameTest(maxTicks=1000) public void semVooAguardaMaterial(GameTestHelper t) { testar(t,Caso.DESLIGADO); }
    @GameTest(maxTicks=1000) public void adiaObsidianaEMineraTerra(GameTestHelper t) { testar(t,Caso.FERRAMENTA); }
    @GameTest(maxTicks=1000) public void mudaSaidaBloqueada(GameTestHelper t) { testar(t,Caso.OBSTRUIDA); }

    @GameTest(maxTicks=1000) public void resgateSomenteComPousoLivre(GameTestHelper t) { testar(t,Caso.SEM_POUSO); }

    private void testar(GameTestHelper t,Caso caso) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,2,1,2);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,1,1,1);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.aparencia(Aparencia.STEVE);
        b.vooHabilitado(caso!=Caso.DESLIGADO);
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        int cx=mob.getBlockX()>>4;
        var canto=Escavar.canto(cx+Math.floorMod(caso.ordinal()-cx,Caso.values().length),(mob.getBlockZ()>>4)+4);
        int y=n.getMaxY()-86;
        var entrada=canto.offset(-1,y,0);
        var inicio=entrada.east(caso==Caso.PASSAGEM?4:2);
        var piso=entrada.east().below();
        var alvo=entrada.east().south();
        var terra=inicio.east(2);
        var blocos=new HashSet<BlockPos>();
        java.util.function.BiConsumer<BlockPos,Block> por=(pos,bloco)->{
            n.setBlockAndUpdate(pos,bloco.defaultBlockState());
            blocos.add(pos);
        };
        b.bolsa.regioes.acompanhar(n,inicio);
        por.accept(entrada.below(),Blocks.BEDROCK);
        por.accept(inicio.below(),Blocks.BEDROCK);
        por.accept(alvo,caso==Caso.FERRAMENTA?Blocks.OBSIDIAN:Blocks.IRON_ORE);
        var destino=entrada;
        if (caso==Caso.DESVIO || caso==Caso.OBSTRUIDA) {
            for (int i=0;i<=2;i++) por.accept(entrada.east(i).north().below(),Blocks.BEDROCK);
            if (caso==Caso.OBSTRUIDA) {
                por.accept(entrada,Blocks.BEDROCK);
                por.accept(entrada.above(),Blocks.BEDROCK);
                destino=entrada.east().north();
            }
        } else if (caso==Caso.AGUA) {
            por.accept(piso.below(),Blocks.BEDROCK);
            por.accept(piso.north(),Blocks.BEDROCK);
            por.accept(piso.south(),Blocks.BEDROCK);
            por.accept(piso,Blocks.WATER);
        } else if (caso==Caso.FERRAMENTA) {
            por.accept(piso,Blocks.BEDROCK);
            por.accept(terra,Blocks.DIRT);
        }
        boolean resgate=caso==Caso.VOO || caso==Caso.SEM_POUSO;
        if (caso==Caso.SEM_POUSO) {
            por.accept(entrada.east().above(),Blocks.BEDROCK);
            por.accept(entrada.above(2),Blocks.BEDROCK);
        }
        if (!resgate && caso!=Caso.DESLIGADO)
            b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,3),true);
        else b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,3)); // carga reservada
        mob.snapTo(inicio.getX()+.5,y,inicio.getZ()+.5,0,0);
        dono.snapTo(destino.getX()-.5,y,destino.getZ()+.5,0,0);
        dono.setNoGravity(true);
        var salvo=new CompoundTag();
        new Escavar(b.bolsa,canto,y-1).salvar(salvo);
        salvo.putInt("camada",y);
        salvo.putLong("saidaPe",entrada.asLong());
        salvo.putInt("escada",15); // A passagem de teste não ocupa a escada.
        b.iniciar(Escavar.restaurar(b.bolsa,salvo));
        float vida=mob.getHealth();
        boolean[] voou={false},construiu={false},retomou={false},adiou={false};
        int[] ferro={0};
        t.onEachTick(()->{
            if (t.getTick()<8) return;
            if (caso==Caso.DESVIO && t.getTick()==8) {
                // Simule a recusa do primeiro passo em uma rede ainda ligada.
                var rota=new Caminho(n,canto,entrada);
                var volta=rota.buscar(entrada,null,null).keySet();
                var teste=new Escavar(b.bolsa,canto,y-1);
                var acao=new Recuperacao(b.bolsa).resolver(teste,rota,java.util.Map.of(inicio,inicio),volta,
                    p->Escavar.contem(canto,p),new Ponte(b.bolsa));
                t.assertTrue(volta.contains(inicio) && acao==Recuperacao.Acao.FALHOU
                    && n.getBlockState(piso).isAir() && Ponte.blocos(b.bolsa)==3,
                    "Não gaste blocos quando as margens já estão ligadas.");
            }
            var antes=n.getBlockState(alvo);
            boolean noAr=b.vooAtivo();
            b.tick(dono,item->{ if (item.is(Items.RAW_IRON)) ferro[0]+=item.getCount(); },s->{});
            String msg=caso+" "+b.status()+" "+mob.position()+" tick "+t.getTick();
            t.assertTrue(t.getTick()<980 && vida==mob.getHealth() && !mob.isInWater() && !mob.isInLava()
                && n.getBlockState(entrada.below()).is(Blocks.BEDROCK),msg);
            if (noAr || b.vooAtivo()) t.assertTrue(n.getBlockState(alvo)==antes,msg);
            if (b.vooAtivo()) {
                t.assertTrue(resgate && b.aparencia()==Aparencia.PAPAGAIO && mob.isNoGravity(),msg);
                voou[0]=true;
            }
            if (antes!=n.getBlockState(alvo)) t.assertTrue(!mob.isNoGravity() && mob.onGround()
                && b.aparencia()==Aparencia.STEVE,msg);
            if (caso==Caso.FERRAMENTA && n.getBlockState(terra).isAir()) t.assertTrue(adiou[0],msg);
            adiou[0]|=b.status().contains("Adiado");
            if (n.getBlockState(piso).is(Blocks.COBBLESTONE)) {
                if (caso==Caso.PASSAGEM && !construiu[0])
                    t.assertTrue(n.getBlockState(piso.east()).is(Blocks.COBBLESTONE)
                        && n.getBlockState(piso.east(2)).is(Blocks.COBBLESTONE),msg);
                construiu[0]=true;
            }
            if (b.pausado()) {
                t.assertTrue(!retomou[0] && (caso==Caso.DESLIGADO || caso==Caso.FERRAMENTA || caso==Caso.SEM_POUSO),msg);
                if (caso==Caso.SEM_POUSO) {
                    t.assertTrue(!voou[0] && !construiu[0] && mob.onGround() && !mob.isNoGravity()
                        && n.getBlockState(alvo).is(Blocks.IRON_ORE),msg);
                    n.removeBlock(entrada.east().above(),false);
                } else if (caso==Caso.DESLIGADO) {
                    t.assertTrue(!voou[0] && !construiu[0] && n.getBlockState(alvo).is(Blocks.IRON_ORE)
                        && b.bolsa.countItem(Items.COBBLESTONE)==3,msg);
                    b.bolsa.setItem(7,new ItemStack(Items.COBBLESTONE));
                } else {
                    t.assertTrue(adiou[0] && n.getBlockState(terra).isAir() && n.getBlockState(alvo).is(Blocks.OBSIDIAN),msg);
                    b.bolsa.setItem(7,new ItemStack(Items.DIAMOND_PICKAXE));
                }
                t.assertTrue(b.continuar(),msg);
                retomou[0]=true;
                return;
            }
            if (b.ocupado()) return;
            boolean obra=caso==Caso.PASSAGEM || caso==Caso.REPARO || caso==Caso.AGUA || caso==Caso.DESLIGADO;
            t.assertTrue(n.getBlockState(alvo).isAir() && (caso==Caso.FERRAMENTA || ferro[0]==1)
                && resgate==voou[0] && construiu[0]==obra && mob.onGround() && !mob.isNoGravity()
                && (caso==Caso.DESLIGADO || caso==Caso.FERRAMENTA || caso==Caso.SEM_POUSO)==retomou[0],msg);
            System.out.println("RECUPERA_OK "+msg);
            b.remover();
            dono.discard();
            for (var p:blocos) n.removeBlock(p,false);
            t.succeed();
        });
    }
}
