package dev.marcos.bot;

import java.util.HashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class DiqueTest {
    private enum Caso { AGUA, LAVA, REAPROVEITAR, RETOMAR, DIVISA, DUAS, PAREDE }

    @GameTest(maxTicks=1200) public void barreiraAntesDaAgua(GameTestHelper t) { testar(t,Caso.AGUA); }
    @GameTest(maxTicks=1200) public void duasParedesAntesDaLava(GameTestHelper t) { testar(t,Caso.LAVA); }
    @GameTest(maxTicks=1200) public void aproveitaPedraDaParteSeca(GameTestHelper t) { testar(t,Caso.REAPROVEITAR); }
    @GameTest(maxTicks=1200) public void retomaComEstoqueAposSalvar(GameTestHelper t) { testar(t,Caso.RETOMAR); }
    @GameTest(maxTicks=1200) public void semDiqueNaOutraChunk(GameTestHelper t) { testar(t,Caso.DIVISA); }
    @GameTest(maxTicks=1200) public void vedaDuasFontes(GameTestHelper t) { testar(t,Caso.DUAS); }
    @GameTest(maxTicks=1200) public void reabreParedePropria(GameTestHelper t) { testar(t,Caso.PAREDE); }

    private void testar(GameTestHelper t,Caso caso) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,2,1,2);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.setSeguindo(false);
        var bolsa=bot.bolsa;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        int estoque=caso==Caso.RETOMAR || caso==Caso.REAPROVEITAR?1:12;
        bolsa.guardar(new ItemStack(Items.COBBLESTONE,estoque),true);
        int cx=mob.getBlockX()>>4;
        var canto=Escavar.canto(cx+Math.floorMod(caso.ordinal()-cx,6),(mob.getBlockZ()>>4)+(caso==Caso.PAREDE?39:3));
        // Mesma posição local de (-6,60,-48) na chunk (-1,-3).
        var fonte=canto.offset(10,60,0);
        var janela=fonte.west();
        var lateral=janela.south();
        var fora=janela.north();
        var seco=fonte.west(8).south();
        var segunda=fonte.west(6).south();
        var entrada=fonte.west(11).above();
        var obra=new HashSet<BlockPos>();
        java.util.function.BiConsumer<BlockPos,Block> por=(pos,bloco)->{
            n.setBlockAndUpdate(pos,bloco.defaultBlockState());
            obra.add(pos);
        };
        bolsa.regioes.acompanhar(n,entrada);
        for (int i=2;i<=11;i++) por.accept(fonte.west(i),Blocks.BEDROCK);
        for (var d:Direction.values()) por.accept(fonte.relative(d),Blocks.BEDROCK);
        por.accept(janela.below(),Blocks.BEDROCK);
        por.accept(lateral.below(),Blocks.BEDROCK);
        por.accept(fora.below(),Blocks.BEDROCK);
        if (caso!=Caso.DIVISA) por.accept(fora,Blocks.BEDROCK);
        if (caso==Caso.LAVA) {
            por.accept(janela.west().below(),Blocks.BEDROCK);
            por.accept(janela.west(),Blocks.AIR);
        }
        if (caso==Caso.REAPROVEITAR) por.accept(seco,Blocks.STONE);
        if (caso==Caso.DUAS) {
            for (var d:Direction.values()) if (d!=Direction.UP) por.accept(segunda.relative(d),Blocks.BEDROCK);
            por.accept(segunda,Blocks.WATER);
        }
        var parede=caso==Caso.PAREDE?Blocks.COBBLESTONE:Blocks.STONE;
        por.accept(janela,parede);
        if (caso==Caso.PAREDE) bolsa.barreiras.put(janela,parede);
        var tipo=caso==Caso.LAVA?Blocks.LAVA:Blocks.WATER;
        por.accept(fonte,tipo);
        mob.snapTo(entrada.getX()+0.5,entrada.getY(),entrada.getZ()+0.5,0,0);
        if (caso==Caso.AGUA) {
            var rota=new Caminho(n,canto,entrada);
            var pes=entrada.east(2);
            t.assertTrue(rota.voltarPossivel(pes,janela)
                && !rota.retornoComDique(janela,java.util.Set.of(entrada.east())).contains(pes)
                && !rota.retornoComDique(janela,java.util.Set.of(entrada.east().above())).contains(pes)
                && n.getBlockState(entrada.east()).isAir(),"A simulação deve rejeitar o único corredor bloqueado.");
        }
        var salvo=new CompoundTag();
        new Escavar(bolsa,canto,60).salvar(salvo);
        salvo.putInt("camada",60);
        var tarefas=new Escavar[]{Escavar.restaurar(bolsa,salvo)};
        float vida=mob.getHealth();
        boolean[] fechou={false},tapou={false},adiou={false},retomou={false},tapouOutra={false};
        t.onEachTick(()->{
            bolsa.regioes.acompanhar(n,mob.blockPosition());
            if (t.getTick()<8) return;
            var tarefa=tarefas[0];
            var estado=tarefa.tick();
            String msg=caso+" "+tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position()+" "+n.getBlockState(fonte)
                +" janela "+n.getBlockState(janela)+" lateral "+n.getBlockState(lateral)+" saldo "+Ponte.blocos(bolsa)+" tick "+t.getTick();
            t.assertTrue(t.getTick()<1170 && mob.getHealth()==vida && !mob.isInLava() && !mob.isInWater()
                && !mob.isNoGravity() && n.getBlockState(fora).is(caso==Caso.DIVISA?Blocks.AIR:Blocks.BEDROCK)
                && n.getFluidState(lateral).isEmpty() && n.getFluidState(janela.west()).isEmpty(),msg);
            if (caso==Caso.REAPROVEITAR && !fechou[0])
                t.assertTrue(tarefa.descricao().contains("• Y 60 até"),msg);
            adiou[0]|=tarefa.descricao().contains("Área adiada");
            if (!n.getBlockState(janela).is(parede)) t.assertTrue(fechou[0],msg);
            if (n.getBlockState(lateral).is(Blocks.COBBLESTONE)
                    && (caso!=Caso.LAVA || n.getBlockState(janela.west()).is(Blocks.COBBLESTONE))) {
                fechou[0]=true;
                if (caso==Caso.REAPROVEITAR) t.assertTrue(adiou[0] && n.getBlockState(seco).isAir(),msg);
            }
            tapou[0]|=n.getBlockState(fonte).is(Blocks.COBBLESTONE);
            tapouOutra[0]|=n.getBlockState(segunda).is(Blocks.COBBLESTONE);
            if (estado==Trabalho.Estado.TRABALHANDO) return;
            if (caso==Caso.DIVISA) {
                t.assertTrue(estado==Trabalho.Estado.PAUSADO && !fechou[0] && n.getBlockState(fonte).is(tipo)
                    && Ponte.blocos(bolsa)==estoque,msg);
            } else if (caso==Caso.RETOMAR && !retomou[0]) {
                t.assertTrue(estado==Trabalho.Estado.PAUSADO && !fechou[0] && Ponte.blocos(bolsa)==1
                    && tarefa.bloqueio().contains("2 blocos"),msg);
                tarefa.salvar(salvo);
                tarefas[0]=Escavar.restaurar(bolsa,salvo);
                bolsa.guardar(new ItemStack(Items.COBBLESTONE,1),true);
                tarefas[0].retomar();
                retomou[0]=true;
                return;
            } else {
                int esperado=estoque+1+(caso==Caso.RETOMAR || caso==Caso.REAPROVEITAR?1:0);
                t.assertTrue(estado==Trabalho.Estado.TERMINOU && tapou[0] && fechou[0] && n.getBlockState(fonte).isAir()
                    && n.getBlockState(janela).isAir() && n.getBlockState(lateral).isAir() && bolsa.barreiras.isEmpty()
                    && Ponte.blocos(bolsa)==esperado && mob.blockPosition().equals(entrada) && mob.onGround(),msg);
                if (caso==Caso.DUAS) t.assertTrue(tapouOutra[0] && n.getBlockState(segunda).isAir(),msg);
            }
            System.out.println("DIQUE_OK "+msg);
            bot.remover();
            n.removeBlock(fonte,false);
            for (var pos:obra) n.removeBlock(pos,false);
            t.succeed();
        });
    }
}
