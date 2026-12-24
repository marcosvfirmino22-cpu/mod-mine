package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class PonteTest {
    @GameTest(maxTicks=800) public void sobreAbismo(GameTestHelper t) { atravessar(t,Blocks.AIR,false,false); }
    @GameTest(maxTicks=800) public void sobreLava(GameTestHelper t) { atravessar(t,Blocks.LAVA,false,false); }
    @GameTest(maxTicks=800) public void sobreAgua(GameTestHelper t) { atravessar(t,Blocks.WATER,false,false); }
    @GameTest(maxTicks=800) public void faltarERetomar(GameTestHelper t) { atravessar(t,Blocks.AIR,true,false); }
    @GameTest(maxTicks=800) public void prefereDesvio(GameTestHelper t) { atravessar(t,Blocks.AIR,false,true); }

    @GameTest(maxTicks=1200)
    public void ponteVoandoConsomeEPousa(GameTestHelper t) { obraAerea(t,false,false,true); }

    @GameTest(maxTicks=1200)
    public void escadaVoandoConsomeEPousa(GameTestHelper t) { obraAerea(t,true,false,true); }

    @GameTest(maxTicks=1200)
    public void quedaDurantePonteRetoma(GameTestHelper t) { obraAerea(t,false,true,true); }

    @GameTest(maxTicks=1200)
    public void quedaDuranteEscadaRetoma(GameTestHelper t) { obraAerea(t,true,true,true); }

    @GameTest(maxTicks=1200)
    public void ponteComVooDesligadoAnda(GameTestHelper t) { obraAerea(t,false,false,false); }

    @GameTest
    public void colocacaoAereaExigeFaceVisivel(GameTestHelper t) {
        t.setBlock(3,10,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,1,11,3);
        Bot.prepararCorpo(mob);
        var mundo=t.getLevel();
        var base=t.absolutePos(new BlockPos(3,10,3));
        var bloco=base.east();
        var centro=Vec3.atCenterOf(base);
        t.assertTrue(Quebra.pontoDeColocacao(mundo,mob,base,bloco,centro.add(-2,0,0))==null,
            "Permitiu colocar pela face oposta do apoio");
        t.assertTrue(Quebra.pontoDeColocacao(mundo,mob,base,bloco,centro.add(2,0,0))!=null,
            "Não encontrou a face adjacente visível");
        t.assertTrue(Quebra.pontoDeColocacao(mundo,mob,base,bloco,centro.add(8,0,0))==null,
            "Permitiu colocar fora do alcance normal");
        t.setBlock(5,10,3,Blocks.STONE);
        t.assertTrue(Quebra.pontoDeColocacao(mundo,mob,base,bloco,centro.add(3,0,0))==null,
            "Permitiu colocar através de uma parede");
        mob.discard();
        t.succeed();
    }

    private static void obraAerea(GameTestHelper t,boolean escada,boolean queda,boolean voo) {
        int y=!voo ? 120 : queda ? (escada ? 240 : 210) : (escada ? 180 : 150);
        int borda=escada ? 4 : 1;
        int margem=escada ? 5 : 6;
        int altura=escada ? 4 : 0;
        for (int x=0;x<=borda;x++) t.setBlock(x,y,3,Blocks.STONE);
        for (int x=margem;x<=9;x++)
            for (int h=0;h<=altura;h++) t.setBlock(x,y+h,3,Blocks.STONE);
        if (queda) t.setBlock(1,y-5,5,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.setSeguindo(false);
        b.vooHabilitado(voo);
        b.bolsa.setItem(0,new ItemStack(Items.COBBLESTONE,16));
        var ponte=new Ponte(b.bolsa);
        var alvo=t.absolutePos(new BlockPos(9,y+altura+1,3));
        var dono=t.spawn(EntityTypes.ARMOR_STAND,0,y+1,4);
        boolean[] iniciou={false}, voou={false}, emQueda={false}, resgatou={false}, pousou={false};
        int[] antesDaQueda={-1};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            if (emQueda[0] && mob.fallDistance<=2.2) {
                t.assertTrue(!mob.onGround() && mob.getHealth()==vida,"Caiu antes do resgate");
                return;
            }
            b.tick(dono,s->{},s->{});
            if (emQueda[0]) {
                t.assertTrue(b.vooAtivo() && mob.isNoGravity() && !b.obraAerea(),
                    "A queda não interrompeu a obra para o resgate");
                emQueda[0]=false;
                resgatou[0]=true;
            }
            if (resgatou[0] && !pousou[0] && !b.vooAtivo() && mob.onGround()) {
                t.assertTrue(mob.getY()<t.absolutePos(new BlockPos(1,y,3)).getY(),
                    "O resgate não pousou no apoio inferior isolado");
                pousou[0]=true;
            }
            if (resgatou[0] && !pousou[0]) {
                t.assertTrue(ponte.ativa() && Ponte.blocos(b.bolsa)==16-antesDaQueda[0],
                    "A obra avançou ou foi abandonada durante o resgate");
                return;
            }
            if (!voo) t.assertTrue(!mob.isNoGravity() && b.aparencia()==Aparencia.STEVE,
                "A obra voou com voo automático desligado");
            if (!iniciou[0] || ponte.ativa()) {
                t.assertTrue(ponte.viajar(alvo),"A obra falhou: "+ponte.erro()+" • "+mob.position());
                iniciou[0]|=ponte.ativa();
                voou[0]|=mob.isNoGravity() && b.aparencia()==Aparencia.PAPAGAIO;
                int colocados=16-Ponte.blocos(b.bolsa);
                if (queda && antesDaQueda[0]<0 && colocados>0 && ponte.ativa() && b.vooAtivo()) {
                    antesDaQueda[0]=colocados;
                    var pos=t.absolutePos(new BlockPos(1,y+2,5));
                    mob.teleportTo(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5);
                    mob.setNoGravity(false);
                    mob.setDeltaMovement(Vec3.ZERO);
                    mob.resetFallDistance();
                    emQueda[0]=true;
                }
            } else if (!b.vooAtivo() && mob.onGround()) {
                int colocados=0;
                for (int x=0;x<=9;x++) for (int h=-1;h<=5;h++)
                    if (b.bolsa.ponte(t.absolutePos(new BlockPos(x,y+h,3)))) colocados++;
                t.assertTrue(voou[0]==voo && colocados>0 && Ponte.blocos(b.bolsa)==16-colocados
                    && b.aparencia()==Aparencia.STEVE && mob.getHealth()==vida
                    && (!queda || (resgatou[0] && pousou[0]
                        && antesDaQueda[0]>0 && colocados>antesDaQueda[0])),
                    "A obra não voou, não consumiu blocos ou não pousou em segurança");
                b.remover();
                t.succeed();
            }
        });
    }

    private static void atravessar(GameTestHelper t,Block fluido,boolean curto,boolean desvio) {
        // Estrutura de teste de 8x8. O minério está a seis blocos, acima da barreira da sala.
        int y=20;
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
        b.vooHabilitado(false);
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
            String msg="Saldos "+b.bolsa.getItem(2).getCount()+" "+b.bolsa.getItem(3).getCount()+" • "+b.status()+" em "+mob.blockPosition()+" tempo "+t.getTick();
            t.assertTrue(!mob.isNoGravity() && mob.getY()>=inicio.getY()-0.01 && mob.getHealth()==vida
                && !mob.isInLava() && !mob.isInWater(),"Queda ou dano • "+msg);
            if (b.status().contains("Pausa")) {
                t.assertTrue(curto && !retomou[0] && b.status().contains("falta 1 bloco") && b.bolsa.getItem(2).getCount()==5,msg);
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

    @GameTest(maxTicks=120)
    public void danoInterrompeEPermiteRetomar(GameTestHelper t) {
        t.setBlock(2,0,2,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,2,1,2);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.iniciar(Pedido.ler(b.bolsa,"FERRO:1"));
        float vida=mob.getHealth();
        mob.setHealth(vida-3);
        b.tick(mob,s->{},s->{});
        t.assertTrue(b.status().contains("dano") && b.ocupado() && mob.getHealth()==vida-3
            && b.bolsa.regioes.ativas()==0 && b.continuar(),"Não reagiu ao dano");
        b.remover();
        t.succeed();
    }

    @GameTest
    public void evitaPerigos(GameTestHelper t) {
        var n=t.getLevel();
        var piso=t.absolutePos(new BlockPos(3,1,3));
        n.setBlockAndUpdate(piso,Blocks.MAGMA_BLOCK.defaultBlockState());
        t.assertTrue(!Caminho.seguro(n,piso.above()),"Escolheu magma como piso");
        n.setBlockAndUpdate(piso,Blocks.STONE.defaultBlockState());
        for (var perigo:new Block[]{Blocks.LAVA,Blocks.WATER,Blocks.FIRE,Blocks.POWDER_SNOW,
                Blocks.WITHER_ROSE,Blocks.SWEET_BERRY_BUSH,Blocks.CAMPFIRE}) {
            n.setBlockAndUpdate(piso.above(),perigo.defaultBlockState());
            t.assertTrue(!Caminho.seguro(n,piso.above()),"Ignorou "+perigo);
        }
        t.succeed();
    }

    @GameTest(maxTicks=120)
    public void quedaReal(GameTestHelper t) {
        t.setBlock(3,20,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,3,28,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        b.iniciar(Pedido.ler(b.bolsa,"FERRO:1"));
        float vida=mob.getHealth();
        t.onEachTick(()->{
            b.tick(mob,s->{},s->{});
            if (mob.onGround()) {
                t.assertTrue(b.status().contains("dano") && mob.getHealth()<vida && !mob.isNoGravity(),
                    "Queda sem dano ou sem pausa • "+b.status()+" vida "+mob.getHealth());
                System.out.println("QUEDA_OK "+vida+" -> "+mob.getHealth());
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=180)
    public void sairDaAgua(GameTestHelper t) {
        for (int x=1;x<=5;x++) for (int z=1;z<=5;z++) t.setBlock(x,1,z,Blocks.STONE);
        t.setBlock(3,0,3,Blocks.STONE);
        t.setBlock(3,1,3,Blocks.WATER);
        var mob=t.spawn(EntityTypes.EVOKER,3,1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var inicio=mob.blockPosition();
        b.iniciar(Pedido.ler(b.bolsa,"FERRO:1"));
        t.onEachTick(()->{
            b.tick(mob,s->{},s->{});
            if (!mob.isInWater() && mob.onGround() && mob.getBlockY()>inicio.getY()) {
                t.assertTrue(!b.status().contains("Pausa") && b.ocupado() && !mob.isNoGravity(),"Água rasa pausou a tarefa • "+b.status());
                System.out.println("MARGEM_OK "+t.getTick());
                b.remover();
                t.succeed();
            }
            if(t.getTick()>160) t.assertTrue(false,b.status()+" "+mob.position()+" "+mob.isInWater());
        });
    }

    @GameTest(maxTicks=220)
    public void margemMudou(GameTestHelper t) {
        int y=20;
        t.setBlock(1,y,3,Blocks.STONE);
        t.setBlock(6,y,3,Blocks.STONE);
        t.setBlock(7,y,3,Blocks.STONE);
        t.setBlock(7,y+1,3,Blocks.IRON_ORE);
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.bolsa.setItem(1,new ItemStack(Items.DIRT,10));
        b.iniciar(Pedido.ler(b.bolsa,"FERRO:1"));
        var primeiro=mob.blockPosition().east().below();
        t.onEachTick(()->{
            b.tick(mob,s->{},s->{});
            if (b.status().contains("Pausa")) {
                var salvo=b.salvar();
                t.assertTrue(b.status().contains("margem") && b.bolsa.getItem(1).getCount()==9
                    && b.bolsa.ponte(primeiro),b.status());
                var copia=new Mochila(mob);
                copia.carregar(salvo);
                t.assertTrue(copia.ponte(primeiro) && copia.getItem(1).getCount()==9,"Perdeu os blocos da ponte");
                b.remover();
                t.succeed();
            } else if (b.bolsa.getItem(1).getCount()==9) t.setBlock(6,y,3,Blocks.AIR);
        });
    }

    @GameTest(maxTicks=100)
    public void lembrarLocalDoDano(GameTestHelper t) {
        for (int x=1;x<=6;x++) for (int z=2;z<=4;z++) t.setBlock(x,1,z,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,3,2,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var acidente=mob.blockPosition();
        mob.setHealth(mob.getHealth()-1);
        b.tick(mob,s->{},s->{});
        b.setSeguindo(false);
        var inicio=acidente.west(2);
        mob.snapTo(inicio.getX()+0.5,inicio.getY(),inicio.getZ()+0.5,0,0);
        t.onEachTick(()->{
            if (!mob.onGround()) return;
            t.assertTrue(acidente.equals(Caminho.evitar(mob)),"Esqueceu o local do dano");
            t.assertTrue(Caminho.andarAte(mob,acidente.east(3),0),"Não fez o desvio");
            var trajeto=mob.getNavigation().getPath();
            t.assertTrue(trajeto!=null,"Rota vazia");
            for(int i=0;i<trajeto.getNodeCount();i++)
                t.assertTrue(!acidente.equals(trajeto.getNodePos(i)),"Voltou pelo ponto perigoso");
            b.remover();
            t.succeed();
        });
    }
}
