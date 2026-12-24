package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public class EscadaTest {
    @GameTest(maxTicks=1300) public void subirParaBuscarFerro(GameTestHelper t) { obra(t,4,false,false); }
    @GameTest(maxTicks=1300) public void subirSobreVao(GameTestHelper t) { obra(t,3,true,false); }
    @GameTest(maxTicks=1300) public void descerPeloDegrau(GameTestHelper t) { obra(t,-2,false,false); }
    @GameTest(maxTicks=1300) public void escadaIncompleta(GameTestHelper t) { obra(t,4,false,true); }
    @GameTest(maxTicks=1300) public void usarTabuas(GameTestHelper t) { obra(t,0,true,false); }

    private void obra(GameTestHelper t,int altura,boolean vao,boolean falta) {
        int y=20;
        int borda=altura<0 ? 1 : vao ? 2 : 4;
        int fim=altura<0 ? 2 : vao ? 6 : 5;
        for (int x=0;x<=borda;x++) t.setBlock(x,y,3,Blocks.STONE);
        for (int x=fim;x<=7;x++) {
            for (int h=Math.min(altura,0);h<=altura;h++) t.setBlock(x,y+h,3,Blocks.STONE);
        }
        t.setBlock(7,y+altura+1,3,Blocks.IRON_ORE);
        t.setBlock(0,y+1,2,Blocks.BARREL);
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var inicio=mob.blockPosition();
        var bau=t.absolutePos(new BlockPos(0,y+1,2));
        b.marcarBau(bau);
        b.bolsa.raio=32;
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(1,new ItemStack(Items.GRAVEL,9));
        b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,3));
        if (altura==0) b.bolsa.setItem(2,new ItemStack(Items.OAK_PLANKS,8));
        else b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,falta?1:12),true);
        int[] saldo={Ponte.blocos(b.bolsa)};
        t.assertTrue(saldo[0]==(altura==0?8:falta?1:12),"Contou carga como material");
        b.iniciar(Pedido.ler(b.bolsa,"FERRO:1"));
        boolean[] retomou={false};
        int[] extremos={0,0};
        float vida=mob.getHealth();
        var dono=t.spawn(EntityTypes.ARMOR_STAND,0,y+1,4);
        t.onEachTick(()->{
            b.tick(dono,s->{},s->{});
            String msg=b.status()+" "+mob.position()+" saldo "+Ponte.blocos(b.bolsa)+" tick "+t.getTick();
            t.assertTrue(!mob.isNoGravity() && mob.getY()>=inicio.getY()+Math.min(0,altura)-0.01 && mob.getHealth()==vida,msg);
            if (mob.onGround()) {
                extremos[0]=Math.min(extremos[0],mob.getBlockY()-inicio.getY());
                extremos[1]=Math.max(extremos[1],mob.getBlockY()-inicio.getY());
            }
            if (b.status().contains("Pausa")) {
                t.assertTrue(falta && !retomou[0] && b.status().contains("Escada") && b.status().contains("falta")
                    && Ponte.blocos(b.bolsa)==1,msg);
                b.bolsa.setItem(7,new ItemStack(Items.DIRT,5));
                retomou[0]=b.continuar();
                return;
            }
            if (!b.ocupado()) {
                int colocados=0,pedras=0;
                for(int x=0;x<=7;x++) for (int h=-2;h<6;h++) {
                    var p=t.absolutePos(new BlockPos(x,y+h,3));
                    if (b.bolsa.ponte(p)) {
                        colocados++;
                        if (n.getBlockState(p).is(Blocks.COBBLESTONE)) pedras++;
                        else t.assertTrue(n.getBlockState(p).is(altura==0?Blocks.OAK_PLANKS:Blocks.DIRT),msg);
                    }
                }
                var caixa=Deposito.abrir(b.bolsa,bau);
                t.assertTrue(colocados>0 && retomou[0]==falta && caixa.countItem(Items.RAW_IRON)==1,msg);
                t.assertTrue(caixa.countItem(Items.COBBLESTONE)==3+(altura==0?0:falta?1:12)-pedras
                    && b.bolsa.getItem(1).getCount()==9 && (altura!=0 || b.bolsa.getItem(2).getCount()==8-colocados),msg);
                t.assertTrue(altura>0 ? extremos[1]>=2 : altura==0 || extremos[0]<0,msg);
                System.out.println("OBRA_OK altura "+altura+" vão "+vao+" retomou "+retomou[0]+" colocou "+colocados+" piso "+extremos[0]+" a "+extremos[1]);
                b.remover();
                t.succeed();
            } else if (t.getTick()>1200) t.assertTrue(false,msg);
        });
    }

    @GameTest public void estoqueSalvo(GameTestHelper t) {
        var p=(ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        BotMod.executar(p,"chamar");
        var b=BotMod.atual(p);
        b.bolsa.guardar(new ItemStack(Items.DIRT,61));
        b.bolsa.guardar(new ItemStack(Items.DIRT,10),true);
        Painel.responder(p,"obras sim");
        BotMod.executar(p,"chamar");
        b=BotMod.atual(p);
        t.assertTrue(b.bolsa.construirAoSeguir && Ponte.blocos(b.bolsa)==10,"Perdeu ajuste ou reserva");
        b.bolsa.consumirBloco(0);
        t.assertTrue(Ponte.blocos(b.bolsa)==9 && b.bolsa.countItem(Items.DIRT)==70,"Saldo duplicado");
        BotMod.executar(p,"remover");
        t.succeed();
    }
}
