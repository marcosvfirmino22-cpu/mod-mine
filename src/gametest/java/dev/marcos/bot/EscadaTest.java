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

    @GameTest(maxTicks=1300) public void margemMaisAlta(GameTestHelper t) { obra(t,1,true,false); }
    @GameTest(maxTicks=1300) public void construcaoEmAltura(GameTestHelper t) { obra(t,4,false,false,true); }

    private void obra(GameTestHelper t,int altura,boolean vao,boolean falta) {
        obra(t,altura,vao,falta,false);
    }

    private void obra(GameTestHelper t,int altura,boolean vao,boolean falta,boolean exigirPapagaio) {
        // Separe os minérios dos cenários vizinhos além do alcance vertical de busca.
        int y=exigirPapagaio ? 192 : falta ? 48 : altura<0 ? 72 : altura==0 ? 96 : altura==1 ? 120 : vao ? 144 : 168;
        t.setBlock(0,y,4,Blocks.STONE);
        // O minério fica além do alcance da ponta da ponte, obrigando a subir.
        int alvo=altura==1 ? 11 : 9;
        int borda=altura<0 ? 1 : vao ? 2 : 4;
        int fim=altura<0 ? 2 : vao ? 6 : 5;
        for (int x=0;x<=borda;x++) t.setBlock(x,y,3,Blocks.STONE);
        for (int x=fim;x<=alvo;x++) {
            for (int h=Math.min(altura,0);h<=altura;h++) t.setBlock(x,y+h,3,Blocks.STONE);
        }
        t.setBlock(alvo,y+altura+1,3,Blocks.IRON_ORE);
        t.setBlock(0,y+1,2,Blocks.BARREL);
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        if (!exigirPapagaio) b.vooHabilitado(false);
        var inicio=mob.blockPosition();
        var bau=t.absolutePos(new BlockPos(0,y+1,2));
        b.marcarBau(bau);
        b.bolsa.raio=32;
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(1,new ItemStack(Items.GRAVEL,9));
        b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,3));
        if (altura==0) b.bolsa.setItem(3,new ItemStack(Items.OAK_PLANKS,8));
        else b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,falta?1:12),true);
        int[] saldo={Ponte.blocos(b.bolsa)};
        t.assertTrue(saldo[0]==(altura==0?8:falta?1:12),"Contou carga como material");
        b.iniciar(Pedido.ler(b.bolsa,"FERRO:1"));
        boolean[] retomou={false};
        boolean[] viuPapagaio={false};
        boolean[] viuVoo={false};
        int[] extremos={0,0};
        float vida=mob.getHealth();
        var dono=t.spawn(EntityTypes.ARMOR_STAND,0,y+1,4);
        t.onEachTick(()->{
            b.tick(dono,s->{},s->{});
            viuPapagaio[0]|=b.aparencia()==Aparencia.PAPAGAIO;
            viuVoo[0]|=mob.isNoGravity() && b.aparencia()==Aparencia.PAPAGAIO;
            String msg=b.status()+" "+mob.position()+" saldo "+Ponte.blocos(b.bolsa)+" tick "+t.getTick();
            t.assertTrue((exigirPapagaio || !mob.isNoGravity())
                && mob.getY()>=inicio.getY()+Math.min(0,altura)-0.01 && mob.getHealth()==vida,msg);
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
                for(int x=0;x<=alvo;x++) for (int h=-2;h<6;h++) {
                    var p=t.absolutePos(new BlockPos(x,y+h,3));
                    if (b.bolsa.ponte(p)) {
                        colocados++;
                        if (n.getBlockState(p).is(Blocks.COBBLESTONE)) pedras++;
                        else t.assertTrue(n.getBlockState(p).is(altura==0?Blocks.OAK_PLANKS:Blocks.DIRT),msg);
                    }
                }
                var caixa=Deposito.abrir(b.bolsa,bau);
                msg+=" consumiu "+colocados+" extremos "+extremos[0]+" a "+extremos[1]+" caixa "+caixa.countItem(Items.COBBLESTONE);
                t.assertTrue(colocados>0 && retomou[0]==falta && caixa.countItem(Items.RAW_IRON)==1,msg);
                t.assertTrue(caixa.countItem(Items.COBBLESTONE)==3+(altura==0?0:falta?1:12)-pedras
                    && b.bolsa.getItem(1).getCount()==9 && (altura!=0 || b.bolsa.getItem(3).getCount()==8-colocados),msg);
                t.assertTrue(altura>0 ? extremos[1]>=Math.min(2,altura) : altura==0 || extremos[0]<0,msg);
                if (exigirPapagaio) t.assertTrue(viuPapagaio[0] && viuVoo[0] && b.aparencia()==Aparencia.STEVE,
                    "Não transformou temporariamente durante a escada de altura: "+b.aparencia());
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

    @GameTest public void migrarPreferenciaDeObras(GameTestHelper t) {
        var mob=t.spawn(EntityTypes.EVOKER,2,1,2);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var legado=new net.minecraft.nbt.CompoundTag();
        legado.putBoolean("construirAoSeguir",false);
        b.bolsa.carregar(legado);
        t.assertTrue(b.bolsa.construirAoSeguir,"Não migrou a configuração antiga para construção automática");
        b.obrasAoSeguir(false);
        var salvo=b.salvar();
        b.carregar(salvo);
        t.assertTrue(!b.bolsa.construirAoSeguir,"Não preservou a opção manual de desativar obras");
        b.remover();
        t.succeed();
    }

    @GameTest(maxTicks=500)
    public void obrasNoModoSeguir(GameTestHelper t) {
        for (int x : new int[]{0,1,6,7}) t.setBlock(x,20,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,1,21,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,7,21,3);
        b.bolsa.setItem(1,new ItemStack(Items.BRICKS,8));
        t.assertTrue(b.bolsa.construirAoSeguir,"Construção ao seguir deve iniciar ligada");
        t.onEachTick(()-> {
            var de=mob.position();
            b.tick(dono,s->{},s->{});
            t.assertTrue(de.distanceToSqr(mob.position())<1 && !b.status().contains("Pausa"),b.status());
            if (mob.distanceToSqr(dono)<=9) {
                t.assertTrue(Ponte.blocos(b.bolsa)==4,"Saldo ao seguir");
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=800)
    public void obrasNoModoSeguirVoando(GameTestHelper t) {
        for (int x : new int[]{0,1,6,7}) t.setBlock(x,20,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,1,21,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,7,21,3);
        b.bolsa.setItem(1,new ItemStack(Items.BRICKS,8));
        boolean[] voou={false};
        t.onEachTick(()-> {
            var de=mob.position();
            b.tick(dono,s->{},s->{});
            voou[0]|=b.vooAtivo() && mob.isNoGravity();
            t.assertTrue(de.distanceToSqr(mob.position())<1 && !b.pausado(),b.status());
            if (mob.distanceToSqr(dono)<=9 && !b.vooAtivo() && mob.onGround()) {
                t.assertTrue(voou[0] && Ponte.blocos(b.bolsa)==4 && b.aparencia()==Aparencia.STEVE,
                    "Não concluiu e pousou após a obra aérea: "+b.status());
                for (int x=2;x<=5;x++) {
                    var pos=t.absolutePos(new BlockPos(x,20,3));
                    t.assertTrue(t.getLevel().getBlockState(pos).is(Blocks.BRICKS) && b.bolsa.ponte(pos),
                        "A ponte não foi construída com os blocos da mochila");
                }
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=300)
    public void tentaDeNovoQuandoCaminhoAparece(GameTestHelper t) {
        int y=30;
        t.setBlock(1,y,3,Blocks.STONE);
        t.setBlock(0,y,2,Blocks.BARREL);
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,16));
        var alvo=t.absolutePos(new BlockPos(7,y+1,3));
        var busca=new Busca(b.bolsa,mob.blockPosition());
        for(int i=0;i<11;i++)
            t.assertTrue(busca.aproximar(alvo),"Descartou o alvo na primeira tentativa sem rota");
        for(int x=6;x<=8;x++) t.setBlock(x,y,3,Blocks.STONE);
        boolean[] planejou={false};
        t.onEachTick(()->{
            t.assertTrue(busca.aproximar(alvo),"Descartou o alvo após a rota ficar possível");
            if(busca.ponte.ativa()) {
                planejou[0]=true;
                t.assertTrue(busca.ponte.status().contains("Ponte"),busca.ponte.status());
                b.remover();
                t.succeed();
            } else if(t.getTick()>100) t.assertTrue(planejou[0],"Não tentou novamente construir após a rota aparecer");
        });
    }

    @GameTest(maxTicks=300)
    public void semMargemAoSeguir(GameTestHelper t) {
        t.setBlock(1,45,3,Blocks.STONE);
        t.setBlock(9,54,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,1,46,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,9,55,3);
        b.vooHabilitado(false);
        b.bolsa.cavar=false; // confere a parada sem abrir caminho
        b.obrasAoSeguir(true);
        b.bolsa.setItem(1,new ItemStack(Items.STONE,20));
        var inicio=mob.blockPosition();
        t.onEachTick(()-> {
            b.tick(dono,s->{},s->{});
            t.assertTrue(Ponte.blocos(b.bolsa)==20 && mob.blockPosition().equals(inicio),b.status());
            if (b.status().contains("Pausa")) {
                t.assertTrue(b.status().contains("margem"),b.status());
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=300)
    public void naoQueimarTabuas(GameTestHelper t) {
        for(int x=0;x<=7;x++) {
            if(x<=1 || x>=6) { t.setBlock(x,20,3,Blocks.STONE); t.setBlock(x,19,3,Blocks.STONE); }
            else {
                t.setBlock(x,18,3,Blocks.STONE);
                t.setBlock(x,19,2,Blocks.GLASS);
                t.setBlock(x,19,4,Blocks.GLASS);
                t.setBlock(x,19,3,Blocks.LAVA);
            }
        }
        t.setBlock(7,21,3,Blocks.IRON_ORE);
        var mob=t.spawn(EntityTypes.EVOKER,1,21,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.bolsa.setItem(0,new ItemStack(Items.OAK_PLANKS,10));
        b.iniciar(Pedido.ler(b.bolsa,"FERRO:1"));
        t.onEachTick(()->{
            b.tick(mob,s->{},s->{});
            t.assertTrue(Ponte.blocos(b.bolsa)==10,"Usou tábuas junto da lava");
            if (b.status().contains("Pausa")) {
                t.assertTrue(b.status().contains("lava"),b.status());
                b.remover();
                t.succeed();
            }
        });
    }
}
