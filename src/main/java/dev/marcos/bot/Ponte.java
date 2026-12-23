package dev.marcos.bot;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.AABB;

/** Constrói somente depois de esgotar o caminho a pé. Coordenadas do tabuleiro são blocos, não pés. */
final class Ponte {
    private static final int MAXIMO = 16;
    private static final List<net.minecraft.world.item.Item> MATERIAIS = List.of(
        Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.STONE,
        Items.ANDESITE, Items.GRANITE, Items.DIORITE, Items.TUFF, Items.NETHERRACK, Items.BLACKSTONE);
    private final Mochila bolsa;
    private final ServerLevel mundo;
    private Trecho plano;
    private int feitos, espera, tempo;
    private String erro;

    Ponte(Mochila bolsa) {
        this.bolsa=bolsa;
        mundo=(ServerLevel)bolsa.corpo.level();
    }
    private record Trecho(BlockPos inicio, Direction dir, BlockPos primeiro, int tamanho, BlockPos margem) {
        BlockPos bloco(int i) { return primeiro.relative(dir,i); }
        BlockPos apoio(int i) { return i==0 ? inicio : bloco(i-1).above(); }
    }

    boolean ativa() { return plano!=null; }
    String erro() { return erro; }
    String status() { return ativa() ? " • Ponte "+feitos+"/"+plano.tamanho : ""; }
    void limpar() { plano=null; erro=null; feitos=espera=tempo=0; }
    private boolean falha(String causa) {
        bolsa.corpo.getNavigation().stop();
        limpar();
        erro=causa;
        return false;
    }

    private int disponivel(int i) {
        var pilha=bolsa.getItem(i);
        if (pilha.isEmpty() || !MATERIAIS.contains(pilha.getItem())
                || !ItemStack.isSameItemSameComponents(pilha,new ItemStack(pilha.getItem()))) return 0;
        return pilha.getCount()-bolsa.coletado(i);
    }

    private boolean livre(BlockPos p) {
        if (p.above().equals(Caminho.evitar(bolsa.corpo)) || !bolsa.podeQuebrar(mundo,p) || !mundo.getBlockState(p).isAir()
                || !Caminho.livre(mundo,p.above()) || !Caminho.livre(mundo,p.above(2))) return false;
        for (var d : Direction.values()) {
            var v=p.relative(d);
            if (!mundo.isLoaded(v) || mundo.getBlockState(v).hasBlockEntity()) return false;
        }
        return true;
    }

    private Trecho testar(BlockPos borda,Direction dir,BlockPos alvo,Map<BlockPos,BlockPos> rede) {
        var seguinte=borda.relative(dir);
        if (seguinte.distSqr(alvo)>=borda.distSqr(alvo) || !Caminho.livre(mundo,seguinte)
                || !mundo.isLoaded(seguinte.below()) || Caminho.seguro(mundo,seguinte)) return null;
        // Na água ou lava rente à margem, suba um degrau em terra antes de atravessar.
        boolean subir=!mundo.getFluidState(seguinte.below()).isEmpty();
        var inicio=subir ? borda.relative(dir.getOpposite()) : borda;
        var primeiro=subir ? borda : seguinte.below();
        if (!rede.containsKey(inicio) || (subir && (!Caminho.livre(mundo,inicio.above(2))
                || mundo.getBlockState(borda.below()).hasBlockEntity()))) return null;
        for (int i=0;i<=MAXIMO;i++) {
            var p=primeiro.relative(dir,i);
            if (i>0 && (Caminho.seguro(mundo,p.above()) ||
                    (Caminho.seguro(mundo,p) && Caminho.livre(mundo,p.above(2))))) {
                var chegada=Caminho.seguro(mundo,p.above()) ? p.above() : p;
                // Nunca use o próprio minério como sustentação da margem de volta.
                if (chegada.equals(Caminho.evitar(bolsa.corpo)) || chegada.below().equals(alvo) || chegada.distSqr(alvo)>=borda.distSqr(alvo)
                        || rede.containsKey(chegada)) return null;
                return new Trecho(inicio,dir,primeiro,i,chegada);
            }
            if (i==MAXIMO || !livre(p)) return null;
        }
        return null;
    }

    private Trecho planejar(BlockPos de, BlockPos alvo) {
        if (!Caminho.seguro(mundo,de)) return null;
        var rede=new Caminho(mundo,null,null).buscar(de,null,Caminho.apoioPerigoso(bolsa.corpo));
        Trecho melhor=null;
        double custo=Double.MAX_VALUE;
        for (var p:rede.keySet()) {
            if (p.distManhattan(de)>5) continue;
            for (var d:Direction.Plane.HORIZONTAL) {
                var t=testar(p,d,alvo,rede);
                if (t==null || t.margem.distSqr(alvo)>=de.distSqr(alvo)) continue;
                double c=t.tamanho*2 + Math.sqrt(t.margem.distSqr(alvo)) + de.distManhattan(t.inicio);
                if (c<custo) { melhor=t; custo=c; }
            }
        }
        return melhor;
    }

    boolean viajar(BlockPos alvo) {
        var mob=bolsa.corpo;
        if (!ativa()) {
            if (Caminho.viajar(mob,alvo,1)) return true;
            plano=planejar(mob.blockPosition(),alvo);
            if (plano==null) return false;
        }
        if (++tempo>600) return falha("Ponte interrompida. Não consegui avançar com segurança.");
        if (!Caminho.seguro(mundo,plano.margem)) return falha("A outra margem da ponte mudou.");
        for (int i=0;i<feitos;i++) {
            if (!Caminho.seguro(mundo,plano.bloco(i).above())) return falha("A ponte perdeu o apoio.");
        }
        if (feitos==plano.tamanho) { limpar(); return true; }
        if (espera>0) { espera--; return true; }
        if (!mob.onGround() || !mob.getNavigation().isDone()) return true;
        var apoio=plano.apoio(feitos);
        if (!Caminho.seguro(mundo,apoio)) return falha("Sem apoio para a ponte.");
        int total=0,slot=-1;
        for (int i=0;i<36;i++) {
            int n=disponivel(i);
            if (n>0) { total+=n; if (slot<0) slot=i; }
        }
        int falta=plano.tamanho-feitos-total;
        if (falta>0) return falha("Ponte • "+(falta==1 ? "falta 1 bloco" : "faltam "+falta+" blocos")+". Coloque pedregulho ou terra na mochila.");
        if (!mob.blockPosition().equals(apoio)) {
            if (!Caminho.andarAte(mob,apoio,0)) return falha("Sem acesso à borda da ponte.");
            return true;
        }
        for (int i=feitos;i<plano.tamanho;i++)
            if (!livre(plano.bloco(i))) return falha("Obstáculo ou proteção no caminho da ponte.");
        var p=plano.bloco(feitos);
        var base=p.relative(plano.dir.getOpposite());
        if (!base.equals(apoio.below())) base=p.below(); // degrau inicial
        var mira=Quebra.pontoDeCorte(mundo,mob,base);
        if (!Caminho.piso(mundo,base) || mira==null || p.distManhattan(base)!=1
                || !bolsa.podeQuebrar(mundo,base) || !mundo.getEntities(mob,new AABB(p)).isEmpty())
            return falha("Sem face segura e livre para apoiar a ponte.");
        if (mob.getBoundingBox().intersects(new AABB(p))) {
            mob.getMoveControl().setWantedPosition(apoio.getX()+0.5,apoio.getY(),apoio.getZ()+0.5,Bot.PASSO);
            return true;
        }
        var material=(BlockItem)bolsa.getItem(slot).getItem();
        var estado=material.getBlock().defaultBlockState();
        mob.getLookControl().setLookAt(mira.x,mira.y,mira.z);
        if (!mundo.setBlockAndUpdate(p,estado)) return falha("Não consegui colocar o bloco da ponte.");
        bolsa.removeItem(slot,1);
        bolsa.marcarPonte(p);
        mob.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT,true);
        feitos++;
        espera=6;
        return true;
    }
}
