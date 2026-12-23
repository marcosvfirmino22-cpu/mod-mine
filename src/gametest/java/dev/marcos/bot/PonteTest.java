package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class PonteTest {
    @GameTest(maxTicks=800) public void sobreAbismo(GameTestHelper t) { atravessar(t,Blocks.AIR,false,false); }
    @GameTest(maxTicks=800) public void sobreLava(GameTestHelper t) { atravessar(t,Blocks.LAVA,false,false); }
    @GameTest(maxTicks=800) public void sobreAgua(GameTestHelper t) { atravessar(t,Blocks.WATER,false,false); }
    @GameTest(maxTicks=800) public void faltarERetomar(GameTestHelper t) { atravessar(t,Blocks.AIR,true,false); }
    @GameTest(maxTicks=800) public void prefereDesvio(GameTestHelper t) { atravessar(t,Blocks.AIR,false,true); }

    private static void atravessar(GameTestHelper t,Block fluido,boolean curto,boolean desvio) {
        // Estrutura de teste de 8x8. O minério está a seis blocos, a sete de altura do chão.
        int y=7;
        for (int x=0;x<8;x++) {
            if (x<=1 || x>=6) t.setBlock(x,y,3,Blocks.STONE);
            else if (fluido!=Blocks.AIR) {
                t.setBlock(x,y-1,3,Blocks.STONE);
                t.setBlock(x,y,2,Blocks.GLASS);
                t.setBlock(x,y,4,Blocks.GLASS);
                for(int h=1;h<=3;h++) {t.setBlock(x,y+h,2,Blocks.GLASS);t.setBlock(x,y+h,4,Blocks.GLASS);}
                t.setBlock(x,y,3,fluido);
            }
            if (desvio) t.setBlock(x,y,4,Blocks.STONE);
        }
        t.setBlock(7,y+1,3,Blocks.IRON_ORE);
        t.setBlock(0,y+1,2,Blocks.BARREL);
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var inicio=mob.blockPosition();
        var bau=t.absolutePos(new BlockPos(0,y+1,2));
        b.marcarBau(bau);
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(1,new ItemStack(Items.SAND,8));
        b.bolsa.setItem(2,new ItemStack(Items.COBBLESTONE,curto?3:8));
        b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,2));
        b.iniciar(Pedido.ler(b.bolsa,"FERRO:1"));
        boolean[] retomou={false};
        float vida=mob.getHealth();
        var dono=t.spawn(EntityTypes.ARMOR_STAND,0,y+1,4);
        t.onEachTick(()->{
            b.tick(dono,s->{},s->{});
            String msg=b.status()+" em "+mob.blockPosition()+" tempo "+t.getTick();
            t.assertTrue(!mob.isNoGravity() && mob.getY()>=inicio.getY()-0.01 && mob.getHealth()==vida
                && !mob.isInLava() && !mob.isInWater(),"Queda ou dano • "+msg);
            if (b.status().contains("Pausa")) {
                t.assertTrue(curto && !retomou[0] && b.status().contains("faltam 1") && b.bolsa.getItem(2).getCount()==5,msg);
                b.bolsa.setItem(3,new ItemStack(Items.DIRT,1));
                retomou[0]=b.continuar();
                return;
            }
            if (!b.ocupado()) {
                int custo=desvio ? 0 : fluido==Blocks.AIR ? 4 : 5;
                var caixa=Deposito.abrir(b.bolsa,bau);
                t.assertTrue(caixa.countItem(Items.RAW_IRON)==1 && caixa.countItem(Items.COBBLESTONE)==2,msg);
                t.assertTrue(b.bolsa.getItem(2).getCount()==(curto?0:8-custo)
                    && b.bolsa.getItem(1).getCount()==8 && b.bolsa.getItem(3).isEmpty() && curto==retomou[0],msg);
                for (int x=2;x<=5;x++) {
                    if (fluido!=Blocks.AIR) t.assertBlockPresent(fluido,new BlockPos(x,y,3));
                    var bloco=n.getBlockState(t.absolutePos(new BlockPos(x,y+(fluido==Blocks.AIR?0:1),3)));
                    t.assertTrue(desvio ? bloco.isAir() : bloco.is(Blocks.COBBLESTONE)||bloco.is(Blocks.DIRT),msg);
                }
                System.out.println("PONTE_OK "+fluido+" blocos "+custo+" retomou "+retomou[0]);
                b.remover();
                t.succeed();
            } else if (t.getTick()>730) t.assertTrue(false,msg);
        });
    }
}
