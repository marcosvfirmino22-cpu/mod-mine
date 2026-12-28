package dev.marcos.bot;

import java.util.HashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class MemoriaTest {
    @GameTest(maxTicks=1300) public void mesmaEntradaDepoisDoBau(GameTestHelper t) { deposito(t,false); }
    @GameTest(maxTicks=1300) public void reparaDepoisDeSalvar(GameTestHelper t) { deposito(t,true); }

    private void deposito(GameTestHelper t,boolean quebrar) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,1,1,2);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.setSeguindo(false);
        b.vooHabilitado(false);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,4,1,4);
        int cx=mob.getBlockX()>>4;
        var canto=Escavar.canto(cx+Math.floorMod((quebrar?3:0)-cx,8),(mob.getBlockZ()>>4)+26);
        var entrada=canto.offset(8,67,16);
        var baixa=canto.offset(6,64,16);
        var bau=entrada.east(7);
        var alvo=canto.offset(6,61,14);
        var escada=new BlockPos[]{canto.offset(8,65,15),canto.offset(7,64,15),canto.offset(6,63,15)};
        var obra=new HashSet<BlockPos>();
        b.bolsa.regioes.acompanhar(n,entrada);
        for (int i=0;i<=7;i++) obra.add(entrada.east(i).below());
        obra.add(baixa.below());
        for (var p:escada) obra.add(p.below());
        for (var p:obra) n.setBlockAndUpdate(p,Blocks.BEDROCK.defaultBlockState());
        for (var p:escada) {
            n.setBlockAndUpdate(p,Blocks.DIRT.defaultBlockState());
            obra.add(p);
        }
        n.setBlockAndUpdate(alvo,Blocks.IRON_ORE.defaultBlockState());
        n.setBlockAndUpdate(bau,Blocks.CHEST.defaultBlockState());
        b.marcarBau(bau);
        b.bolsa.setItem(Mochila.MAO,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,3));
        b.bolsa.guardar(new ItemStack(Items.RAW_IRON,64));
        for (int i=0;i<36;i++) if (b.bolsa.getItem(i).isEmpty()) b.bolsa.setItem(i,new ItemStack(Items.GLASS,64));
        mob.snapTo(entrada.getX()+0.5,67,entrada.getZ()+0.5,0,0);
        b.iniciar(new Escavar(b.bolsa,canto,61));
        var caixa=Deposito.abrir(b.bolsa,bau);
        boolean[] entregou={false};
        int[] passou={0};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            if (t.getTick()<6) return;
            b.tick(dono,s->t.assertTrue(false,"Não entregou no baú"),s->{});
            var de=mob.blockPosition();
            String msg=b.status()+" "+mob.position()+" tick="+t.getTick()+" passou="+passou[0];
            t.assertTrue(!b.pausado() && !mob.isNoGravity() && mob.getHealth()==vida
                && !de.equals(baixa) && !msg.contains("Ponte ") && t.getTick()<1270,msg);
            if (!entregou[0] && caixa.countItem(Items.RAW_IRON)==64) {
                var salvo=b.salvar();
                var trilha=salvo.getLongArray("trilhaLavra").orElseThrow();
                t.assertTrue(salvo.getLongOr("entradaPrincipal",0)==entrada.asLong() && trilha.length>=4
                    && trilha[0]==entrada.asLong() && salvo.getBooleanOr("retornoLavra",false),msg);
                for (int i=0;i<3;i++) t.assertTrue(trilha[i+1]==escada[i].above().asLong(),msg);
                entregou[0]=true;
                if (quebrar) {
                    n.removeBlock(escada[1],false);
                    b.carregar(salvo);
                    t.assertTrue(b.continuar(),msg);
                }
            }
            if (entregou[0] && mob.onGround()) {
                if (passou[0]==0 && de.equals(entrada)) passou[0]++;
                else if (passou[0]>0 && passou[0]<4 && de.equals(escada[passou[0]-1].above())) passou[0]++;
            }
            if (b.ocupado()) return;
            t.assertTrue(passou[0]==4 && caixa.countItem(Items.RAW_IRON)==65 && n.getBlockState(alvo).isAir()
                && Ponte.blocos(b.bolsa)==(quebrar?2:3)
                && n.getBlockState(escada[1]).is(quebrar?Blocks.COBBLESTONE:Blocks.DIRT),msg);
            System.out.println("MEMORIA_OK baú, três degraus, reparo="+quebrar+" "+msg);
            caixa.clearContent();
            b.remover();
            n.removeBlock(bau,false);
            for (var p:obra) n.removeBlock(p,false);
            t.succeed();
        });
    }

    @GameTest(maxTicks=750) public void recuperaEntradaDa0184(GameTestHelper t) { entradaAntiga(t,false); }
    @GameTest(maxTicks=750) public void desviaSemEsquecerPrincipal(GameTestHelper t) { entradaAntiga(t,true); }

    private void entradaAntiga(GameTestHelper t,boolean obstruida) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,1,1,2);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        b.setSeguindo(false);
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        int cx=mob.getBlockX()>>4;
        var canto=Escavar.canto(cx+Math.floorMod((obstruida?4:1)-cx,8),(mob.getBlockZ()>>4)+31);
        // Posição local do alerta em -177, 67, -112 na borda sul.
        var antiga=canto.offset(15,67,16);
        var entrada=antiga.west(7);
        var escada=entrada.north().below(2);
        var alvo=escada.north().below(2);
        b.bolsa.regioes.acompanhar(n,entrada);
        var obra=new HashSet<BlockPos>();
        for (int i=0;i<=7;i++) obra.add(entrada.east(i).below());
        for (var p:obra) n.setBlockAndUpdate(p,Blocks.BEDROCK.defaultBlockState());
        n.setBlockAndUpdate(escada,Blocks.GRASS_BLOCK.defaultBlockState());
        n.setBlockAndUpdate(alvo,Blocks.IRON_ORE.defaultBlockState());
        mob.snapTo(antiga.getX()+0.5,67,antiga.getZ()+0.5,0,0);
        var salvo=new CompoundTag();
        new Escavar(b.bolsa,canto,63).salvar(salvo);
        salvo.putInt("camada",63);
        salvo.putLong("saidaPe",antiga.asLong());
        salvo.putLongArray("lancesEscada",new long[]{escada.asLong()});
        if (obstruida) {
            salvo.putLong("entradaPrincipal",entrada.asLong());
            n.setBlockAndUpdate(entrada,Blocks.CHEST.defaultBlockState());
            n.setBlockAndUpdate(escada.east(),Blocks.BEDROCK.defaultBlockState());
            obra.add(escada.east());
        }
        var tarefa=Escavar.restaurar(b.bolsa,salvo);
        tarefa.retomar();
        boolean[] passou={false};
        t.onEachTick(()->{
            if (t.getTick()<6) return;
            b.bolsa.regioes.acompanhar(n,mob.blockPosition());
            var r=tarefa.tick();
            var msg=tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position();
            t.assertTrue(!mob.isNoGravity() && r!=Trabalho.Estado.PAUSADO && t.getTick()<720,msg);
            passou[0]|=mob.blockPosition().equals(entrada) && mob.onGround();
            if (r!=Trabalho.Estado.TERMINOU) return;
            var fim=new CompoundTag();
            tarefa.salvar(fim);
            t.assertTrue(fim.getLongOr("entradaPrincipal",0)==entrada.asLong()
                && (obstruida?n.getBlockState(entrada).is(Blocks.CHEST) && !passou[0]:passou[0] && mob.blockPosition().equals(entrada))
                && b.bolsa.countItem(Items.RAW_IRON)==1,msg);
            System.out.println("MEMORIA_OK entrada antiga obstruída="+obstruida+" "+msg);
            b.remover();
            n.removeBlock(escada,false);
            if (obstruida) n.removeBlock(entrada,false);
            for (var p:obra) n.removeBlock(p,false);
            t.succeed();
        });
    }

    @GameTest(maxTicks=400) public void atalhoNaoMudaEscada(GameTestHelper t) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,1,1,2);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        b.setSeguindo(false);
        int cx=mob.getBlockX()>>4;
        var canto=Escavar.canto(cx+Math.floorMod(6-cx,8),(mob.getBlockZ()>>4)+26);
        var principal=canto.offset(8,67,16);
        var de=canto.offset(9,64,14);
        var atalho=canto.offset(9,66,16);
        b.bolsa.regioes.acompanhar(n,de);
        var escada=new EscadaLavra(canto);
        escada.iniciar(principal,67);
        var memoria=new MemoriaLavra(canto,escada);
        memoria.fixar(principal);
        var pisos=new HashSet<BlockPos>();
        pisos.add(principal.below());
        pisos.add(atalho.below());
        pisos.add(atalho.north().below(2));
        for (int i=0;i<3;i++) pisos.add(escada.piso(65-i));
        for (int i=6;i<=9;i++) pisos.add(canto.offset(i,63,14));
        for (var p:pisos) n.setBlockAndUpdate(p,Blocks.BEDROCK.defaultBlockState());
        mob.snapTo(de.getX()+0.5,64,de.getZ()+0.5,0,0);
        var rota=new Caminho(n,canto,principal);
        int[] visitou={0};
        t.onEachTick(()->{
            if (t.getTick()<6 || !mob.onGround()) return;
            var pos=mob.blockPosition();
            t.assertTrue(!pos.equals(atalho) && !mob.isNoGravity(),"Largou a escada por um atalho");
            if (visitou[0]<3 && pos.equals(escada.piso(63+visitou[0]).above())) visitou[0]++;
            if (pos.equals(principal)) {
                t.assertTrue(visitou[0]==3,"Pulou degraus na volta. Visitados "+visitou[0]);
                var baixo=escada.piso(63).above();
                t.assertTrue(baixo.equals(memoria.degrauPrincipal(mob,rota.buscar(pos,null,null),64)),"Mudou a descida");
                n.setBlockAndUpdate(escada.piso(64).above(),Blocks.CHEST.defaultBlockState());
                var mapa=rota.buscar(de,null,null);
                t.assertTrue(atalho.equals(memoria.preferirSubida(mob,mapa,principal).get(principal))
                    && memoria.degrauPrincipal(mob,mapa,64)==null && memoria.entrada().equals(principal),
                    "Ignorou o obstáculo ou esqueceu o acesso");
                n.removeBlock(escada.piso(64).above(),false);
                b.remover();
                for (var p:pisos) n.removeBlock(p,false);
                System.out.println("MEMORIA_OK atalho curto e escada obstruída");
                t.succeed();
                return;
            }
            if (!mob.getNavigation().isDone()) return;
            var mapa=rota.buscar(pos,null,null);
            if (pos.equals(de)) t.assertTrue(atalho.equals(mapa.get(principal)),"O atalho deveria ser mais curto");
            var selecao=memoria.preferirSubida(mob,mapa,principal);
            if (pos.equals(de)) for (int i=0;i<3;i++) {
                var acima=i==0?principal:escada.piso(66-i).above();
                t.assertTrue(escada.piso(65-i).above().equals(selecao.get(acima)),"Plano de subida incompleto em "+acima);
            }
            t.assertTrue(Caminho.andar(mob,selecao,principal),"Não iniciou a subida");
        });
    }
}
