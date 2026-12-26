package dev.marcos.bot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Voo {
    enum Resultado { VOANDO, PAIRANDO, POUSOU, BLOQUEADO }
    private static final Direction[] DIRECOES = {
        Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP
    };
    private final Mob corpo;
    private final List<BlockPos> rota = new ArrayList<>();
    private int proximo, parado;
    private double distanciaAnterior = Double.MAX_VALUE;
    private BlockPos alvo;
    private boolean pairar;

    Voo(Mob corpo) { this.corpo = corpo; }

    boolean iniciar(BlockPos destino) {
        alvo = destino == null ? null : destino.immutable();
        pairar=false;
        var inicio=corpo.blockPosition();
        return planejar(p -> seguro((ServerLevel)corpo.level(),p)
            && (alvo==null || (!p.equals(inicio) && perto(p,alvo))));
    }

    boolean iniciarObra(BlockPos base, BlockPos bloco) {
        var mundo=(ServerLevel)corpo.level();
        alvo=bloco.immutable();
        pairar=true;
        return planejar(p -> {
            if (Caminho.seguro(mundo,p)) return false;
            var caixa=corpo.getBoundingBox().move(p.getX()+0.5-corpo.getX(),
                p.getY()-corpo.getY(),p.getZ()+0.5-corpo.getZ());
            if (caixa.intersects(new AABB(bloco).inflate(0.15))) return false;
            var olho=Vec3.atBottomCenterOf(p).add(0,corpo.getEyeHeight(),0);
            return Quebra.pontoDeColocacao(mundo,corpo,base,bloco,olho)!=null;
        });
    }

    private boolean planejar(Predicate<BlockPos> destino) {
        return planejar(destino,p->true);
    }

    // Na lavra só aceite pousos previamente ligados à saída. O trajeto
    // permanece na seleção ou na única coluna de entrada e de partida.
    boolean recuperar(Escavar tarefa, BlockPos saida, java.util.Set<BlockPos> pousos) {
        var mundo=(ServerLevel)corpo.level();
        var inicio=corpo.blockPosition();
        alvo=saida;
        pairar=false;
        return planejar(p->!p.equals(inicio) && pousos.contains(p) && seguro(mundo,p)
                && !p.equals(Caminho.evitar(corpo)) && !mundo.getBlockState(p.below()).hasBlockEntity()
                && mundo.getEntities(corpo,new AABB(p).expandTowards(0,1,0)).isEmpty(),
            p->p.getY()>tarefa.fundo && (Escavar.contem(tarefa.canto,p)
                || p.atY(inicio.getY()).equals(inicio) || p.atY(saida.getY()).equals(saida)));
    }

    private boolean planejar(Predicate<BlockPos> destino,Predicate<BlockPos> permitido) {
        rota.clear();
        proximo = parado = 0;
        distanciaAnterior = Double.MAX_VALUE;
        var mundo = (ServerLevel)corpo.level();
        var inicio = corpo.blockPosition();
        var anteriores = new LinkedHashMap<BlockPos, BlockPos>();
        var distancias = new LinkedHashMap<BlockPos, Integer>();
        var fila = new PriorityQueue<BlockPos>(Comparator.comparingDouble(p ->
            distancias.get(p) + (alvo==null ? 0 : Math.sqrt(p.distSqr(alvo)))));
        anteriores.put(inicio, inicio);
        distancias.put(inicio,0);
        fila.add(inicio);
        BlockPos fim = null;
        while (!fila.isEmpty() && anteriores.size() < 4096) {
            var atual = fila.remove();
            if (espacoLivre(mundo,atual) && destino.test(atual)) {
                fim = atual;
                break;
            }
            for (var direcao : DIRECOES) {
                var seguinte = atual.relative(direcao);
                if (Math.abs(seguinte.getX()-inicio.getX()) > 24
                        || Math.abs(seguinte.getZ()-inicio.getZ()) > 24
                        || Math.abs(seguinte.getY()-inicio.getY()) > 16
                        || anteriores.containsKey(seguinte) || !permitido.test(seguinte) || !espacoLivre(mundo, seguinte)) continue;
                anteriores.put(seguinte, atual);
                distancias.put(seguinte,distancias.get(atual)+1);
                fila.add(seguinte);
            }
        }
        if (fim == null) return false;
        for (var atual = fim; !atual.equals(inicio); atual = anteriores.get(atual)) rota.add(atual);
        java.util.Collections.reverse(rota);
        if (pairar && rota.isEmpty()) rota.add(inicio);
        return true;
    }

    private static boolean perto(BlockPos pos, BlockPos alvo) {
        return Math.abs(pos.getY()-alvo.getY()) <= 2
            && Math.abs(pos.getX()-alvo.getX()) + Math.abs(pos.getZ()-alvo.getZ()) <= 1;
    }

    private boolean seguro(ServerLevel mundo, BlockPos pos) {
        return Caminho.seguro(mundo, pos) && espacoLivre(mundo, pos);
    }

    private boolean espacoLivre(ServerLevel mundo, BlockPos pos) {
        var caixaAtual = corpo.getBoundingBox();
        double dx=pos.getX()+0.5-corpo.getX(), dy=pos.getY()-corpo.getY(), dz=pos.getZ()+0.5-corpo.getZ();
        return espacoLivre(mundo,caixaAtual.move(dx,dy,dz));
    }

    private boolean espacoLivre(ServerLevel mundo, AABB caixa) {
        return espacoLivre(mundo,caixa,0.2);
    }

    private boolean espacoLivre(ServerLevel mundo, AABB caixa, double margem) {
        var minimo=BlockPos.containing(caixa.minX-margem+1.0e-5,caixa.minY+1.0e-5,caixa.minZ-margem+1.0e-5);
        var maximo=BlockPos.containing(caixa.maxX+margem-1.0e-5,caixa.maxY-1.0e-5,caixa.maxZ+margem-1.0e-5);
        for (var bloco : BlockPos.betweenClosed(minimo,maximo)) {
            if (!Caminho.livre(mundo, bloco)) return false;
            var estado=mundo.getBlockState(bloco);
            if (estado.is(Blocks.CAMPFIRE) || estado.is(Blocks.SOUL_CAMPFIRE)
                    || estado.is(Blocks.MAGMA_BLOCK) || estado.is(Blocks.CACTUS)) return false;
        }
        return mundo.noCollision(corpo, caixa);
    }

    Resultado tick() {
        var mundo=(ServerLevel)corpo.level();
        while (proximo < rota.size()) {
            var bloco=rota.get(proximo);
            if (!espacoLivre(mundo,bloco)) return Resultado.BLOQUEADO;
            var destino=new Vec3(bloco.getX()+0.5,bloco.getY(),bloco.getZ()+0.5);
            var delta=destino.subtract(corpo.position());
            double distancia=delta.length();
            if (distancia < 0.005 && corpo.blockPosition().equals(bloco)) {
                proximo++;
                parado=0;
                distanciaAnterior=Double.MAX_VALUE;
                continue;
            }
            if (distancia >= distanciaAnterior-0.01) parado++;
            else parado=0;
            if (parado>40) return Resultado.BLOQUEADO;
            distanciaAnterior=distancia;
            var movimento=delta.scale(Math.min(1,0.24/distancia));
            if (!espacoLivre(mundo,corpo.getBoundingBox().expandTowards(movimento),0.15)) return Resultado.BLOQUEADO;
            corpo.setDeltaMovement(movimento);
            return Resultado.VOANDO;
        }
        if (pairar) {
            if (!espacoLivre(mundo,corpo.blockPosition())) return Resultado.BLOQUEADO;
            corpo.setDeltaMovement(Vec3.ZERO);
            return Resultado.PAIRANDO;
        }
        if (!seguro(mundo,corpo.blockPosition())) return Resultado.BLOQUEADO;
        if (!corpo.onGround()) {
            corpo.setDeltaMovement(new Vec3(0,-0.12,0));
            return Resultado.VOANDO;
        }
        corpo.setDeltaMovement(Vec3.ZERO);
        return Resultado.POUSOU;
    }

    boolean destinoSeguro() {
        return corpo.onGround() && Caminho.seguro((ServerLevel)corpo.level(), corpo.blockPosition());
    }

}
