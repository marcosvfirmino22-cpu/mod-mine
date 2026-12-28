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

    @GameTest(maxTicks=1000) public void pilarNaChunkComRetorno(GameTestHelper t) { escavar(t,true,false); }
    @GameTest(maxTicks=1000) public void ponteNaChunkComRetorno(GameTestHelper t) { escavar(t,false,false); }

    @GameTest(maxTicks=1400) public void variosBlocosEPassarelaNaChunk(GameTestHelper t) { escavar(t,true,true); }

    private void escavar(GameTestHelper t,boolean pilar,boolean lote) {
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,1,1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.setSeguindo(false);
        var bolsa=b.bolsa;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        bolsa.guardar(new ItemStack(Items.COBBLESTONE,12),true);
        var canto=Escavar.canto((mob.getBlockX()>>4)+(lote?-4:pilar?0:3),(mob.getBlockZ()>>4)+(pilar?4:6));
        var entrada=canto.offset(-1,n.getMaxY()-(lote?47:28),8);
        var alvo=pilar?entrada.east().above(10):entrada.east(8);
        bolsa.regioes.acompanhar(n,entrada);
        n.setBlockAndUpdate(entrada.below(),Blocks.BEDROCK.defaultBlockState());
        if (pilar) n.setBlockAndUpdate(entrada.east().below(),Blocks.BEDROCK.defaultBlockState());
        n.setBlockAndUpdate(alvo,Blocks.IRON_ORE.defaultBlockState());
        if (lote) for (int dx:new int[]{-1,1,2,6})
            n.setBlockAndUpdate(alvo.east(dx),Blocks.IRON_ORE.defaultBlockState());
        mob.snapTo(entrada.getX()+0.5,entrada.getY(),entrada.getZ()+0.5,0,0);
        var tarefa=new Escavar(bolsa,canto,entrada.getY()-(pilar?0:1));
        boolean[] subiu={false}, passarela={false};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            bolsa.regioes.acompanhar(n,mob.blockPosition());
            var estado=tarefa.tick();
            var msg=tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position()+" tick="+t.getTick();
            subiu[0]|=pilar ? bolsa.pilar.ativo() && mob.getY()>entrada.getY()+2 : mob.getBlockX()>entrada.getX()+2;
            if (lote) {
                passarela[0]|=bolsa.pilar.ativo() && mob.getBlockX()>=alvo.getX()+2 && mob.onGround();
                int obtido=bolsa.countItem(Items.RAW_IRON);
                if (obtido>0 && obtido<4)
                    t.assertTrue(bolsa.pilar.ativo() && !msg.contains("Desmontando") && !n.getBlockState(entrada.east()).isAir(),
                        "Desfez a coluna entre alvos • "+msg);
                t.assertTrue(n.getBlockState(alvo.west()).is(Blocks.IRON_ORE),"Cortou fora da chunk");
            }
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO && t.getTick()<(lote?1380:975) && !mob.isNoGravity() && mob.getHealth()==vida
                && n.getBlockState(entrada).isAir(),msg);
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(subiu[0] && mob.blockPosition().equals(entrada) && n.getBlockState(alvo).isAir()
                    && bolsa.countItem(Items.RAW_IRON)==(lote?4:1) && Ponte.blocos(bolsa)==12 && !bolsa.pilar.ativo(),msg);
                if (lote) {
                    t.assertTrue(passarela[0],"Não andou na passarela • "+msg);
                    n.removeBlock(alvo.west(),false);
                    System.out.println("PILAR_OK quatro minérios na chunk, passarela e retorno • "+msg);
                }
                n.removeBlock(entrada.below(),false);
                if (pilar) n.removeBlock(entrada.east().below(),false);
                System.out.println("OBRA_OK chunk "+msg);
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=1000) public void umPilarDoisRecursos(GameTestHelper t) {
        int y=170;
        t.setBlock(1,y,3,Blocks.BEDROCK);
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        b.setSeguindo(false);
        var n=t.getLevel();
        var base=mob.blockPosition();
        var topo=base.above(10);
        n.setBlockAndUpdate(topo,Blocks.DIAMOND_ORE.defaultBlockState());
        n.setBlockAndUpdate(topo.east(),Blocks.DIAMOND_ORE.defaultBlockState());
        n.setBlockAndUpdate(topo.east(2),Blocks.DIAMOND_ORE.defaultBlockState());
        n.setBlockAndUpdate(topo.above(2),Blocks.IRON_ORE.defaultBlockState());
        var bolsa=b.bolsa;
        bolsa.raio=32;
        bolsa.cavar=false;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,12));
        var pedido=Pedido.ler(bolsa,"DIAMANTE:2,FERRO:1");
        t.onEachTick(()->{
            var estado=pedido.tick();
            String msg=pedido.descricao()+" "+pedido.bloqueio()+" "+mob.position()+" tick="+t.getTick();
            t.assertTrue(!mob.isNoGravity() && estado!=Trabalho.Estado.PAUSADO && t.getTick()<980,msg);
            if (bolsa.countItem(Items.DIAMOND)>0 && bolsa.countItem(Items.RAW_IRON)==0)
                t.assertTrue(bolsa.pilar.ativo() && !msg.contains("Desmontando") && n.getBlockState(base).is(Blocks.COBBLESTONE),msg);
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(bolsa.countItem(Items.DIAMOND)==2 && bolsa.countItem(Items.RAW_IRON)==1
                    && n.getBlockState(topo.east(2)).is(Blocks.DIAMOND_ORE) && mob.blockPosition().equals(base)
                    && !bolsa.pilar.ativo() && Ponte.blocos(bolsa)==12,msg);
                System.out.println("PILAR_OK duas linhas e limite do pedido • "+msg);
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=900) public void salvarNaPassarelaECancelar(GameTestHelper t) { salvarPassarela(t,false); }
    @GameTest(maxTicks=900) public void gramaNaPassarelaSalva(GameTestHelper t) { salvarPassarela(t,true); }
    private void salvarPassarela(GameTestHelper t,boolean grama) {
        int y=grama?183:201;
        t.setBlock(1,y,3,Blocks.BEDROCK);
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        b.setSeguindo(false);
        var n=t.getLevel();
        var base=mob.blockPosition();
        var topo=base.above(10);
        n.setBlockAndUpdate(topo,Blocks.DIAMOND_ORE.defaultBlockState());
        n.setBlockAndUpdate(topo.east(7),Blocks.IRON_ORE.defaultBlockState());
        var bolsa=b.bolsa;
        bolsa.raio=32;
        bolsa.cavar=false;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        bolsa.setItem(1,new ItemStack(grama?Items.DIRT:Items.COBBLESTONE,12));
        var pedido=Pedido.ler(bolsa,"DIAMANTE:1,FERRO:1");
        boolean[] salvou={false};
        t.onEachTick(()->{
            var estado=salvou[0]?bolsa.pilar.tick(null):pedido.tick();
            String msg=pedido.descricao()+" "+pedido.bloqueio()+" "+bolsa.pilar.erro()+" "+mob.position()+" tick="+t.getTick();
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO && !mob.isNoGravity() && t.getTick()<880,msg);
            if (!salvou[0] && mob.onGround() && mob.getBlockX()>=base.getX()+2) {
                if (grama) {
                    var p=mob.blockPosition().below();
                    t.assertTrue(n.getBlockState(p).is(Blocks.DIRT) && bolsa.ponte(p),msg);
                    n.setBlockAndUpdate(p,Blocks.GRASS_BLOCK.defaultBlockState());
                    n.setBlockAndUpdate(base,Blocks.MYCELIUM.defaultBlockState());
                    t.assertTrue(bolsa.pilar.integro(),msg);
                }
                var dados=b.salvar();
                t.assertTrue(dados.contains("passarelaLado"),"Não salvou os apoios • "+msg);
                pedido.cancelar();
                b.carregar(dados);
                salvou[0]=true;
            }
            if (salvou[0] && !bolsa.pilar.ativo()) {
                t.assertTrue(n.getBlockState(topo.east(7)).is(Blocks.IRON_ORE) && bolsa.countItem(Items.DIAMOND)==1
                    && mob.blockPosition().equals(base) && Ponte.blocos(bolsa)==12,msg);
                System.out.println("APOIO_OK passarela salva grama="+grama+" • "+msg);
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=1100) public void retomaPilarEEntrega(GameTestHelper t) {
        int y=216;
        t.setBlock(1,y,3,Blocks.BEDROCK);
        t.setBlock(3,y+1,3,Blocks.BARREL);
        t.setBlock(1,y+11,3,Blocks.GOLD_ORE);
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,3,y+2,3);
        var base=mob.blockPosition();
        var bau=base.east(2);
        b.marcarBau(bau);
        var caixa=Deposito.abrir(b.bolsa,bau);
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.guardar(new ItemStack(Items.COBBLESTONE,8),true);
        b.bolsa.raio=32;
        b.iniciar(Pedido.ler(b.bolsa,"OURO:1"));
        boolean[] salvou={false};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            b.tick(dono,s->t.assertTrue(false,"Entregou fora do baú"),s->{});
            String msg=b.status()+" "+mob.position()+" tick="+t.getTick();
            t.assertTrue(!b.pausado() && t.getTick()<1080 && mob.getHealth()==vida && !mob.isNoGravity(),msg);
            if (!salvou[0] && mob.onGround() && mob.getBlockY()>=base.getY()+2) {
                var dados=b.salvar();
                b.carregar(dados);
                t.assertTrue(b.bolsa.pilar.ativo() && b.continuar(),msg);
                salvou[0]=true;
            }
            if (!b.ocupado()) {
                t.assertTrue(salvou[0] && mob.onGround() && base.equals(mob.blockPosition()) && caixa.countItem(Items.RAW_GOLD)==1
                    && caixa.countItem(Items.COBBLESTONE)==8 && !b.bolsa.pilar.ativo(),msg);
                System.out.println("OBRA_OK pilar salvo e entrega "+msg);
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=800) public void troncoAltoENovoPedido(GameTestHelper t) {
        int y=247;
        t.setBlock(1,y,3,Blocks.BEDROCK);
        t.setBlock(1,y+11,3,Blocks.BIRCH_LOG);
        t.setBlock(1,y+12,3,Blocks.BIRCH_LOG);
        t.setBlock(1,y+13,3,Blocks.BIRCH_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE,1));
        t.setBlock(3,y+2,3,Blocks.COPPER_ORE);
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        b.setSeguindo(false);
        var bolsa=b.bolsa;
        bolsa.cavar=false;
        bolsa.raio=32;
        bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        bolsa.setItem(1,new ItemStack(Items.IRON_AXE));
        bolsa.setItem(2,new ItemStack(Items.DIRT,10));
        var origem=mob.blockPosition();
        var tarefa=Pedido.ler(bolsa,"BETULA:2,COBRE:1");
        t.onEachTick(()->{
            var estado=tarefa.tick();
            String msg=tarefa.descricao()+" "+tarefa.bloqueio()+" "+mob.position()+" tick="+t.getTick();
            if (bolsa.countItem(Items.BIRCH_LOG)==1)
                t.assertTrue(bolsa.pilar.ativo() && !msg.contains("Desmontando"),"Desceu entre troncos • "+msg);
            t.assertTrue(t.getTick()<780 && estado!=Trabalho.Estado.PAUSADO && !mob.isNoGravity(),msg);
            if (estado==Trabalho.Estado.TERMINOU) {
                t.assertTrue(origem.equals(mob.blockPosition()) && bolsa.countItem(Items.BIRCH_LOG)==2
                    && bolsa.countItem(Items.RAW_COPPER)>=1 && bolsa.countItem(Items.DIRT)==10 && !bolsa.pilar.ativo(),msg);
                System.out.println("OBRA_OK madeira e cobre "+msg);
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=600) public void seguirDuranteSubida(GameTestHelper t) {
        int y=49;
        t.setBlock(1,y,3,Blocks.BEDROCK);
        t.setBlock(2,y,3,Blocks.BEDROCK);
        t.setBlock(1,y+10,3,Blocks.DIAMOND_ORE);
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,2,y+1,3);
        var base=mob.blockPosition();
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,8));
        b.bolsa.raio=32;
        b.iniciar(Pedido.ler(b.bolsa,"DIAMANTE:1"));
        boolean[] trocou={false};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            b.tick(dono,s->{},s->{});
            String msg=b.status()+" "+mob.position()+" tick="+t.getTick();
            t.assertTrue(!b.pausado() && t.getTick()<580 && mob.getHealth()==vida && !mob.isNoGravity(),msg);
            if (!trocou[0] && mob.onGround() && mob.getBlockY()>=base.getY()+2) {
                b.setSeguindo(true);
                trocou[0]=true;
            }
            if (trocou[0] && !b.bolsa.pilar.ativo()) {
                t.assertTrue(base.equals(mob.blockPosition()) && mob.onGround() && Ponte.blocos(b.bolsa)==8
                    && t.getLevel().getBlockState(base.above(9)).is(Blocks.DIAMOND_ORE),msg);
                System.out.println("OBRA_OK seguir após interromper "+msg);
                b.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=400) public void recuperaVisaoNoPilar(GameTestHelper t) { mira(t,true); }
    @GameTest(maxTicks=400) public void recuaDoPilarObstruido(GameTestHelper t) { mira(t,false); }

    private void mira(GameTestHelper t,boolean breve) {
        int y=breve?118:148;
        t.setBlock(1,y,3,Blocks.BEDROCK);
        var n=t.getLevel();
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        b.setSeguindo(false);
        var base=mob.blockPosition();
        var alvo=base.above(10);
        var obstaculo=alvo.below(2);
        n.setBlockAndUpdate(alvo,Blocks.DIAMOND_ORE.defaultBlockState());
        b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
        b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,5));
        var pilar=b.bolsa.pilar;
        int[] tempo={0};
        boolean[] recuperou={false};
        float vida=mob.getHealth();
        pilar.iniciar(base,alvo,5);
        t.onEachTick(()->{
            b.bolsa.regioes.acompanhar(n,mob.blockPosition());
            if (mob.onGround() && mob.blockPosition().equals(base.above(5))) {
                if (++tempo[0]==1) n.setBlockAndUpdate(obstaculo,Blocks.STONE.defaultBlockState());
                if (breve && tempo[0]==7) n.removeBlock(obstaculo,false);
            }
            var estado=pilar.tick(alvo);
            String msg=pilar.status()+" "+pilar.erro()+" "+mob.position()+" tempo="+tempo[0];
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO && !mob.isNoGravity() && mob.getHealth()==vida,msg);
            if (estado==null && pilar.ativo()) {
                t.assertTrue(breve && tempo[0]>=7 && Quebra.pontoDeCorte(n,mob,alvo)!=null,msg);
                recuperou[0]=true;
                pilar.interromper();
            }
            if (pilar.ativo()) return;
            t.assertTrue(tempo[0]>=7 && recuperou[0]==breve && mob.blockPosition().equals(base)
                && pilar.podeTentar(base,alvo)==breve && pilar.podeTentar(base.east(),alvo)
                && b.bolsa.countItem(Items.COBBLESTONE)==5 && n.getBlockState(alvo).is(Blocks.DIAMOND_ORE)
                && (breve || n.getBlockState(obstaculo).is(Blocks.STONE)),msg);
            System.out.println("MIRA_OK breve="+breve+" "+msg);
            b.remover();
            n.removeBlock(alvo,false);
            n.removeBlock(obstaculo,false);
            n.removeBlock(base.below(),false);
            t.succeed();
        });
    }

    @GameTest(maxTicks=400) public void terraMudaDurantePilar(GameTestHelper t) { transforma(t,false); }
    @GameTest(maxTicks=400) public void naoDesmontaVidroAlheio(GameTestHelper t) { transforma(t,true); }

    private void transforma(GameTestHelper t,boolean troca) {
        int y=troca?120:152;
        t.setBlock(1,y,3,Blocks.BEDROCK);
        var mob=t.spawn(EntityTypes.EVOKER,1,y+1,3);
        Bot.prepararCorpo(mob);
        var b=new Bot(mob);
        b.vooHabilitado(false);
        b.setSeguindo(false);
        var n=t.getLevel();
        var base=mob.blockPosition();
        var alvo=base.above(8);
        n.setBlockAndUpdate(alvo,Blocks.IRON_ORE.defaultBlockState());
        var bolsa=b.bolsa;
        bolsa.setItem(1,new ItemStack(Items.DIRT,3));
        bolsa.pilar.iniciar(base,alvo,3);
        boolean[] etapas={false,false,false};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            if (!etapas[0] && n.getBlockState(base).is(Blocks.DIRT)) {
                n.setBlockAndUpdate(base,Blocks.GRASS_BLOCK.defaultBlockState());
                etapas[0]=true;
            }
            if (etapas[1] && !etapas[2] && mob.onGround() && mob.blockPosition().equals(base.above(2))) {
                n.setBlockAndUpdate(base,Blocks.PODZOL.defaultBlockState());
                n.setBlockAndUpdate(base.above(),(troca?Blocks.GLASS:Blocks.GRASS_BLOCK).defaultBlockState());
                etapas[2]=true;
            }
            var r=bolsa.pilar.tick(alvo);
            String msg=bolsa.pilar.status()+" "+bolsa.pilar.erro()+" "+mob.position();
            t.assertTrue(mob.getHealth()==vida && !mob.isNoGravity(),msg);
            if (r==Trabalho.Estado.PAUSADO) {
                t.assertTrue(troca && etapas[2] && n.getBlockState(base.above()).is(Blocks.GLASS)
                    && bolsa.countItem(Items.DIRT)==1,msg);
                n.removeBlock(base.above(),false);
                n.removeBlock(base,false);
            } else if (r==null && bolsa.pilar.ativo()) {
                t.assertTrue(etapas[0] && bolsa.pilar.integro(),msg);
                etapas[1]=true;
                bolsa.pilar.interromper();
                return;
            } else if (bolsa.pilar.ativo()) return;
            else t.assertTrue(!troca && etapas[2] && mob.blockPosition().equals(base) && bolsa.countItem(Items.DIRT)==3
                && n.getBlockState(base).isAir() && !bolsa.ponte(base),msg);
            System.out.println("APOIO_OK subida e descida vidro="+troca+" "+msg);
            b.remover();
            n.removeBlock(alvo,false);
            n.removeBlock(base.below(),false);
            t.succeed();
        });
    }
}
