package dev.marcos.bot;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Procura dos pontos mais próximos para os mais distantes, em fatias de no máximo 4096 posições. */
final class Busca {
    static final int PADRAO=96;
    static final List<Integer> RAIOS=List.of(32,64,96,128);
    private static final int ALTURA=16, LIMITE=4096;
    private final Mochila bolsa;
    final Ponte ponte;
    private final ServerLevel mundo;
    private final BlockPos origem;
    private final List<Faixa> regioes=new ArrayList<>();
    private int indice, proximo, espera, raio;
    private long inicioEspera;
    private BlockPos inicio, melhor;
    private double custo;
    private boolean acabou;
    private int deslocamento, parou;
    private double maisPerto;
    private String erro;
    private record Faixa(ChunkPos pos, int distancia) {}

    Busca(Mochila bolsa,BlockPos origem) {
        this.bolsa=bolsa;
        ponte=new Ponte(bolsa);
        this.mundo=(ServerLevel)bolsa.corpo.level();
        this.origem=origem;
    }
    void reiniciar() {
        ponte.limpar();
        bolsa.regioes.dispensarConsulta();
        regioes.clear();
        inicio=melhor=null;
        indice=proximo=espera=0;
        acabou=false;
        deslocamento=parou=0;
        maisPerto=Double.MAX_VALUE;
        erro=null;
        custo=Double.MAX_VALUE;
    }
    // Viagens de várias chunks são permitidas. Não tente indefinidamente
    // alcançar um minério atrás de uma parede ou o topo de uma árvore.
    boolean aproximar(BlockPos alvo) {
        var mob=bolsa.corpo;
        if (ponte.ativa()) return ponte.viajar(alvo);
        double distancia=mob.blockPosition().distSqr(alvo);
        if (distancia<maisPerto) {
            maisPerto=distancia;
            parou=0;
        }
        deslocamento++;
        if (deslocamento>3000) return false;
        if (++parou>200) {
            if (ponte.paraQuebrar(alvo,new Caminho(mundo,null,null),p->true)) {
                parou=0;
                return true;
            }
            if (ponte.erro()!=null) return false;
            var bot=Bot.controlador(mob);
            if (bot!=null && (bot.vooAtivo() || bot.iniciarVooAutomatico(alvo))) {
                parou=0;
                return true;
            }
            if (ponte.abrir(alvo)) {
                parou=0;
                return true;
            }
            return false;
        }
        if (deslocamento%10!=1) return true;
        // Um único resultado sem rota pode ser temporário: mantenha o alvo e
        // tente novamente antes de descartá-lo da tarefa.
        if (ponte.viajar(alvo)) return true;
        if (ponte.erro()==null && ponte.paraQuebrar(alvo,new Caminho(mundo,null,null),p->true)) return true;
        if (ponte.erro()!=null) return false;
        var bot=Bot.controlador(mob);
        if (bot!=null && bot.iniciarVooAutomatico(alvo)) return true;
        if (ponte.abrir(alvo)) parou=0;
        return true;
    }
    boolean acabou() { return acabou; }
    String erro() { return erro; }
    String progresso() {
        if (bolsa.pilar.ativo()) return bolsa.pilar.status();
        if (ponte.ativa()) return ponte.status();
        return inicio==null || acabou ? "" : " • Busca "+indice+"/"+regioes.size()+" chunks";
    }
    private static int distancia(int x, int z, BlockPos centro) {
        int dx=Math.clamp(centro.getX(),x,x+15)-centro.getX();
        int dz=Math.clamp(centro.getZ(),z,z+15)-centro.getZ();
        return dx*dx+dz*dz;
    }
    boolean dentro(BlockPos p) {
        long dx=p.getX()-origem.getX(),dz=p.getZ()-origem.getZ();
        return dx*dx+dz*dz<=(long)bolsa.raio*bolsa.raio && Math.abs(p.getY()-origem.getY())<=ALTURA;
    }
    private void analisar(BlockPos p,Predicate<BlockPos> serve) {
        double d=p.distSqr(inicio);
        if (d<custo && dentro(p) && mundo.isLoaded(p) && serve.test(p)) {
            melhor=p.immutable();
            custo=d;
        }
    }
    private void iniciar(Predicate<BlockPos> serve) {
        reiniciar();
        inicio=bolsa.corpo.blockPosition();
        raio=bolsa.raio;
        // As coletas locais continuam imediatas, inclusive o próximo tronco da mesma árvore.
        for (var p:BlockPos.betweenClosed(inicio.offset(-5,-5,-5),inicio.offset(5,5,5))) analisar(p,serve);
        if (custo<36) { acabou=true; return; }
        for (int x=(origem.getX()-raio)>>4;x<=((origem.getX()+raio)>>4);x++)
            for (int z=(origem.getZ()-raio)>>4;z<=((origem.getZ()+raio)>>4);z++) {
                int d=distancia(x*16,z*16,inicio);
                var pos=new ChunkPos(x,z);
                if (d<custo && distancia(x*16,z*16,origem)<=raio*raio && mundo.getWorldBorder().isWithinBounds(pos))
                    regioes.add(new Faixa(pos,d));
            }
        regioes.sort(Comparator.comparingInt(Faixa::distancia));
    }

    BlockPos avancar(Predicate<BlockPos> serve) {
        if (inicio==null || raio!=bolsa.raio) {
            iniciar(serve);
            return acabou?melhor:null;
        }
        if (!acabou && indice<regioes.size() && regioes.get(indice).distancia<custo) {
            var pos=regioes.get(indice).pos;
            if (!bolsa.regioes.consultar(mundo,pos)) {
                // O GameTest avança ticks mais rápido que a geração assíncrona do terreno.
                if (espera==0) inicioEspera=System.nanoTime();
                if (++espera>400 && System.nanoTime()-inicioEspera>2_000_000_000L) {
                    erro="A chunk "+pos.x()+" "+pos.z()+" não carregou. Tente continuar.";
                    acabou=true;
                    bolsa.regioes.dispensarConsulta();
                }
                return null;
            }
            espera=0;
            int fim=Math.min((2*ALTURA+1)*256,proximo+LIMITE);
            var p=new BlockPos.MutableBlockPos();
            for (;proximo<fim;proximo++) {
                int dy=proximo>>8;
                // Comece na altura dos pés e alterne entre o terreno acima e abaixo.
                int h=origem.getY()+((dy&1)==0 ? dy/2 : -(dy+1)/2);
                if (h<mundo.getMinY() || h>mundo.getMaxY()) continue;
                p.set(pos.x()*16+(proximo&15),h,pos.z()*16+((proximo>>4)&15));
                analisar(p,serve);
            }
            if (proximo==(2*ALTURA+1)*256) { indice++; proximo=0; }
            if (indice<regioes.size() && regioes.get(indice).distancia<custo) return null;
        }
        acabou=true;
        bolsa.regioes.dispensarConsulta();
        return melhor;
    }
}
