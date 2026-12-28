package dev.marcos.bot;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

/** A entrada pertence à tarefa. A saída usada num desvio pode ser outra. */
final class MemoriaLavra {
    private static final int MAXIMO=1536;
    private final BlockPos canto;
    private final EscadaLavra escada;
    private BlockPos principal;
    // Posições dos pés em ordem da borda até o local onde a mochila encheu.
    private final List<BlockPos> trilha=new ArrayList<>();
    private boolean retornando;
    private int tentativas;
    private BlockPos ultimo;

    MemoriaLavra(BlockPos canto,EscadaLavra escada) {
        this.canto=canto;
        this.escada=escada;
    }

    BlockPos entrada() { return principal; }
    boolean retornando() { return retornando; }
    void fixar(BlockPos p) {
        if (principal==null && escada.indice(p)>=0) principal=p.immutable();
    }

    void depoisDaEntrega() {
        retornando=principal!=null;
        ultimo=null;
        tentativas=0;
    }

    void concluirVolta() {
        retornando=false;
        trilha.clear();
    }

    String status() {
        if (principal==null) return "";
        return " • Entrada principal "+principal.toShortString()+(retornando?" • Retomando pela escada":"");
    }

    private static boolean vizinhos(BlockPos a,BlockPos b) {
        return Math.abs((long)a.getX()-b.getX())+Math.abs((long)a.getZ()-b.getZ())==1
            && Math.abs((long)a.getY()-b.getY())<=1;
    }

    private static boolean seguro(ServerLevel n,BlockPos a,BlockPos b,BlockPos risco) {
        return vizinhos(a,b) && !b.equals(risco) && Caminho.seguro(n,b)
            && (a.getY()==b.getY() || Caminho.livre(n,(a.getY()<b.getY()?a:b).above(2)));
    }

    // Use a sequência contínua de degraus da entrada até o nível de trabalho.
    // Uma ponte lateral pode até encurtar a busca comum, mas não substitui
    // esse lance enquanto ele continuar íntegro.
    private List<BlockPos> lance(Mob mob,Map<BlockPos,BlockPos> mapa,int nivel) {
        if (principal==null || !mapa.containsKey(principal) || principal.getY()<=nivel) return List.of();
        var n=(ServerLevel)mob.level();
        var risco=Caminho.evitar(mob);
        var pais=new HashMap<BlockPos,BlockPos>();
        var fila=new ArrayDeque<BlockPos>();
        pais.put(principal,principal);
        fila.add(principal);
        var fim=principal;
        while (!fila.isEmpty()) {
            var atual=fila.remove();
            if (atual.getY()<fim.getY()) fim=atual;
            if (atual.getY()==nivel) break;
            for (int descer=1;descer>=0;descer--) {
                for (var lado:Direction.Plane.HORIZONTAL) {
                    var v=atual.relative(lado).below(descer);
                    if (!mapa.containsKey(v) || pais.containsKey(v) || !escada.pisavel(v.below())
                            || !seguro(n,atual,v,risco) || n.getBlockState(v.below()).hasBlockEntity()) continue;
                    pais.put(v,atual);
                    fila.add(v);
                }
            }
        }
        var trecho=new ArrayList<BlockPos>();
        for (var p=fim;!p.equals(principal);p=pais.get(p)) trecho.add(p);
        trecho.add(principal);
        Collections.reverse(trecho);
        return trecho;
    }

    BlockPos degrauPrincipal(Mob mob,Map<BlockPos,BlockPos> mapa,int nivel) {
        var trecho=lance(mob,mapa,nivel);
        if (trecho.isEmpty() || trecho.getLast().getY()!=nivel) return null;
        return trecho.getLast();
    }

    Map<BlockPos,BlockPos> preferirSubida(Mob mob,Map<BlockPos,BlockPos> mapa,BlockPos saida) {
        if (!saida.equals(principal)) return mapa;
        var trecho=lance(mob,mapa,mob.getBlockY());
        if (trecho.size()<2) return mapa;
        // Na busca geral, até o caminho que termina no pé da escada pode
        // passar por cima dela. Procure a aproximação plana antes do atalho.
        var de=mob.blockPosition();
        var base=trecho.getLast();
        if (de.getY()==base.getY()) {
            var plano=new HashMap<BlockPos,BlockPos>();
            var fila=new ArrayDeque<BlockPos>();
            plano.put(de,de);
            fila.add(de);
            while (!fila.isEmpty() && !plano.containsKey(base)) {
                var p=fila.remove();
                for (var d:Direction.Plane.HORIZONTAL) {
                    var v=p.relative(d);
                    if (!mapa.containsKey(v) || plano.containsKey(v)) continue;
                    plano.put(v,p);
                    fila.add(v);
                }
            }
            if (plano.containsKey(base)) mapa=plano;
        }
        // Una a aproximação à escada na primeira interseção, sem ciclos.
        var acesso=new HashSet<BlockPos>();
        for (var p=trecho.getLast(); ;p=mapa.get(p)) {
            acesso.add(p);
            if (p.equals(mapa.get(p))) break;
        }
        var novo=new HashMap<>(mapa);
        for (int i=0;i<trecho.size()-1;i++) {
            if (acesso.contains(trecho.get(i))) break;
            novo.put(trecho.get(i),trecho.get(i+1));
        }
        return novo;
    }

    // Planeje uma vez a ida até a saída e conserve o trajeto inverso para depois
    // da descarga. Se o mundo mudou, substitua só o trecho ainda não percorrido.
    void guardarSaida(BlockPos de,BlockPos saida,Map<BlockPos,BlockPos> mapa) {
        if (retornando || !mapa.containsKey(saida)) return;
        int i=trilha.indexOf(de);
        var nova=new ArrayList<BlockPos>();
        for (var p=saida; ;p=mapa.get(p)) {
            nova.add(p);
            if (p.equals(de)) break;
        }
        if (i>=0) {
            var vistos=new HashSet<>(nova);
            for (int k=i+1;k<trilha.size() && nova.size()<MAXIMO;k++) {
                var p=trilha.get(k);
                if (!vistos.add(p)) break;
                nova.add(p);
            }
        }
        trilha.clear();
        trilha.addAll(nova);
    }

    // Revalide cada trecho. Não basta verificar se os dois extremos continuam
    // conectados por algum desvio no restante da chunk.
    boolean refazer(Mob mob) {
        if (!retornando || trilha.isEmpty() || !trilha.getFirst().equals(principal)) return false;
        var de=mob.blockPosition();
        int inicio=trilha.indexOf(de);
        if (inicio<0 || inicio+1>=trilha.size()) return false;
        var n=(ServerLevel)mob.level();
        var mapa=new HashMap<BlockPos,BlockPos>();
        mapa.put(de,de);
        var p=de;
        for (int i=inicio+1;i<trilha.size() && i<=inicio+8;i++) {
            var proximo=trilha.get(i);
            if (!seguro(n,p,proximo,Caminho.evitar(mob))) break;
            mapa.put(proximo,p);
            boolean degrau=proximo.getY()!=p.getY();
            p=proximo;
            if (degrau) break;
        }
        return !p.equals(de) && Caminho.andar(mob,mapa,p);
    }

    boolean naTrilha(BlockPos p) { return trilha.contains(p); }

    boolean insistir(BlockPos de) {
        if (!de.equals(ultimo)) { ultimo=de; tentativas=0; }
        return ++tentativas<=3;
    }

    void salvar(CompoundTag n) {
        if (principal==null) return;
        n.putLong("entradaPrincipal",principal.asLong());
        n.putBoolean("retornoLavra",retornando);
        n.putLongArray("trilhaLavra",trilha.stream().mapToLong(BlockPos::asLong).toArray());
    }

    void restaurar(CompoundTag n,int min,int max) {
        if (!n.contains("entradaPrincipal")) return;
        var p=BlockPos.of(n.getLongOr("entradaPrincipal",0));
        if (escada.indice(p)<0 || p.getY()<min || p.getY()>max) return;
        fixar(p);
        retornando=n.getBooleanOr("retornoLavra",false);
        var dados=n.getLongArray("trilhaLavra").orElse(new long[0]);
        if (dados.length>MAXIMO) return;
        var vistos=new HashSet<BlockPos>();
        for (long valor:dados) {
            var v=BlockPos.of(valor);
            if (v.getY()<min || v.getY()>max || Math.abs(v.getX()-canto.getX()-7.5)>8.5
                    || Math.abs(v.getZ()-canto.getZ()-7.5)>8.5 || !vistos.add(v)
                    || (trilha.isEmpty()?escada.indice(v)<0:!vizinhos(trilha.getLast(),v))) {
                trilha.clear();
                return;
            }
            trilha.add(v);
        }
    }
}
