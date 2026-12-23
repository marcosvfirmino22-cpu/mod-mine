package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

public class DistanciaTest {
    @GameTest
    public void controleNoJogo(GameTestHelper t) {
        var p=(ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        Celular.entregar(p);
        Celular.entregar(p);
        t.assertTrue(p.getInventory().countItem(Celular.ITEM)==1,"Duplicou o celular");
        p.getInventory().setSelectedSlot(0);
        t.assertTrue(Celular.podeUsar(p),"Recusou o celular na mão");
        p.getInventory().setSelectedSlot(5);
        t.assertTrue(!Celular.podeUsar(p),"Aceitou comandos sem celular");
        BotMod.executar(p,"chamar");
        var bot=BotMod.atual(p);
        t.assertTrue(bot.bolsa.raio==96,"Raio padrão");
        Painel.responder(p,"raio 128");
        Painel.responder(p,"raio 900");
        BotMod.executar(p,"chamar");
        bot=BotMod.atual(p);
        t.assertTrue(bot.bolsa.raio==128,"Perdeu ou extrapolou o alcance");
        Painel.responder(p,"lista TERRA:10");
        t.assertTrue(bot.bolsa.regioes.ativas()==1,"Faltou reserva da posição");
        Painel.responder(p,"pausar");
        t.assertTrue(bot.bolsa.regioes.ativas()==0,"Pausa prendeu chunks");
        Painel.responder(p,"continuar");
        Painel.responder(p,"parar");
        t.assertTrue(bot.bolsa.regioes.ativas()==0,"Cancelamento prendeu chunks");
        Painel.responder(p,"remover");
        t.succeed();
    }

    @GameTest(maxTicks=1800)
    public void limitaRaioEAltura(GameTestHelper t) {
        t.setBlock(2,0,2,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,2,1,2);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.bolsa.raio=32;
        var origem=mob.blockPosition();
        var busca=new Busca(b.bolsa,origem);
        var limite=origem.west(32).above(16);
        var fora=origem.east(33);
        var alta=origem.above(17);
        int[] chamadas={0};
        t.onEachTick(()->{
            chamadas[0]=0;
            var achou=busca.avancar(p->{
                chamadas[0]++;
                return p.equals(limite)||p.equals(fora)||p.equals(alta);
            });
            t.assertTrue(chamadas[0]<=4096,"Excedeu o orçamento por tick");
            if (busca.acabou()) {
                t.assertTrue(limite.equals(achou) && b.bolsa.regioes.ativas()==0,
                    "O raio ou a altura vazou • "+achou+" "+busca.erro());
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=12000)
    public void distanteDoJogador(GameTestHelper t) {
        var n=t.getLevel();
        var dono=t.spawn(EntityTypes.ARMOR_STAND,2,1,2);
        var origem=new BlockPos((dono.getBlockX()&~15)+1024+6,n.getMaxY()-68,(dono.getBlockZ()&~15)+7);
        var veio=origem.east(69);
        var tronco=origem.east(72).south();
        var bau=origem.west(2);
        var preparo=new Regioes();
        var pos=new ChunkPos(veio.getX()>>4,veio.getZ()>>4);
        boolean inicial=n.getChunkSource().getChunkNow(pos.x(),pos.z())==null;
        Bot[] ativo={null};
        int[] longe={0};
        t.onEachTick(()-> {
            if (ativo[0]==null) {
                preparo.acompanhar(n,origem);
                if (!preparo.consultar(n,pos)) return;
                for (int x=-3;x<=74;x++) if (!n.isLoaded(origem.east(x))) return;
                for(int x=-3;x<=74;x++) for(int z=-2;z<=2;z++)
                    n.setBlockAndUpdate(origem.offset(x,-1,z),Blocks.STONE.defaultBlockState());
                n.setBlockAndUpdate(veio,Blocks.IRON_ORE.defaultBlockState());
                n.setBlockAndUpdate(tronco,Blocks.BIRCH_LOG.defaultBlockState());
                n.setBlockAndUpdate(tronco.above(),Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE,1));
                n.setBlockAndUpdate(bau,Blocks.BARREL.defaultBlockState());
                var mob=EntityTypes.EVOKER.create(n,net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                Bot.prepararCorpo(mob);
                mob.snapTo(origem.getX()+0.5,origem.getY(),origem.getZ()+0.5,0,0);
                n.addFreshEntity(mob);
                var b=ativo[0]=new Bot(mob);
                b.bolsa.setItem(1,new ItemStack(Items.IRON_PICKAXE));
                b.bolsa.setItem(2,new ItemStack(Items.IRON_AXE));
                b.marcarBau(bau);
                b.iniciar(Pedido.ler(b.bolsa,"FERRO:1,BETULA:1"));
                preparo.liberar();
                return;
            }
            var b=ativo[0];
            b.tick(dono,s->t.assertTrue(false,"Entregou ao dono"),s->{});
            var mob=b.corpo();
            longe[0]=Math.max(longe[0],mob.getBlockX()-origem.getX());
            t.assertTrue(b.vivo() && !mob.isNoGravity() && b.bolsa.regioes.ativas()<=2,"Descarte, voo ou excesso de reservas");
            t.assertTrue(!b.status().contains("Pausa"),b.status()+" em "+mob.blockPosition());
            if (!b.ocupado()) {
                var caixa=Deposito.abrir(b.bolsa,bau);
                t.assertTrue(inicial,"O destino já estava carregado no início");
                t.assertTrue(longe[0]>=67,"Não caminhou até a distância de interação, X relativo "+longe[0]);
                t.assertTrue(caixa!=null,"Barril ausente após o retorno");
                t.assertTrue(caixa.countItem(Items.RAW_IRON)==1
                    && caixa.countItem(Items.BIRCH_LOG)==1 && b.bolsa.regioes.ativas()==0,"Saldos de ferro, bétula e reservas: "+caixa.countItem(Items.RAW_IRON)+", "+caixa.countItem(Items.BIRCH_LOG)+", "+b.bolsa.regioes.ativas());
                System.out.println("DISTANCIA_OK origem remota 1024 blocos, alvos 69 e 72, depósito e liberação, tick "+t.getTick());
                b.remover();
                t.succeed();
            }
        });
    }
}
