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

public class MargemTest {
    private enum Caso { AGUA, LAVA, LATERAL, VAZAMENTO, VAO, PROTEGIDA, MUDANCA }

    @GameTest(maxTicks=1200) public void aguaSobPedra(GameTestHelper t) { margem(t,Caso.AGUA); }
    @GameTest(maxTicks=1200) public void lavaSobPedra(GameTestHelper t) { margem(t,Caso.LAVA); }
    @GameTest(maxTicks=1200) public void janelaNaLateral(GameTestHelper t) { margem(t,Caso.LATERAL); }
    @GameTest(maxTicks=1200) public void preservaParedeDaLava(GameTestHelper t) { margem(t,Caso.VAZAMENTO); }
    @GameTest(maxTicks=1200) public void constroiAteAMargem(GameTestHelper t) { margem(t,Caso.VAO); }
    @GameTest(maxTicks=1200) public void preservaBau(GameTestHelper t) { margem(t,Caso.PROTEGIDA); }

    @GameTest(maxTicks=1200) public void perdeContencaoDuranteCorte(GameTestHelper t) { margem(t,Caso.MUDANCA); }

    private void margem(GameTestHelper t,Caso caso) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,2,1,2);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.setSeguindo(false);
        var bolsa=bot.bolsa;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        bolsa.guardar(new ItemStack(Items.COBBLESTONE,24),true);
        int cx=mob.getBlockX()>>4;
        var canto=Escavar.canto(cx+Math.floorMod(caso.ordinal()-cx,7),(mob.getBlockZ()>>4)+5);
        // X local 4, Z local 15 e Y 41, como em (20, 41, -113) da chunk 1, -8.
        var fonte=canto.offset(4,41,15);
        var entrada=caso==Caso.VAO ? fonte.north(16).above() : fonte.west(5).above();
        var fora=fonte.south();
        var obra=new HashSet<BlockPos>();
        java.util.function.BiConsumer<BlockPos,Block> por=(pos,bloco)->{
            n.setBlockAndUpdate(pos,bloco.defaultBlockState());
            obra.add(pos);
        };
        bolsa.regioes.acompanhar(n,entrada);
        por.accept(entrada.below(),Blocks.BEDROCK);
        por.accept(fonte.below(),Blocks.BEDROCK);
        for (var d:Direction.Plane.HORIZONTAL) por.accept(fonte.relative(d),Blocks.BEDROCK);
        if (caso!=Caso.VAO) for (int x=2;x<5;x++) por.accept(fonte.west(x),Blocks.BEDROCK);
        boolean lateral=caso==Caso.LATERAL || caso==Caso.VAZAMENTO || caso==Caso.MUDANCA;
        boolean risco=caso==Caso.VAZAMENTO || caso==Caso.PROTEGIDA || caso==Caso.MUDANCA;
        var tampa=lateral ? fonte.west() : fonte.above();
        if (lateral) {
            por.accept(fonte.above(),Blocks.BEDROCK);
            por.accept(tampa.below(),Blocks.BEDROCK);
            por.accept(tampa.south(),Blocks.BEDROCK);
            if (caso!=Caso.VAZAMENTO) por.accept(tampa.north(),Blocks.BEDROCK);
        }
        if (caso!=Caso.VAO) por.accept(tampa,caso==Caso.PROTEGIDA ? Blocks.BARREL : Blocks.STONE);
        var tipo=caso==Caso.AGUA || caso==Caso.VAO ? Blocks.WATER : Blocks.LAVA;
        por.accept(fonte,tipo);
        mob.snapTo(entrada.getX()+0.5,entrada.getY(),entrada.getZ()+0.5,0,0);
        var salvo=new CompoundTag();
        new Escavar(bolsa,canto,41).salvar(salvo);
        salvo.putInt("camada",41);
        var tarefa=Escavar.restaurar(bolsa,salvo);
        float vida=mob.getHealth();
        boolean[] mudou={false};
        boolean[] abriu={false},tapou={false},construiu={false};
        t.onEachTick(()->{
            bolsa.regioes.acompanhar(n,mob.blockPosition());
            if (t.getTick()<8) return;
            var estado=tarefa.tick();
            String msg=caso+" "+tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position()+" "+n.getBlockState(fonte)
                +" tampa "+n.getBlockState(tampa)+" saldo "+Ponte.blocos(bolsa)+" tick "+t.getTick();
            t.assertTrue(t.getTick()<1170 && mob.getHealth()==vida && !mob.isInLava() && !mob.isInWater()
                && !mob.isNoGravity() && n.getBlockState(fora).is(Blocks.BEDROCK),msg);
            abriu[0]|=tarefa.descricao().contains("Abrindo margem");
            if (caso==Caso.MUDANCA && abriu[0] && !mudou[0] && mob.getMainHandItem().is(Items.IRON_PICKAXE)) {
                n.removeBlock(tampa.north(),false);
                mudou[0]=true;
            }
            construiu[0]|=bolsa.ponte(entrada.south().below());
            if (n.getBlockState(fonte).is(Blocks.COBBLESTONE)) {
                tapou[0]=true;
                t.assertTrue(caso==Caso.VAO || !n.getBlockState(tampa).is(Blocks.STONE),msg);
            }
            if (estado==Trabalho.Estado.TRABALHANDO) return;
            if (risco) {
                t.assertTrue(caso!=Caso.MUDANCA || mudou[0],msg);
                t.assertTrue(estado==Trabalho.Estado.PAUSADO && n.getBlockState(fonte).is(tipo)
                    && n.getBlockState(tampa).is(lateral?Blocks.STONE:Blocks.BARREL) && Ponte.blocos(bolsa)==24,msg);
            } else {
                t.assertTrue(estado==Trabalho.Estado.TERMINOU && tapou[0] && n.getBlockState(fonte).isAir()
                    && mob.blockPosition().equals(entrada) && mob.onGround(),msg);
                if (caso==Caso.VAO) t.assertTrue(construiu[0] && Ponte.blocos(bolsa)==24,msg);
                else t.assertTrue(abriu[0] && n.getBlockState(tampa).isAir() && Ponte.blocos(bolsa)==25
                    && mob.getMainHandItem().getDamageValue()>=2,msg);
            }
            System.out.println("MARGEM_OK "+msg);
            bot.remover();
            n.removeBlock(fonte,false);
            for (var pos:obra) n.removeBlock(pos,false);
            t.succeed();
        });
    }
}
