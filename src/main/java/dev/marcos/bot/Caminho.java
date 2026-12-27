package dev.marcos.bot;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;

/** Pontos são os pés, nunca a cabeça. Cada aresta também pode ser percorrida na volta. */
final class Caminho {
    // Memória curta por ajudante. Não prende entidades nem grava um bloqueio definitivo no mundo.
    private record Perigo(BlockPos pes, int ate) {}
    private static final Map<Mob,Perigo> perigos = new WeakHashMap<>();

    static void lembrar(Mob mob) {
        perigos.put(mob,new Perigo(mob.blockPosition(),mob.tickCount+1200));
    }
    static BlockPos evitar(Mob mob) {
        var risco=perigos.get(mob);
        if (risco==null || mob.tickCount>=risco.ate || risco.pes.equals(mob.blockPosition())) return null;
        return risco.pes;
    }
    static BlockPos apoioPerigoso(Mob mob) {
        var p=evitar(mob);
        return p==null ? null : p.below();
    }

    private final ServerLevel nivel;
    private final BlockPos canto;
    final BlockPos saida;

    Caminho(ServerLevel nivel, BlockPos canto, BlockPos saida) {
        this.nivel = nivel;
        this.canto = canto;
        this.saida = saida;
    }

    // Se uma corrente ou um empurrão vencer a prevenção, nade até uma margem
    // próxima e sem obstáculos. O salto e os danos continuam sendo os do jogo.
    static boolean sairDaAguaOuLava(Mob mob) {
        var n=(ServerLevel)mob.level();
        mob.getNavigation().stop();
        mob.getJumpControl().jump();
        var de=mob.blockPosition();
        BlockPos melhor=null;
        int distancia=9;
        for (var dir:Direction.Plane.HORIZONTAL) {
            for (int i=1;i<distancia;i++) {
                var p=de.relative(dir,i);
                if (!n.isLoaded(p) || !livre(n,p.above())) break;
                if (seguro(n,p) || seguro(n,p.above())) {
                    melhor=seguro(n,p) ? p : p.above();
                    distancia=i;
                    break;
                }
                if (n.getFluidState(p).isEmpty() || !n.getBlockState(p).getCollisionShape(n,p).isEmpty()
                        || (!mob.isInLava() && n.getFluidState(p).is(net.minecraft.tags.FluidTags.LAVA))) break;
            }
        }
        if (melhor==null) return false;
        mob.getMoveControl().setWantedPosition(melhor.getX()+0.5,melhor.getY(),melhor.getZ()+0.5,Bot.PASSO);
        return true;
    }

    static boolean livre(ServerLevel n, BlockPos p) {
        if (!n.isLoaded(p) || !n.getWorldBorder().isWithinBounds(p)) return false;
        var b = n.getBlockState(p);
        return b.getFluidState().isEmpty() && b.getCollisionShape(n, p).isEmpty()
            && !b.is(Blocks.LAVA) && !b.is(Blocks.FIRE) && !b.is(Blocks.SOUL_FIRE) && !b.is(Blocks.POWDER_SNOW)
            && !b.is(Blocks.SWEET_BERRY_BUSH) && !b.is(Blocks.WITHER_ROSE);
    }

    static boolean piso(ServerLevel n, BlockPos p) {
        if (!n.isLoaded(p) || !n.getWorldBorder().isWithinBounds(p)) return false;
        var b = n.getBlockState(p);
        return b.isCollisionShapeFullBlock(n, p) && b.getFluidState().isEmpty()
            && !b.is(Blocks.CAMPFIRE) && !b.is(Blocks.SOUL_CAMPFIRE) && !b.is(Blocks.MAGMA_BLOCK) && !b.is(Blocks.POWDER_SNOW) && !b.is(Blocks.CACTUS);
    }

    static boolean seguro(ServerLevel n, BlockPos p) {
        return piso(n, p.below()) && livre(n, p) && livre(n, p.above());
    }

    // Na divisa, os pés podem ocupar dois ou até quatro blocos ao mesmo tempo.
    static boolean apoia(Entity entidade, BlockPos p) {
        var caixa = entidade.getBoundingBox();
        return p.getY() < caixa.minY && p.getY()+1.51 >= caixa.minY
            && caixa.minX < p.getX()+1 && caixa.maxX > p.getX()
            && caixa.minZ < p.getZ()+1 && caixa.maxZ > p.getZ();
    }

    static boolean pisoDeJogador(ServerLevel mundo, BlockPos piso) {
        for (var jogador : mundo.players()) {
            if (!jogador.isSpectator() && (jogador.blockPosition().below().equals(piso) || apoia(jogador,piso)))
                return true;
        }
        return false;
    }

    /** A navegação comum não enxerga um alvo a várias chunks de distância.
     * Avance por pontos de apoio carregados e recalcule após cada trecho. */
    static boolean viajar(Mob mob, BlockPos alvo, int tolerancia) {
        var bot=Bot.controlador(mob);
        if (bot!=null && bot.vooAtivo()) return true;
        var de=mob.blockPosition();
        if (!mob.onGround() || !mob.getNavigation().isDone()) return true;
        if (de.distSqr(alvo)<=20*20 && andarAte(mob,alvo,tolerancia)) return true;
        var n=(ServerLevel)mob.level();
        var rede=new Caminho(n,null,null);
        var mapa=rede.buscar(de,alvo,apoioPerigoso(mob),tolerancia);
        double melhor=de.distSqr(alvo);
        BlockPos destino=null;
        for (var pos:mapa.keySet()) {
            double custo=pos.distSqr(alvo);
            if (custo<melhor) { melhor=custo; destino=pos; }
        }
        return destino!=null && andar(mob,mapa,destino);
    }

    static boolean andarAte(Mob mob, BlockPos p, int tolerancia) {
        var nav = mob.getNavigation();
        nav.stop();
        var n=(ServerLevel)mob.level();
        Path caminho=nav.createPath(p,tolerancia);
        if (caminho!=null && caminho.canReach() && valido(n,caminho,evitar(mob)) && nav.moveTo(caminho,Bot.PASSO)) return true;

        // Um baú ou minério não é uma posição onde se possa ficar em pé.
        // Se a navegação comum rejeitar uma passarela estreita, procure um
        // apoio lateral acessível com a mesma regra de ida e volta do poço.
        var de=mob.blockPosition();
        if (!mob.onGround() || !seguro(n,de) || de.distSqr(p)>48*48) return false;
        var livre=new Caminho(n,null,null);
        var area=livre.buscar(de,p,apoioPerigoso(mob),tolerancia);
        for (var pos:area.keySet()) {
            if (pos.equals(de) || pos.distManhattan(p)>tolerancia) continue;
            return andar(mob,area,pos);
        }
        return false;
    }

    private static boolean valido(ServerLevel n,Path caminho,BlockPos perigo) {
        for (int i=1;i<caminho.getNodeCount();i++) {
            var a=caminho.getNodePos(i-1);
            var b=caminho.getNodePos(i);
            if (b.equals(perigo) || Math.abs(a.getY()-b.getY())>1 || !seguro(n,b)) return false;
            if (a.getX()!=b.getX() && a.getZ()!=b.getZ()
                    && (!seguro(n,new BlockPos(a.getX(),a.getY(),b.getZ()))
                    || !seguro(n,new BlockPos(b.getX(),a.getY(),a.getZ())))) return false;
        }
        return true;
    }

    // Busca limitada à área e à borda. Para validar uma quebra retiramos o apoio
    // da malha antes de tocar no mundo. A mesma malha guia a saída para o baú.
    Map<BlockPos,BlockPos> buscar(BlockPos inicio, BlockPos ate, BlockPos retirar) {
        return buscar(inicio,ate,retirar,0);
    }

    private Map<BlockPos,BlockPos> buscar(BlockPos inicio, BlockPos ate, BlockPos retirar,int tolerancia) {
        return buscar(inicio,ate,retirar,tolerancia,null,Set.of());
    }

    // Para simular a volta após desmontar o pilar, libere apenas os blocos
    // confirmados da coluna e nunca conte o próprio pilar como apoio de saída.
    boolean voltarDoPilar(Pilar pilar,BlockPos retirar) {
        return pilar.integro() && buscar(pilar.base(),saida,retirar,0,pilar,Set.of()).containsKey(saida);
    }

    // Simule as paredes prontas sem colocar blocos no mundo nem contar
    // com a pedra que será aberta. Os novos blocos não servem de atalho.
    Set<BlockPos> retornoComDique(BlockPos retirar,Set<BlockPos> paredes) {
        return buscar(saida,null,retirar,0,null,paredes).keySet();
    }

    private Map<BlockPos,BlockPos> buscar(BlockPos inicio,BlockPos ate,BlockPos retirar,int tolerancia,
                                          Pilar pilar,Set<BlockPos> paredes) {
        Map<BlockPos,BlockPos> anterior = new LinkedHashMap<>();
        if (paredes.contains(inicio) || paredes.contains(inicio.above()) || inicio.below().equals(retirar) || (pilar==null && !seguro(nivel,inicio))) return anterior;
        anterior.put(inicio, inicio);
        var fila = new ArrayDeque<BlockPos>();
        fila.add(inicio);
        while (!fila.isEmpty() && anterior.size() < 1536) {
            var a = fila.remove();
            if (ate!=null && a.distManhattan(ate)<=tolerancia) break;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                var lateral = a.relative(dir);
                if (canto!=null) {
                    int x=lateral.getX()-canto.getX(), z=lateral.getZ()-canto.getZ();
                    if (x < -1 || x > 16 || z < -1 || z > 16) continue;
                }
                var b = !livre(nivel, lateral) ? lateral.above()
                    : piso(nivel, lateral.below()) ? lateral : lateral.below();
                if (anterior.containsKey(b) || b.below().equals(retirar) || !seguro(nivel, b)) continue;
                if (!paredes.isEmpty() && (paredes.contains(b) || paredes.contains(b.above()))) continue;
                if (pilar!=null && pilar.ocupa(b.below())) continue;
                if (a.getY()!=b.getY()) {
                    var teto=(a.getY()<b.getY()?a:b).above(2);
                    if (paredes.contains(teto)) continue;
                    if (!livre(nivel,teto) && (pilar==null || !pilar.ocupa(teto))) continue;
                }
                anterior.put(b, a);
                fila.add(b);
            }
        }
        return anterior;
    }

    boolean voltarPossivel(BlockPos de, BlockPos retirar) {
        return buscar(de, saida, retirar).containsKey(saida);
    }

    static boolean andar(Mob mob, Map<BlockPos,BlockPos> anterior, BlockPos ate) {
        if (!anterior.containsKey(ate)) return false;
        var passos = new ArrayList<Node>();
        for (var p = ate; ; p = anterior.get(p)) {
            passos.add(new Node(p.getX(), p.getY(), p.getZ()));
            if (p.equals(anterior.get(p))) break;
        }
        Collections.reverse(passos);
        if (passos.size() > 9) passos.subList(9, passos.size()).clear();
        return mob.getNavigation().moveTo(new Path(passos, passos.getLast().asBlockPos(), true), Bot.PASSO);
    }
}
