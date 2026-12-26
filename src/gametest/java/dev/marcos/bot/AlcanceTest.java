package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class AlcanceTest {
    @GameTest(maxTicks=1100) public void ponteSemMargem(GameTestHelper t) { pedido(t,90,8,0,false); }
    @GameTest(maxTicks=1100) public void escadaSemMargem(GameTestHelper t) { pedido(t,122,8,9,false); }
    @GameTest(maxTicks=1100) public void pilarDesmontavel(GameTestHelper t) { pedido(t,154,0,10,false); }
    @GameTest(maxTicks=1100) public void reservaInsuficiente(GameTestHelper t) { pedido(t,186,8,0,true); }

    private void pedido(GameTestHelper t,int y,int dx,int dy,boolean falta) {
        t.setBlock(1,y,3,Blocks.BEDROCK);
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        b.setSeguindo(false);
        var origem=mob.blockPosition();
        var alvo=origem.offset(dx,dy,0);
        n.setBlockAndUpdate(alvo,Blocks.DIAMOND_ORE.defaultBlockState());
        var bolsa=b.bolsa;
        bolsa.cavar=false;
        bolsa.raio=32;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        bolsa.guardar(new ItemStack(Items.COBBLESTONE,10));
        bolsa.guardar(new ItemStack(Items.COBBLESTONE,falta?1:18),true);
        var tarefa=Pedido.ler(bolsa,"DIAMANTE:1");
        boolean[] viu={false},retomou={false};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            bolsa.regioes.acompanhar(n,mob.blockPosition());
            var estado=tarefa.tick();
            String msg=tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position()+" saldo="+Ponte.blocos(bolsa)+" tick="+t.getTick();
            viu[0]|=tarefa.descricao().contains(dx==0?"Pilar":dy>0?"Escada":"Ponte");
            t.assertTrue(t.getTick()<1080 && !mob.isNoGravity() && mob.getHealth()==vida && mob.getY()>=origem.getY()-0.01,msg);
            if (estado==Trabalho.Estado.PAUSADO) {
                t.assertTrue(falta && !retomou[0] && tarefa.bloqueio().contains("bloco") && Ponte.blocos(bolsa)==1
                    && n.getBlockState(alvo).is(Blocks.DIAMOND_ORE),msg);
                bolsa.guardar(new ItemStack(Items.COBBLESTONE,17),true);
                tarefa.retomar();
                retomou[0]=true;
            }
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(viu[0] && retomou[0]==falta && n.getBlockState(alvo).isAir() && bolsa.countItem(Items.DIAMOND)==1
                    && bolsa.countItem(Items.COBBLESTONE)-Ponte.blocos(bolsa)==10 && mob.onGround()
                    && new Caminho(n,null,origem).voltarPossivel(mob.blockPosition(),null),msg);
                if (dx==0) t.assertTrue(mob.blockPosition().equals(origem) && Ponte.blocos(bolsa)==18
                    && n.getBlockState(origem).isAir() && !bolsa.pilar.ativo(),msg);
                else t.assertTrue(Ponte.blocos(bolsa)<18 && mob.getBlockY()>=origem.getY()+Math.max(0,dy-6),msg);
                System.out.println("OBRA_OK "+dx+" "+dy+" reposição="+falta+" "+msg);
                b.remover();
                t.succeed();
            }
        });
    }
}
