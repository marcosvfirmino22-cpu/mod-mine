package dev.marcos.bot;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;

/**
 * Último recurso para chegar a um destino: cava terreno natural, coloca pisos e
 * degraus e sobe em pilar. Posições da rota são sempre os pés do ajudante.
 */
final class Abertura {
    private static final int LIMITE=12000, ALCANCE=40, CUSTO_CAVAR=40, CUSTO_COLOCAR=60;
    /** Lista fechada: na dúvida (tábuas, vidro, pedregulho, troncos...), o bot desvia. */
    private static final Set<Block> NATURAIS=Set.of(
        Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.DEEPSLATE, Blocks.TUFF,
        Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT,
        Blocks.ROOTED_DIRT, Blocks.PODZOL, Blocks.MYCELIUM, Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.CLAY,
        Blocks.GRAVEL, Blocks.SAND, Blocks.RED_SAND, Blocks.SANDSTONE, Blocks.RED_SANDSTONE,
        Blocks.TERRACOTTA, Blocks.NETHERRACK, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.END_STONE,
        Blocks.SNOW_BLOCK, Blocks.SNOW,
        Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
        Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE,
        Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
        Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
        Blocks.NETHER_QUARTZ_ORE, Blocks.NETHER_GOLD_ORE);

    static boolean natural(Block b) { return NATURAIS.contains(b); }

    private record No(BlockPos pos, int custo, int total) {}

    private final Mochila bolsa;
    private final Mob mob;
    private final ServerLevel mundo;
    private final Quebra quebra;
    private final Vedacao vedacao;
    private final BlockPos alvo;
    private final boolean solido;
    private List<BlockPos> rota;
    private int passo=1, tempo, refeitas, espera;
    private String erro;

    private Abertura(Mochila bolsa, BlockPos alvo) {
        this.bolsa=bolsa;
        mob=bolsa.corpo;
        mundo=(ServerLevel)mob.level();
        quebra=new Quebra(bolsa);
        vedacao=new Vedacao(bolsa);
        this.alvo=alvo.immutable();
        solido=mundo.isLoaded(alvo) && !mundo.getBlockState(alvo).getCollisionShape(mundo,alvo).isEmpty();
    }

    /** Devolve null quando não há rota ou quando já não há nada para fazer. */
    static Abertura planejar(Mochila bolsa, BlockPos alvo) {
        var a=new Abertura(bolsa,alvo);
        var mob=bolsa.corpo;
        if (!bolsa.cavar || !mob.onGround() || !Caminho.seguro(a.mundo,mob.blockPosition())) return null;
        a.rota=a.buscar(mob.blockPosition());
        if (a.rota==null || (a.rota.size()==1 && a.revelar(a.rota.getFirst())==null)) return null;
        // Não comece uma obra que os blocos da mochila não conseguem terminar.
        if (!a.temBlocos()) return null;
        return a;
    }

    String erro() { return erro; }
    String status() { return " • Abrindo caminho "+Math.min(passo,rota.size()-1)+"/"+(rota.size()-1)+vedacao.status(); }
    void cancelar() { quebra.limpar(); vedacao.limpar(); }

    private boolean material() { return Ponte.blocos(bolsa)>0; }

    private boolean temBlocos() {
        int total=0;
        boolean lava=false;
        var barreiras=new HashSet<BlockPos>();
        for (int i=1;i<rota.size();i++) {
            var de=rota.get(i-1);
            var para=rota.get(i);
            boolean vertical=de.getX()==para.getX() && de.getZ()==para.getZ();
            for (var v:vazios(de,para)) {
                if (Caminho.livre(mundo,v)) continue;
                if (!mundo.getFluidState(v).isEmpty()) barreiras.add(v);
                for (var d:Direction.values())
                    if (!mundo.getFluidState(v.relative(d)).isEmpty()) barreiras.add(v.relative(d));
            }
            if (vertical ? para.getY()<=de.getY() : Caminho.piso(mundo,para.below())) continue;
            total++;
            lava|=pertoDeLava(vertical ? de : para.below());
        }
        return total+barreiras.size()<=Ponte.blocos(bolsa,!lava && barreiras.isEmpty());
    }

    /** Tábuas queimam: não as use com lava por perto. */
    private boolean pertoDeLava(BlockPos p) {
        for (var v:BlockPos.betweenClosed(p.offset(-2,-4,-2),p.offset(2,1,2)))
            if (!mundo.isLoaded(v) || mundo.getFluidState(v).is(FluidTags.LAVA)) return true;
        return false;
    }

    private boolean chegou(BlockPos p) {
        int dx=Math.abs(p.getX()-alvo.getX()), dz=Math.abs(p.getZ()-alvo.getZ()), dy=alvo.getY()-p.getY();
        if (!solido) return dx+dz+Math.abs(dy)<=2;
        boolean junto=dx+dz==1 && dy>=-1 && dy<=2, acima=dx+dz==0 && dy==2;
        if (!junto && !acima) return false;
        var falta=revelar(p);
        return falta==null || Caminho.livre(mundo,falta) || cavavel(falta);
    }

    /** Bloco que esconde a face do alvo para quem está em p. */
    private BlockPos revelar(BlockPos p) {
        if (!solido) return null;
        int dy=alvo.getY()-p.getY();
        var v=dy==2 && (p.getX()!=alvo.getX() || p.getZ()!=alvo.getZ()) ? p.above(2) : dy==-1 ? alvo.above() : null;
        return v==null || Caminho.livre(mundo,v) ? null : v;
    }

    private boolean cavavel(BlockPos p) {
        if (bolsa.bot!=null && bolsa.bot.preservarNaEntrega(p)) return false;
        if (p.equals(alvo) || !bolsa.podeQuebrar(mundo,p)) return false;
        var b=mundo.getBlockState(p);
        // Um espaço cheio de líquido é tapado primeiro e depois cavado como obra própria.
        boolean liquido=Vedacao.temBlocos(bolsa) && Vedacao.tapavel(bolsa,mundo,p);
        if (liquido) return true;
        boolean folha=b.getBlock() instanceof LeavesBlock && !b.getValue(LeavesBlock.PERSISTENT);
        if (!folha && !bolsa.ponte(p) && !NATURAIS.contains(b.getBlock())) return false;
        if (b.hasBlockEntity() || b.getDestroySpeed(mundo,p)<0 || !b.getFluidState().isEmpty()) return false;
        for (var d:Direction.values()) {
            var v=p.relative(d);
            if (!mundo.isLoaded(v) || mundo.getBlockState(v).hasBlockEntity()) return false;
            if (!mundo.getFluidState(v).isEmpty()
                    && !(Vedacao.temBlocos(bolsa) && Vedacao.tapavel(bolsa,mundo,v))) return false;
        }
        // Não solte areia ou cascalho sobre a própria cabeça.
        if (mundo.getBlockState(p.above()).getBlock() instanceof FallingBlock) return false;
        return !Caminho.pisoDeJogador(mundo,p);
    }

    private boolean colocavel(BlockPos p) {
        if (bolsa.bot!=null && bolsa.bot.preservarNaEntrega(p)) return false;
        if (p.equals(alvo) || !bolsa.podeQuebrar(mundo,p) || !Caminho.livre(mundo,p)
                || !mundo.getBlockState(p).canBeReplaced()) return false;
        for (int i=1;i<=3;i++) if (mundo.getFluidState(p.below(i)).is(FluidTags.LAVA)) return false;
        return true;
    }

    /** Células que precisam estar vazias para ir de um ponto ao seguinte, de cima para baixo. */
    private static List<BlockPos> vazios(BlockPos de, BlockPos para) {
        if (de.getX()==para.getX() && de.getZ()==para.getZ())
            return para.getY()>de.getY() ? List.of(de.above(2)) : List.of(para);
        if (para.getY()>de.getY()) return List.of(de.above(2),para.above(),para);
        if (para.getY()<de.getY()) return List.of(para.above(2),para.above(),para);
        return List.of(para.above(),para);
    }

    /** Custo do movimento, ou -1 quando não é seguro. */
    private int custo(BlockPos de, BlockPos para) {
        if (para.equals(alvo) || para.below().equals(alvo) || para.above().equals(alvo)) return -1;
        boolean vertical=de.getX()==para.getX() && de.getZ()==para.getZ();
        int custo=10+(para.getY()!=de.getY() ? 4 : 0);
        for (var v:vazios(de,para)) {
            if (Caminho.livre(mundo,v)) continue;
            if (!cavavel(v)) return -1;
            custo+=CUSTO_CAVAR;
            if (!mundo.getFluidState(v).isEmpty()) custo+=CUSTO_COLOCAR;
        }
        if (vertical && para.getY()>de.getY()) {
            // Pilar: o bloco vai onde estão os pés, com o ajudante no ar.
            return material() && mundo.getBlockState(de).canBeReplaced() ? custo+CUSTO_COLOCAR : -1;
        }
        var piso=para.below();
        // Descer na vertical só um bloco, sobre um piso que já existe.
        if (vertical) return Caminho.piso(mundo,piso) ? custo : -1;
        if (!Caminho.piso(mundo,piso)) {
            if (!material() || !colocavel(piso)) return -1;
            custo+=CUSTO_COLOCAR;
        }
        return custo;
    }

    private int estimativa(BlockPos p) {
        int dx=Math.abs(p.getX()-alvo.getX()), dz=Math.abs(p.getZ()-alvo.getZ()), dy=Math.abs(alvo.getY()-p.getY());
        return 10*Math.max(0,Math.max(dx+dz,dy)-2);
    }

    private List<BlockPos> buscar(BlockPos inicio) {
        var fila=new PriorityQueue<No>(Comparator.comparingInt(No::total));
        var menor=new HashMap<BlockPos,Integer>();
        var anterior=new HashMap<BlockPos,BlockPos>();
        fila.add(new No(inicio,0,estimativa(inicio)));
        menor.put(inicio,0);
        for (int vistos=0;!fila.isEmpty() && vistos<LIMITE;vistos++) {
            var no=fila.remove();
            if (no.custo>menor.get(no.pos)) continue;
            if (chegou(no.pos)) {
                var caminho=new ArrayList<BlockPos>();
                for (var p=no.pos;p!=null;p=anterior.get(p)) caminho.add(p);
                Collections.reverse(caminho);
                return caminho;
            }
            var vizinhos=new ArrayList<BlockPos>(14);
            for (var d:Direction.Plane.HORIZONTAL)
                for (int dy=-1;dy<=1;dy++) vizinhos.add(no.pos.relative(d).above(dy));
            vizinhos.add(no.pos.above());
            vizinhos.add(no.pos.below());
            for (var v:vizinhos) {
                if (v.distManhattan(inicio)>ALCANCE || !mundo.isLoaded(v) || !mundo.getWorldBorder().isWithinBounds(v))
                    continue;
                int c=custo(no.pos,v);
                if (c<0 || no.custo+c>=menor.getOrDefault(v,Integer.MAX_VALUE)) continue;
                menor.put(v,no.custo+c);
                anterior.put(v,no.pos);
                fila.add(new No(v,no.custo+c,no.custo+c+estimativa(v)));
            }
        }
        return null;
    }

    private boolean falha(String causa) {
        erro=causa;
        quebra.limpar();
        mob.getNavigation().stop();
        return false;
    }

    private boolean refazer() {
        quebra.limpar();
        if (++refeitas>6) return falha("Não consegui avançar ao abrir o caminho.");
        if (!mob.onGround()) return true;
        var nova=buscar(mob.blockPosition());
        if (nova==null) return falha("O caminho mudou e não achei outra passagem segura.");
        rota=nova;
        passo=1;
        tempo=0;
        return true;
    }

    private boolean cavar(BlockPos p) {
        if (!mob.onGround()) return true;
        if (!cavavel(p)) return refazer();
        var liquidos=Vedacao.tapavel(bolsa,mundo,p) ? List.of(p) : Vedacao.vizinhos(mundo,p);
        if (!liquidos.isEmpty()) {
            quebra.limpar();
            if (!vedacao.conter(liquidos,null,p)) return falha(vedacao.erro());
            tempo=0;
            return true;
        }
        var mira=Quebra.pontoDeCorte(mundo,mob,p);
        if (mira==null) return refazer();
        tempo=0;
        return switch (quebra.cortar(p,mira,true)) {
            case LOTADO -> falha("Mochila lotada ao abrir o caminho.");
            case FERRAMENTA -> falha("Preciso de uma picareta para abrir o caminho.");
            case BLOQUEADO -> falha("Não posso quebrar o bloco em "+p.toShortString()+".");
            default -> true;
        };
    }

    private boolean colocar(BlockPos p) {
        int slot=Ponte.slotMaterial(bolsa,!pertoDeLava(p));
        if (slot<0) return falha("Faltam blocos. Coloque pedregulho ou terra na mochila.");
        if (!mundo.getEntities(mob,new net.minecraft.world.phys.AABB(p)).isEmpty())
            return falha("Há uma entidade no espaço da construção em "+p.toShortString()+".");
        var bloco=((BlockItem)bolsa.getItem(slot).getItem()).getBlock();
        if (!mundo.setBlockAndUpdate(p,bloco.defaultBlockState())) return falha("Não consegui colocar o bloco.");
        bolsa.consumirBloco(slot);
        bolsa.marcarPonte(p);
        mob.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT,true);
        espera=4;
        return true;
    }

    private void andar(BlockPos p) {
        mob.getMoveControl().setWantedPosition(p.getX()+0.5,p.getY(),p.getZ()+0.5,Bot.PASSO);
    }

    private boolean centrado(BlockPos p) {
        double dx=mob.getX()-p.getX()-0.5, dz=mob.getZ()-p.getZ()-0.5;
        return dx*dx+dz*dz<=0.04;
    }

    /** Um tick. Falso quando falhou (veja erro); ao terminar, terminou() é verdadeiro. */
    boolean tick() {
        if (!bolsa.cavar) return falha("Abrir caminho foi desativado.");
        if (vedacao.esperar()) return true;
        mob.getNavigation().stop();
        if (quebra.esperar()) return true;
        if (espera>0) { espera--; return true; }
        if (++tempo>200) return refazer();
        if (passo>=rota.size()) {
            var falta=revelar(rota.getLast());
            if (falta!=null) return cavar(falta);
            if (Vedacao.recolher(bolsa,quebra)) { tempo=0; return true; }
            fim=true;
            return true;
        }
        var de=rota.get(passo-1);
        var para=rota.get(passo);
        var aqui=mob.blockPosition();
        if (aqui.equals(para) && mob.onGround()) {
            passo++;
            tempo=0;
            return true;
        }
        boolean pilar=de.getX()==para.getX() && de.getZ()==para.getZ() && para.getY()>de.getY();
        if (mob.onGround() && !aqui.equals(de) && !aqui.equals(para) && (Math.abs(aqui.getY()-de.getY())>1 || aqui.distManhattan(de)>1))
            return refazer();
        for (var v:vazios(de,para)) {
            // No pilar, o próprio bloco colocado ocupa a posição de partida.
            if (!Caminho.livre(mundo,v)) return cavar(v);
        }
        if (pilar) {
            if (Caminho.piso(mundo,de)) { andar(para); return true; }
            if (mob.onGround()) {
                if (!centrado(de)) andar(de);
                else mob.getJumpControl().jump();
                return true;
            }
            if (mob.getY()>=de.getY()+1.0) return colocar(de);
            return true;
        }
        var piso=para.below();
        if (!Caminho.piso(mundo,piso)) {
            if (!colocavel(piso)) return refazer();
            if (mob.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(piso))) { andar(de); return true; }
            return colocar(piso);
        }
        andar(para);
        return true;
    }

    private boolean fim;
    boolean terminou() { return fim; }
}
