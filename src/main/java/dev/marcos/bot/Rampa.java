package dev.marcos.bot;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

/** Liga o piso isolado a uma saída por degraus e passarelas, inclusive com curvas.
 * A busca trabalha em lotes. Os nós são posições dos pés, não blocos a colocar. */
final class Rampa {
    private static final int MAX_PASSOS=40, MAX_NOS=8192, LOTE=160;
    private record No(BlockPos pes,No pai,int custo,int blocos,int passos) {}
    private record Peca(BlockPos apoio,BlockPos piso,boolean base) {}

    private final Mochila bolsa;
    private final ServerLevel mundo;
    private final PriorityQueue<No> fila=new PriorityQueue<>(Comparator.comparingInt(No::custo)
        .thenComparingInt(No::passos).thenComparingLong(n->n.pes.asLong()));
    private final Map<BlockPos,Integer> custos=new HashMap<>();
    private final Deque<Peca> obra=new ArrayDeque<>();
    private final Set<BlockPos> rejeitadas=new HashSet<>();
    private BlockPos fim;
    private int visitados, viagens, feitos, espera, revisoes;
    private boolean iniciou, esgotou;
    private String motivo, status="";

    Rampa(Mochila bolsa) {
        this.bolsa=bolsa;
        mundo=(ServerLevel)bolsa.corpo.level();
    }

    String motivo() { return motivo; }
    String status() { return status; }
    boolean ativa() { return iniciou && !esgotou; }
    boolean esperar() {
        if (espera<=0) return false;
        espera--;
        return true;
    }

    private void limparBusca() {
        custos.clear();
        fila.clear();
        obra.clear();
        iniciou=false;
        visitados=0;
        fim=null;
    }

    void limpar() {
        limparBusca();
        rejeitadas.clear();
        viagens=feitos=espera=revisoes=0;
        esgotou=false;
        status="";
        motivo=null;
    }

    private boolean livre(BlockPos p,Predicate<BlockPos> autorizar) {
        if (rejeitadas.contains(p) || !autorizar.test(p) || !bolsa.podeQuebrar(mundo,p)
                || !mundo.getBlockState(p).isAir() || !Caminho.livre(mundo,p.above())
                || !Caminho.livre(mundo,p.above(2)) || p.above().equals(Caminho.evitar(bolsa.corpo))) return false;
        for (var d:Direction.values()) {
            var v=p.relative(d);
            if (!mundo.isLoaded(v) || mundo.getBlockState(v).hasBlockEntity()
                    || !mundo.getFluidState(v).isEmpty()) return false;
        }
        return mundo.getEntities(bolsa.corpo,new AABB(p).expandTowards(0,2,0)).isEmpty();
    }

    private boolean apoio(BlockPos pes) {
        return Caminho.seguro(mundo,pes) && !pes.equals(Caminho.evitar(bolsa.corpo))
            && !mundo.getBlockState(pes.below()).hasBlockEntity();
    }

    private boolean repete(No atual,BlockPos pes) {
        for (var no=atual;no!=null;no=no.pai)
            if (no.pes.getX()==pes.getX() && no.pes.getZ()==pes.getZ()) return true;
        return false;
    }

    private void incluir(No no) {
        if (custos.getOrDefault(no.pes,Integer.MAX_VALUE)<=no.custo) return;
        custos.put(no.pes,no.custo);
        fila.add(no);
    }

    private void preparar(No chegada) {
        fim=chegada.pes;
        for (var no=chegada;no.pai!=null;no=no.pai) {
            var de=no.pai.pes;
            var piso=no.pes.below();
            int gasto=no.blocos-no.pai.blocos;
            if (gasto>0) obra.addFirst(new Peca(de,piso,false));
            // No vazio, estenda o piso antes de colocar o degrau sobre ele.
            if (gasto==2) obra.addFirst(new Peca(de,piso.below(),true));
        }
        fila.clear();
        custos.clear();
    }

    private void buscar(Escavar esc,Set<BlockPos> origem,Set<BlockPos> volta,Predicate<BlockPos> autorizar) {
        if (!iniciou) {
            iniciou=true;
            status=" • Procurando outra escada";
            for (var p:origem) if (apoio(p)) incluir(new No(p,null,0,0,0));
        }
        int saldo=Ponte.blocos(bolsa,false);
        for (int lote=0;lote<LOTE && !fila.isEmpty() && visitados<MAX_NOS;lote++) {
            var no=fila.remove();
            if (no.custo!=custos.get(no.pes)) continue;
            visitados++;
            if (no.blocos>0 && (volta.contains(no.pes) || esc.saidaValida(no.pes))) {
                if (no.blocos>saldo) {
                    motivo="Para reconstruir a saída preciso de "+no.blocos+" blocos livres. Tenho "+saldo+".";
                    esgotou=true;
                } else preparar(no);
                return;
            }
            if (no.passos>=MAX_PASSOS) continue;
            for (var d:Direction.Plane.HORIZONTAL) {
                var lateral=no.pes.relative(d);
                if (repete(no,lateral)) continue;
                for (int dy=-1;dy<=1;dy++) {
                    var pes=lateral.above(dy);
                    if (origem.contains(pes) || custos.getOrDefault(pes,Integer.MAX_VALUE)<=no.custo+1) continue;
                    if (dy!=0 && !Caminho.livre(mundo,(dy>0?no.pes:pes).above(2))) continue;
                    var piso=pes.below();
                    int pecas=0, desvio=0;
                    if (!apoio(pes)) {
                        if (dy<0 || !Escavar.contem(esc.canto,piso) || !livre(piso,autorizar)
                                || !bolsa.podeQuebrar(mundo,no.pes.below())) continue;
                        pecas=1;
                        if (dy>0 && !Caminho.piso(mundo,piso.below())) {
                            if (esc.degrau(piso.below()) || !livre(piso.below(),autorizar)) continue;
                            pecas=2;
                        }
                        // A espiral tem preferência entre trajetos de custo semelhante.
                        if (!esc.degrau(piso)) desvio=esc.naParede(piso)?1:3;
                    } else if (!Escavar.contem(esc.canto,pes) && !esc.saidaValida(pes)) continue;
                    incluir(new No(pes,no,no.custo+pecas*200+desvio+1,no.blocos+pecas,no.passos+1));
                }
            }
        }
        esgotou=fila.isEmpty() || visitados>=MAX_NOS;
    }

    private Recuperacao.Acao rever(String causa) {
        motivo=causa;
        limparBusca();
        if (++revisoes>4) esgotou=true;
        return esgotou?Recuperacao.Acao.FALHOU:Recuperacao.Acao.OCUPADO;
    }

    Recuperacao.Acao executar(Escavar esc,Map<BlockPos,BlockPos> mapa,Set<BlockPos> volta,
                              Predicate<BlockPos> autorizar,Ponte ponte) {
        if (esgotou || viagens>=96 || feitos>=80) return Recuperacao.Acao.FALHOU;
        if (fim==null) buscar(esc,mapa.keySet(),volta,autorizar);
        if (esgotou) return Recuperacao.Acao.FALHOU;
        if (fim==null) return Recuperacao.Acao.OCUPADO;
        if (obra.isEmpty() || !apoio(fim) || (!volta.contains(fim) && !esc.saidaValida(fim)))
            return rever("A ligação com a borda mudou.");
        if (Ponte.blocos(bolsa,false)<obra.size())
            return rever("Faltam blocos livres para terminar a escada.");
        var proxima=obra.getFirst();
        for (var p:obra) if (!livre(p.piso,autorizar)) {
            rejeitadas.add(p.piso);
            return rever("Obstáculo no reparo da saída em "+p.piso.toShortString()+".");
        }
        var de=proxima.apoio;
        var mob=bolsa.corpo;
        status=" • Reconstruindo saída "+feitos+"/"+(feitos+obra.size())+" em "+proxima.piso.toShortString();
        if (!mapa.containsKey(de) || !apoio(de)) return rever("O apoio do reparo mudou.");
        if (!de.equals(mob.blockPosition())) {
            viagens++;
            if (Caminho.andar(mob,mapa,de)) return Recuperacao.Acao.ANDANDO;
            return rever("Sem passagem até o próximo apoio da escada.");
        }
        if (!ponte.reporDegrau(de,proxima.piso)) {
            rejeitadas.add(proxima.piso);
            return rever("Sem apoio firme ou visão para colocar o bloco em "+proxima.piso.toShortString()+".");
        }
        esc.protegerReparo(proxima.piso,proxima.base);
        feitos++;
        espera=6;
        obra.removeFirst();
        status=" • Reconstruindo saída "+feitos+"/"+(feitos+obra.size())+" em "+proxima.piso.toShortString();
        return Recuperacao.Acao.OCUPADO;
    }
}
