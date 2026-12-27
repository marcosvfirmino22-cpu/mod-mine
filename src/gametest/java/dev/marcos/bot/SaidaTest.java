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

public class SaidaTest {
    private enum Caso { RETOMAR, DENTRO, DEPOSITO, BLOQUEADA, DESCIDA, RESERVA, MUDANCA, CONECTADA }

    @GameTest(maxTicks=800) public void continuarNaBordaInferior(GameTestHelper t) { testar(t,Caso.RETOMAR); }
    @GameTest(maxTicks=800) public void saidaMaisBaixaAoMinerar(GameTestHelper t) { testar(t,Caso.DENTRO); }
    @GameTest(maxTicks=800) public void voltaDeForaSemSubir(GameTestHelper t) { testar(t,Caso.DEPOSITO); }
    @GameTest(maxTicks=800) public void entradaAntigaObstruida(GameTestHelper t) { testar(t,Caso.BLOQUEADA); }
    @GameTest(maxTicks=800) public void constroiDoisDegraus(GameTestHelper t) { testar(t,Caso.DESCIDA); }
    @GameTest(maxTicks=800) public void escadaRespeitaCarga(GameTestHelper t) { testar(t,Caso.RESERVA); }
    @GameTest(maxTicks=800) public void trocaNaHoraDeVoltar(GameTestHelper t) { testar(t,Caso.MUDANCA); }

    @GameTest(maxTicks=800) public void dispensaSubidaMesmoComEscadaInteira(GameTestHelper t) { testar(t,Caso.CONECTADA); }

    @GameTest public void preservaEspiralDasVersoesAnteriores(GameTestHelper t) {
        var canto=Escavar.canto(-1,-3);
        var antiga=new BlockPos(-1,-3,-49);
        var escada=new EscadaLavra(canto);
        var salvo=new CompoundTag();
        salvo.putInt("escada",15);
        escada.restaurar(salvo,antiga,-64,320);
        var anterior=escada.piso(-6);
        t.assertTrue(escada.indice(antiga)==15 && anterior.equals(new BlockPos(-1,-6,-47)),"Posição antiga incorreta.");
        escada.iniciar(new BlockPos(-6,-15,-49),-15);
        escada.salvar(salvo);
        var outra=new EscadaLavra(canto);
        outra.restaurar(salvo,new BlockPos(-6,-15,-49),-64,320);
        t.assertTrue(outra.reservado(anterior) && outra.reservado(new BlockPos(-6,-17,-48))
            && outra.reservado(new BlockPos(-5,-18,-48)),"Mover a saída deslocou os degraus.");
        t.succeed();
    }

    @GameTest(maxTicks=500) public void trocaAntesDeCortarUltimoApoio(GameTestHelper t) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,2,1,2);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.setSeguindo(false);
        var bolsa=bot.bolsa;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        var canto=Escavar.canto(mob.getBlockX()>>4,(mob.getBlockZ()>>4)+4);
        var de=canto.offset(5,145,0);
        var alvo=de.west().below();
        var antiga=de.west().north();
        var nova=de.east().north();
        bolsa.regioes.acompanhar(n,de);
        var bases=java.util.List.of(antiga.below(),nova.below(),de.below(),de.east().below());
        for (var p:bases) n.setBlockAndUpdate(p,Blocks.BEDROCK.defaultBlockState());
        n.setBlockAndUpdate(alvo,Blocks.IRON_ORE.defaultBlockState());
        mob.snapTo(de.getX()+.5,de.getY(),de.getZ()+.5,0,0);
        var salvo=new CompoundTag();
        new Escavar(bolsa,canto,alvo.getY()).salvar(salvo);
        salvo.putInt("camada",alvo.getY());
        salvo.putLong("saidaPe",antiga.asLong());
        salvo.putInt("escada",4);
        var tarefa=Escavar.restaurar(bolsa,salvo);
        var rede=new Caminho(n,canto,antiga);
        t.assertTrue(rede.voltarPossivel(de,null) && !rede.voltarPossivel(de,alvo),"Cenário sem apoio crítico.");
        boolean[] trocou={false};
        t.onEachTick(()->{
            if (t.getTick()<8) return;
            bolsa.regioes.acompanhar(n,mob.blockPosition());
            var estado=tarefa.tick();
            tarefa.salvar(salvo);
            var msg=tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position();
            t.assertTrue(!mob.isNoGravity() && estado!=Trabalho.Estado.PAUSADO,msg);
            if (n.getBlockState(alvo).is(Blocks.IRON_ORE)) {
                trocou[0]|=salvo.getLongOr("saidaPe",0)==nova.asLong();
                t.assertTrue(mob.blockPosition().equals(de),msg);
            } else t.assertTrue(trocou[0],msg);
            if (estado!=Trabalho.Estado.TERMINOU) return;
            t.assertTrue(mob.blockPosition().equals(nova) && bolsa.countItem(Items.RAW_IRON)==1,msg);
            System.out.println("SAIDA_OK APOIO "+msg);
            bot.remover();
            for (var p:bases) n.removeBlock(p,false);
            t.succeed();
        });
    }

    private void testar(GameTestHelper t,Caso caso) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,2,1,2);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.setSeguindo(false);
        var bolsa=bot.bolsa;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        boolean escada=caso==Caso.DESCIDA || caso==Caso.RESERVA;
        if (escada) bolsa.guardar(new ItemStack(Items.COBBLESTONE,2),caso==Caso.DESCIDA);
        int cx=mob.getBlockX()>>4;
        var canto=Escavar.canto(cx+Math.floorMod(caso.ordinal()-cx,Caso.values().length),(mob.getBlockZ()>>4)+4);
        // A entrada antiga tem a posição local e altura de (-1,-3,-49) na chunk (-1,-3).
        var antiga=canto.offset(15,-3,-1);
        int y=escada?175:-15;
        int x=caso==Caso.CONECTADA?3:10;
        var saida=escada?canto.offset(-1,y,0):canto.offset(x,y,-1);
        var dentro=saida.south();
        var inicio=switch (caso) {
            case DEPOSITO -> saida.north(5);
            case DENTRO, BLOQUEADA, MUDANCA, CONECTADA -> dentro;
            default -> saida;
        };
        var primeiro=saida.east().below(2);
        var segundo=primeiro.east().below();
        var alvo=escada?primeiro.south():dentro.south();
        var fundo=escada?y-4:y-1;
        var obra=new HashSet<BlockPos>();
        java.util.function.BiConsumer<BlockPos,Block> por=(p,b)->{
            n.setBlockAndUpdate(p,b.defaultBlockState());
            obra.add(p);
        };
        bolsa.regioes.acompanhar(n,inicio);
        por.accept(saida.below(),Blocks.BEDROCK);
        if (escada) {
            por.accept(primeiro.below(),Blocks.BEDROCK);
            por.accept(segundo.below(),Blocks.BEDROCK);
            if (caso==Caso.DESCIDA) por.accept(segundo.east(),Blocks.GOLD_ORE);
        } else {
            // O mundo plano do GameTest tem rocha em Y negativo. Escave
            // primeiro os corredores do cenário, inclusive o espaço da cabeça.
            for (var p:java.util.List.of(antiga,saida,dentro,alvo,dentro.west(),saida.west().below()))
                for (int h=0;h<3;h++) por.accept(p.above(h),Blocks.AIR);
            por.accept(antiga.below(),Blocks.BEDROCK);
            por.accept(dentro.below(),Blocks.BEDROCK);
            por.accept(alvo.below(),Blocks.BEDROCK);
            if (caso==Caso.BLOQUEADA) por.accept(antiga,Blocks.BEDROCK);
            if (caso==Caso.CONECTADA) {
                for (int i=1;i<=12;i++) {
                    var pe=saida.east(i).above(i);
                    por.accept(pe.below(),Blocks.BEDROCK);
                    for (int h=0;h<3;h++) por.accept(pe.above(h),Blocks.AIR);
                }
                t.assertTrue(new Caminho(n,canto,antiga).voltarPossivel(inicio,null),
                    "A saída superior deve estar alcançável neste cenário.");
            }
            if (caso==Caso.DEPOSITO) for (int i=1;i<=5;i++) {
                por.accept(saida.north(i).below(),Blocks.BEDROCK);
                for (int h=0;h<3;h++) por.accept(saida.north(i).above(h),Blocks.AIR);
            }
            if (caso==Caso.MUDANCA) por.accept(dentro.west().below(),Blocks.BEDROCK);
        }
        por.accept(alvo,Blocks.IRON_ORE);
        mob.snapTo(inicio.getX()+.5,inicio.getY(),inicio.getZ()+.5,0,0);
        var salvo=new CompoundTag();
        new Escavar(bolsa,canto,fundo).salvar(salvo);
        salvo.putInt("camada",alvo.getY());
        if (!escada) {
            // Só resta a coluna do minério nesta passagem.
            var fechadas=new java.util.BitSet(256);
            fechadas.set(0,256);
            fechadas.clear(x+16);
            salvo.putLongArray("fechadas",fechadas.toLongArray());
            t.assertTrue(Caminho.seguro(n,inicio) && Caminho.seguro(n,saida),"Corredor de teste obstruído.");
        }
        salvo.putLong("saidaPe",(escada || caso==Caso.MUDANCA?saida:antiga).asLong());
        salvo.putInt("escada",escada?0:caso==Caso.MUDANCA?10:15);
        var tarefas=new Escavar[]{Escavar.restaurar(bolsa,salvo)};
        tarefas[0].retomar();
        float vida=mob.getHealth();
        boolean[] mudou={false},salvou={false};
        t.onEachTick(()->{
            if (t.getTick()<8) return;
            bolsa.regioes.acompanhar(n,mob.blockPosition());
            // A checagem de saidaPe deve ocorrer na primeira decisão, não
            // durante a espera assíncrona pelas bordas ou pela física.
            if (caso==Caso.RETOMAR && !salvou[0]) {
                t.assertTrue(t.getTick()<400 && mob.blockPosition().equals(inicio),"Não assentou na borda inferior.");
                if (!mob.onGround() || !bolsa.regioes.consultar(n,new net.minecraft.world.level.ChunkPos(
                        canto.getX()>>4,canto.getZ()>>4))) return;
            }
            var tarefa=tarefas[0];
            var estado=tarefa.tick();
            String msg=caso+" "+tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position()+" tick "+t.getTick();
            t.assertTrue(t.getTick()<780 && estado!=Trabalho.Estado.PAUSADO && !mob.isNoGravity()
                && mob.getHealth()==vida && (escada || mob.getY()<=y+.01),msg);
            if (caso==Caso.MUDANCA && !mudou[0] && n.getBlockState(alvo).isAir()) {
                por.accept(saida,Blocks.BEDROCK);
                por.accept(saida.above(),Blocks.BEDROCK);
                por.accept(saida.west().below(2),Blocks.BEDROCK);
                mudou[0]=true;
            }
            if (!salvou[0] && (caso==Caso.RETOMAR || caso==Caso.DESCIDA && n.getBlockState(primeiro).is(Blocks.COBBLESTONE))) {
                var copia=new CompoundTag();
                tarefa.salvar(copia);
                t.assertTrue(copia.getLongOr("saidaPe",0)==saida.asLong(),msg);
                tarefa.cancelar();
                tarefas[0]=Escavar.restaurar(bolsa,copia);
                tarefas[0].retomar();
                salvou[0]=true;
                return;
            }
            if (estado!=Trabalho.Estado.TERMINOU) return;
            var chegada=caso==Caso.MUDANCA?saida.west().below():saida;
            t.assertTrue(mob.blockPosition().equals(chegada) && mob.onGround() && bolsa.countItem(Items.RAW_IRON)==1,msg);
            if (caso==Caso.DESCIDA) {
                t.assertTrue(salvou[0] && n.getBlockState(primeiro).is(Blocks.COBBLESTONE)
                    && n.getBlockState(segundo).is(Blocks.COBBLESTONE) && bolsa.countItem(Items.COBBLESTONE)==0
                    && bolsa.countItem(Items.RAW_GOLD)==1,msg);
                obra.add(primeiro);
                obra.add(segundo);
            } else if (caso==Caso.RESERVA) {
                t.assertTrue(n.getBlockState(primeiro).isAir() && bolsa.countItem(Items.COBBLESTONE)==2,msg);
            } else t.assertTrue(n.getBlockState(antiga.below()).is(Blocks.BEDROCK),msg);
            System.out.println("SAIDA_OK "+msg);
            bot.remover();
            for (var p:obra) n.removeBlock(p,false);
            t.succeed();
        });
    }
}
