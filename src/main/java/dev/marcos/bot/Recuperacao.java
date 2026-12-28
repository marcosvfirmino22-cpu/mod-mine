package dev.marcos.bot;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

/** Reconecta duas regiões de chão seco. Só executa o primeiro passo de um
 * trajeto completo. O próximo passo depende da leitura do terreno alterado. */
final class Recuperacao {
    private final Mochila bolsa;
    private final Rampa rampa;
    private final ServerLevel mundo;
    private final Set<BlockPos> falhas=new HashSet<>();
    private int colocados, viagens, voos, espera;
    private String status="", motivo;

    Recuperacao(Mochila bolsa) {
        this.bolsa=bolsa;
        rampa=new Rampa(bolsa);
        mundo=(ServerLevel)bolsa.corpo.level();
    }

    String status() { return rampa.ativa()?rampa.status():status; }
    String motivo() { return motivo; }
    boolean reconstruindo() { return rampa.ativa(); }
    boolean esperar() {
        if (rampa.esperar()) return true;
        if (espera<=0) return false;
        espera--;
        return true;
    }
    void limpar() {
        falhas.clear();
        rampa.limpar();
        colocados=viagens=voos=espera=0;
        status="";
        motivo=null;
    }

    private enum Tipo { PASSAGEM, REPARO, LIQUIDO }
    private record Plano(BlockPos apoio,BlockPos piso,Tipo tipo,int custo) {}

    private boolean permitido(BlockPos piso,Predicate<BlockPos> autorizado) {
        if (!autorizado.test(piso) || !bolsa.podeQuebrar(mundo,piso) || falhas.contains(piso)
                || piso.above().equals(Caminho.evitar(bolsa.corpo))
                || !Caminho.livre(mundo,piso.above()) || !Caminho.livre(mundo,piso.above(2))
                || !mundo.getEntities(bolsa.corpo,new AABB(piso)).isEmpty()) return false;
        for (var d:Direction.values()) {
            var p=piso.relative(d);
            if (!mundo.isLoaded(p) || mundo.getBlockState(p).hasBlockEntity()) return false;
        }
        return true;
    }

    private boolean chega(BlockPos piso,Set<BlockPos> volta) {
        for (var dir:Direction.Plane.HORIZONTAL) {
            var fim=piso.above().relative(dir);
            if (volta.contains(fim)
                    || (volta.contains(fim.above()) && Caminho.livre(mundo,piso.above(3)))
                    || (volta.contains(fim.below()) && Caminho.livre(mundo,fim.above()))) return true;
        }
        return false;
    }

    private Plano planejar(Set<BlockPos> acessiveis,Set<BlockPos> volta,Predicate<BlockPos> autorizado) {
        int saldo=Ponte.blocos(bolsa,false);
        Plano melhor=null;
        var de=bolsa.corpo.blockPosition();
        for (var apoio:acessiveis) {
            if (apoio.equals(Caminho.evitar(bolsa.corpo)) || mundo.getBlockState(apoio.below()).hasBlockEntity()) continue;
            for (var d:Direction.Plane.HORIZONTAL) {
                // Compare os traçados secos pelo material necessário. Não
                // contorne um degrau faltante com uma ponte mais cara.
                for (int subir=0;subir<=1;subir++) {
                    var primeiro=apoio.relative(d).above(subir).below();
                    if (subir==1 && (!Caminho.piso(mundo,primeiro.below()) || !Caminho.livre(mundo,apoio.above(2)))) continue;
                    boolean molhado=false;
                    for (int n=1;n<=(subir==0?8:1);n++) {
                        var p=primeiro.relative(d,n-1);
                        if (acessiveis.contains(p.above()) || !permitido(p,autorizado)) break;
                        if (!mundo.getBlockState(p).isAir()) {
                            if (!Vedacao.tapavel(bolsa,mundo,p)) break;
                            molhado=true;
                        }
                        if (!chega(p,volta)) continue;
                        if (saldo<n) {
                            motivo="Faltam blocos para o degrau ou a passagem em "+primeiro.toShortString()
                                +". Preciso de "+n+" e tenho "+saldo+".";
                            break;
                        }
                        var tipo=molhado ? Tipo.LIQUIDO : n>1 ? Tipo.PASSAGEM : Tipo.REPARO;
                        int custo=(molhado?10000:0)+n*100+de.distManhattan(apoio);
                        if (melhor==null || custo<melhor.custo) melhor=new Plano(apoio,primeiro,tipo,custo);
                        break;
                    }
                }
            }
        }
        return melhor;
    }

    enum Acao { ANDANDO, OCUPADO, FALHOU }
    Acao resolver(Escavar esc,Caminho rota,Map<BlockPos,BlockPos> mapa,Set<BlockPos> volta,
                  Predicate<BlockPos> autorizado,Ponte obra) {
        var mob=bolsa.corpo;
        var de=mob.blockPosition();
        // A navegação pode recusar um passo apesar de existir piso entre
        // os lados. Nesse caso construir no entorno não corrige a falha.
        boolean ligadas=!Collections.disjoint(mapa.keySet(),volta);
        if (!rampa.ativa() && !ligadas && !volta.isEmpty() && colocados<12 && viagens<24 && falhas.size()<8) {
            var plano=planejar(mapa.keySet(),volta,autorizado);
            if (plano!=null) {
                status=" • "+switch (plano.tipo) {
                    case PASSAGEM -> "Construindo passagem";
                    case REPARO -> "Reparando piso";
                    case LIQUIDO -> "Contendo líquido na volta";
                }+" em "+plano.piso.toShortString();
                if (!de.equals(plano.apoio)) {
                    viagens++;
                    if (Caminho.andar(mob,mapa,plano.apoio)) return Acao.ANDANDO;
                } else {
                    boolean liquido=Vedacao.tapavel(bolsa,mundo,plano.piso);
                    if (liquido ? Vedacao.tapar(bolsa,plano.piso) : obra.reporDegrau(de,plano.piso)) {
                        if (!liquido && plano.piso.getY()==de.getY()) esc.protegerReparo(plano.piso,false);
                        colocados++;
                        espera=liquido?10:6;
                        falhas.clear();
                        motivo=null;
                        return Acao.OCUPADO;
                    }
                }
                falhas.add(plano.piso);
                motivo="Sem apoio ou face visível em "+plano.piso.toShortString()+".";
                return Acao.OCUPADO;
            }
        }
        if (!ligadas && !mapa.isEmpty() && (rampa.ativa() || motivo==null || Ponte.blocos(bolsa,false)>0)) {
            var acao=rampa.executar(esc,mapa,volta,autorizado,obra);
            if (acao!=Acao.FALHOU) return acao;
            if (rampa.motivo()!=null) motivo=rampa.motivo();
        }
        if (voos<2 && bolsa.bot!=null && bolsa.bot.podeRecuperar(esc)) {
            if (bolsa.bot.aguardandoVoo()) {
                status=" • Aguardando voo de recuperação";
                return Acao.OCUPADO;
            }
            if (bolsa.bot.recuperar(esc,rota.saida,ligadas ? Set.of(rota.saida) : volta)) {
                voos++;
                status=" • Voltando à rota segura";
                return Acao.OCUPADO;
            }
        }
        status="";
        return Acao.FALHOU;
    }
}
