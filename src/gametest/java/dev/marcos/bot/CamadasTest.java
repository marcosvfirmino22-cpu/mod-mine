package dev.marcos.bot;

import java.util.HashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class CamadasTest {
    private static final class Cenario {
        final Bot b;
        final ServerLevel n;
        final BlockPos canto,entrada;
        final HashSet<BlockPos> obra=new HashSet<>();
        Escavar tarefa;
        Cenario(GameTestHelper t,int id,int altura,int fundo) {
            this(t,id,altura,fundo,10,4);
        }
        Cenario(GameTestHelper t,int id,int altura,int fundo,int distancia,int z) {
            n=t.getLevel();
            var mob=t.spawn(EntityTypes.EVOKER,1,1,2);
            Bot.prepararCorpo(mob);
            b=new Bot(mob);
            b.vooHabilitado(false);
            b.setSeguindo(false);
            b.bolsa.setItem(0,new ItemStack(Items.IRON_PICKAXE));
            int x=mob.getBlockX()>>4;
            canto=Escavar.canto(x+Math.floorMod(id-x,8),(mob.getBlockZ()>>4)+distancia);
            entrada=canto.offset(-1,altura,z);
            b.bolsa.regioes.acompanhar(n,entrada);
            por(entrada.below(),Blocks.BEDROCK.defaultBlockState());
            mob.snapTo(entrada.getX()+0.5,altura,entrada.getZ()+0.5,0,0);
            tarefa=new Escavar(b.bolsa,canto,fundo);
        }
        void por(BlockPos p,BlockState estado) {
            n.setBlockAndUpdate(p,estado);
            obra.add(p);
        }
        void planta(BlockPos p,boolean molhada) {
            por(p.below(),Blocks.CLAY.defaultBlockState());
            if (molhada) for (var d:Direction.Plane.HORIZONTAL)
                por(p.relative(d),Blocks.BEDROCK.defaultBlockState());
            por(p,Blocks.BIG_DRIPLEAF.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,molhada));
        }
        Trabalho.Estado rodar(GameTestHelper t) {
            var mob=b.corpo();
            b.bolsa.regioes.acompanhar(n,mob.blockPosition());
            var r=tarefa.tick();
            t.assertTrue(!mob.isNoGravity() && !mob.isInWater() && t.getTick()<680,msg());
            return r;
        }
        String msg() { return tarefa.descricao()+" "+tarefa.bloqueio()+" "+b.corpo().position(); }
        void fim(GameTestHelper t,String nome) {
            System.out.println("CAMADAS_OK "+nome+" "+msg());
            b.remover();
            for (var p:obra) n.removeBlock(p,false);
            t.succeed();
        }
    }

    @GameTest(maxTicks=700) public void superficieComDripleafDistante(GameTestHelper t) { superficie(t,false); }
    @GameTest(maxTicks=700) public void retomaCamadaAntiga(GameTestHelper t) { superficie(t,true); }
    private void superficie(GameTestHelper t,boolean antigo) {
        var c=new Cenario(t,antigo?1:0,78,10);
        var planta=c.canto.offset(1,12,4);
        c.planta(planta,true);
        var alto=c.entrada.east(2).above(10);
        var perto=c.entrada.east();
        c.por(alto,Blocks.IRON_ORE.defaultBlockState());
        c.por(perto,Blocks.GLASS.defaultBlockState());
        if (antigo) {
            var salvo=new CompoundTag();
            salvo.putLong("chunk",c.canto.asLong());
            salvo.putInt("camada",12);
            salvo.putInt("fundo",10);
            salvo.putLongArray("pendentes",new long[]{alto.asLong()});
            c.tarefa=Escavar.restaurar(c.b.bolsa,salvo);
            c.tarefa.retomar();
        }
        t.onEachTick(()->{
            var estado=c.rodar(t);
            t.assertTrue(c.n.getBlockState(planta).is(Blocks.BIG_DRIPLEAF)
                && !c.tarefa.descricao().contains("• Y 12 até") && estado!=Trabalho.Estado.TERMINOU,c.msg());
            if (estado!=Trabalho.Estado.PAUSADO) return;
            t.assertTrue(c.n.getBlockState(perto).isAir() && c.tarefa.bloqueio().contains(alto.toShortString())
                && !c.tarefa.bloqueio().contains(planta.toShortString()),c.msg());
            c.fim(t,antigo?"retomada Y 12":"superfície Y 78");
        });
    }

    @GameTest(maxTicks=700) public void folhaSeca(GameTestHelper t) { folha(t,2,false,true); }
    @GameTest(maxTicks=700) public void folhaNaAgua(GameTestHelper t) { folha(t,3,true,true); }
    @GameTest(maxTicks=700) public void folhaSemContencao(GameTestHelper t) { folha(t,4,true,false); }
    @GameTest(maxTicks=700) public void folhaAntesDaParede(GameTestHelper t) { folha(t,6,true,true); }

    @GameTest(maxTicks=700) public void vaoNaoAtivaAlertaDistante(GameTestHelper t) {
        var c=new Cenario(t,7,78,10);
        var planta=c.canto.offset(1,12,4);
        c.planta(planta,true);
        t.onEachTick(()->{
            var estado=c.rodar(t);
            t.assertTrue(estado!=Trabalho.Estado.TERMINOU && c.n.getBlockState(planta).is(Blocks.BIG_DRIPLEAF),c.msg());
            if (estado!=Trabalho.Estado.PAUSADO) return;
            t.assertTrue(c.tarefa.descricao().contains("Descida a partir de Y 78")
                && c.tarefa.bloqueio().contains("descida segura") && c.tarefa.bloqueio().contains(c.entrada.toShortString())
                && !c.tarefa.bloqueio().contains(planta.toShortString()),c.msg());
            c.fim(t,"vão até a planta Y 12");
        });
    }

    private void folha(GameTestHelper t,int id,boolean molhada,boolean conter) {
        var c=new Cenario(t,id,13,12);
        var p=c.entrada.east(2).below();
        c.planta(p,molhada);
        if (id==6) c.por(p.west(),Blocks.STONE.defaultBlockState());
        c.b.bolsa.conterLiquidos=conter;
        c.b.bolsa.setItem(2,new ItemStack(Items.COBBLESTONE,4));
        boolean[] vedou={false};
        t.onEachTick(()->{
            var estado=c.rodar(t);
            vedou[0]|=c.n.getBlockState(p).is(Blocks.COBBLESTONE);
            if (id==6 && !vedou[0]) t.assertTrue(c.n.getBlockState(p.west()).is(Blocks.STONE),c.msg());
            if (estado==Trabalho.Estado.TRABALHANDO) return;
            if (conter) t.assertTrue(estado==Trabalho.Estado.TERMINOU && c.n.getBlockState(p).isAir()
                && vedou[0]==molhada && c.n.getBlockState(p.below()).is(Blocks.CLAY),c.msg());
            else t.assertTrue(estado==Trabalho.Estado.PAUSADO && c.n.getBlockState(p).is(Blocks.BIG_DRIPLEAF)
                && c.tarefa.bloqueio().contains("big_dripleaf") && !vedou[0],c.msg());
            if (id==6) t.assertTrue(c.n.getBlockState(p.west()).isAir(),c.msg());
            c.fim(t,"Dripleaf água="+molhada+" conter="+conter+" lateral="+(id==6));
        });
    }

    @GameTest(maxTicks=700) public void desceAntesDeMinerar(GameTestHelper t) {
        var c=new Cenario(t,5,78,72);
        for (int i=1;i<=5;i++) c.por(c.entrada.east(i).below(i+1),Blocks.BEDROCK.defaultBlockState());
        var alvo=c.entrada.east(5).south().below(6);
        c.por(alvo,Blocks.IRON_ORE.defaultBlockState());
        boolean[] desceu={false};
        t.onEachTick(()->{
            var estado=c.rodar(t);
            desceu[0]|=c.b.corpo().getBlockY()<=75;
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO && (desceu[0] || c.n.getBlockState(alvo).is(Blocks.IRON_ORE)),c.msg());
            if (estado!=Trabalho.Estado.TERMINOU) return;
            t.assertTrue(desceu[0] && c.b.bolsa.countItem(Items.RAW_IRON)==1 && c.b.corpo().blockPosition().equals(c.entrada),c.msg());
            c.fim(t,"descida a pé");
        });
    }

    @GameTest(maxTicks=700) public void degrauNaBordaERetomada(GameTestHelper t) { continuarEscada(t,true); }
    @GameTest(maxTicks=700) public void doisDegrausNaQuina(GameTestHelper t) { continuarEscada(t,false); }

    private void continuarEscada(GameTestHelper t,boolean borda) {
        var c=new Cenario(t,borda?1:2,74,69,15,15);
        var de=c.entrada.east();
        var primeiro=(borda?c.entrada:de).north().below(2);
        var segundo=borda?primeiro.east().below():primeiro.north().below();
        var alvo=segundo.east().below(2);
        if (borda) c.por(primeiro,Blocks.BEDROCK.defaultBlockState());
        else {
            c.por(de.below(),Blocks.BEDROCK.defaultBlockState());
            c.b.corpo().snapTo(de.getX()+0.5,74,de.getZ()+0.5,0,0);
            c.por(primeiro.below(),Blocks.BEDROCK.defaultBlockState());
            c.obra.add(primeiro);
            c.b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,2));
        }
        c.por(segundo.below(),Blocks.BEDROCK.defaultBlockState());
        c.obra.add(segundo);
        c.por(alvo,Blocks.IRON_ORE.defaultBlockState());
        float vida=c.b.corpo().getHealth();
        boolean[] viu={false,false,false};
        t.onEachTick(()->{
            var estado=c.rodar(t);
            var mob=c.b.corpo();
            viu[0]|=mob.onGround() && mob.blockPosition().equals(primeiro.above()) && Math.abs(mob.getY()-73)<0.001;
            viu[1]|=mob.onGround() && mob.blockPosition().equals(segundo.above()) && Math.abs(mob.getY()-72)<0.001;
            t.assertTrue(mob.getHealth()==vida && mob.getY()>=71.99 && (viu[1] || c.n.getBlockState(alvo).is(Blocks.IRON_ORE)),c.msg());
            if (estado==Trabalho.Estado.PAUSADO) {
                t.assertTrue(borda && viu[0] && !viu[2] && c.tarefa.bloqueio().contains("Falta um bloco"),c.msg());
                viu[2]=true;
                c.b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,1));
                c.tarefa.retomar();
            }
            if (estado!=Trabalho.Estado.TERMINOU) return;
            var salvo=new CompoundTag();
            c.tarefa.salvar(salvo);
            var recarregada=Escavar.restaurar(c.b.bolsa,salvo);
            t.assertTrue(viu[0] && viu[1] && viu[2]==borda && c.b.bolsa.countItem(Items.RAW_IRON)==1
                && c.b.bolsa.countItem(Items.COBBLESTONE)==0 && recarregada.degrau(segundo)
                && c.n.getBlockState(primeiro).is(borda?Blocks.BEDROCK:Blocks.COBBLESTONE)
                && c.n.getBlockState(segundo).is(Blocks.COBBLESTONE)
                && new Caminho(c.n,c.canto,c.entrada).voltarPossivel(mob.blockPosition(),null),c.msg());
            c.fim(t,"DESCIDA_OK borda="+borda);
        });
    }

    @GameTest(maxTicks=700) public void desceAntesDeCriarPonteAlta(GameTestHelper t) { voltarAosDegraus(t,63); }
    @GameTest(maxTicks=700) public void procuraEscadaAlemDeOitoBlocos(GameTestHelper t) { voltarAosDegraus(t,62); }

    private void voltarAosDegraus(GameTestHelper t,int y) {
        var c=new Cenario(t,y==63?3:4,66,y,20,1);
        // Posição local de -190, 66, -115. Uma ponte antiga termina longe da
        // parede com os dois apoios de terra. O piso inferior só liga por lá.
        var de=c.canto.offset(2,66,13);
        var a=c.entrada.east().below();
        var b=a.east();
        var falta=b.south().below();
        c.por(a,Blocks.GRASS_BLOCK.defaultBlockState());
        c.por(b,Blocks.DIRT.defaultBlockState());
        for (int i=1;i<=13;i++) {
            var piso=c.canto.offset(2,65,i);
            c.por(piso,Blocks.COBBLESTONE.defaultBlockState());
            c.b.bolsa.marcarPonte(piso);
        }
        var teto=c.canto.offset(2,65,3);
        var dados=c.b.salvar();
        if (y==62) dados.remove("piso/minecraft:cobblestone"); // mundo salvo na 0.18.2
        c.b.carregar(dados);
        t.assertTrue(c.b.bolsa.trechoDePonte(teto),"Perdeu a ponte ao carregar");
        c.por(falta.below(),Blocks.BEDROCK.defaultBlockState());
        for (int i=1;i<=11;i++) c.por(c.canto.offset(i,y,3),Blocks.BEDROCK.defaultBlockState());
        var alvo=c.canto.offset(12,y,3);
        c.por(alvo,Blocks.IRON_ORE.defaultBlockState());
        c.obra.add(falta);
        c.obra.add(falta.south().below());
        var mob=c.b.corpo();
        mob.snapTo(de.getX()+0.5,66,de.getZ()+0.5,0,0);
        c.b.bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,32));
        var salvo=new CompoundTag();
        c.tarefa.salvar(salvo);
        salvo.putInt("camada",y);
        salvo.putLong("saidaPe",c.entrada.asLong());
        salvo.putInt("escada",59);
        salvo.putLongArray("pisosSaida",new long[]{a.asLong(),b.asLong()});
        c.tarefa=Escavar.restaurar(c.b.bolsa,salvo);
        c.tarefa.retomar();
        boolean[] passou={false,false};
        float vida=mob.getHealth();
        t.onEachTick(()->{
            var estado=c.rodar(t);
            passou[0]|=mob.blockPosition().equals(b.above()) && mob.onGround();
            passou[1]|=mob.blockPosition().equals(falta.above()) && mob.onGround();
            var msg=c.msg()+" saldo="+Ponte.blocos(c.b.bolsa)+" tick="+t.getTick();
            t.assertTrue(estado!=Trabalho.Estado.PAUSADO && mob.getHealth()==vida && !msg.contains("Ponte ")
                && Ponte.blocos(c.b.bolsa)>=32-(64-y) && Mochila.mesmoMaterial(c.n,b,Blocks.DIRT),msg);
            if (estado!=Trabalho.Estado.TERMINOU) return;
            t.assertTrue(passou[0] && passou[1] && mob.blockPosition().equals(c.entrada)
                && c.b.bolsa.countItem(Items.RAW_IRON)==1 && Ponte.blocos(c.b.bolsa)==33-(64-y)
                && c.n.getBlockState(teto).isAir() && !c.b.bolsa.ponte(teto)
                && c.n.getBlockState(teto.north()).is(Blocks.COBBLESTONE)
                && c.n.getBlockState(teto.south()).is(Blocks.COBBLESTONE)
                && c.n.getBlockState(falta).is(Blocks.COBBLESTONE) && c.tarefa.degrau(falta),msg);
            c.fim(t,"TRAJETO_OK camada="+y);
        });
    }

    @GameTest(maxTicks=700) public void drenaDuasAlturas(GameTestHelper t) { drenar(t,0); }
    @GameTest(maxTicks=700) public void reutilizaOInicioDoCanal(GameTestHelper t) { drenar(t,1); }
    @GameTest(maxTicks=700) public void retomaDebaixoDasTampas(GameTestHelper t) { drenar(t,2); }
    @GameTest(maxTicks=700) public void canaisEntreTerraEGrama(GameTestHelper t) { drenar(t,3); }

    private void drenar(GameTestHelper t,int caso) {
        boolean curto=caso==1, salvo=caso==2, canais=caso==3;
        int topo=curto?60:61, comprimento=curto?5:3, largura=curto?1:canais?3:2, estoque=curto?2:16;
        var c=new Cenario(t,caso,topo+1,59,37,6);
        var bolsa=c.b.bolsa;
        bolsa.setItem(1,new ItemStack(Items.COBBLESTONE,estoque));
        var inicio=c.canto.offset(2,60,6);
        var fontes=new HashSet<BlockPos>();
        var tampas=new HashSet<BlockPos>();
        for (int x=-2;x<=comprimento;x++) for (int z=-1;z<=largura;z++) {
            var p=inicio.offset(x,0,z);
            c.por(p.below(),Blocks.BEDROCK.defaultBlockState());
            for (int h=0;h<=topo-60;h++) {
                var v=p.above(h);
                if (x<0 || x==comprimento || z<0 || z==largura)
                    c.por(v,Blocks.BEDROCK.defaultBlockState());
                else if (h==1 && (salvo || (canais && z!=1))) tampas.add(v);
                else fontes.add(v);
            }
        }
        c.por(inicio.below(),Blocks.IRON_ORE.defaultBlockState());
        for (var p:fontes) c.por(p,Blocks.WATER.defaultBlockState());
        if (salvo) tampas.add(inicio.north().above(2));
        for (var p:tampas) {
            var bloco=canais?Blocks.DIRT:Blocks.COBBLESTONE;
            c.por(p,canais && p.getX()%2==0?Blocks.GRASS_BLOCK.defaultBlockState():bloco.defaultBlockState());
            bolsa.barreiras.put(p,bloco);
        }
        if (salvo) {
            var dados=new CompoundTag();
            c.tarefa.salvar(dados);
            dados.putInt("camada",60);
            c.tarefa=Escavar.restaurar(bolsa,dados);
            c.tarefa.retomar();
        }
        var vedadas=new HashSet<BlockPos>();
        var mob=c.b.corpo();
        float vida=mob.getHealth();
        t.onEachTick(()->{
            var r=c.rodar(t);
            for (var p:fontes) if (bolsa.barreiras.containsKey(p) && Caminho.piso(c.n,p)) vedadas.add(p);
            var msg="Drenagem "+caso+" "+c.msg()+" vedadas="+vedadas.size()+" saldo="+Ponte.blocos(bolsa)+" tick="+t.getTick();
            t.assertTrue(r!=Trabalho.Estado.PAUSADO && r!=Trabalho.Estado.LOTADO && mob.getHealth()==vida,msg);
            if (r!=Trabalho.Estado.TERMINOU) return;
            t.assertTrue(vedadas.equals(fontes) && bolsa.barreiras.isEmpty()
                && fontes.stream().allMatch(p->c.n.getBlockState(p).isAir())
                && tampas.stream().allMatch(p->c.n.getBlockState(p).isAir())
                && Ponte.blocos(bolsa)==estoque+tampas.size() && bolsa.countItem(Items.RAW_IRON)==1
                && mob.onGround() && mob.blockPosition().equals(c.entrada),msg);
            c.fim(t,"DRENAGEM_OK "+msg);
        });
    }
}
