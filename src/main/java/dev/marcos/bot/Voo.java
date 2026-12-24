package dev.marcos.bot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Voo {
    private static final Direction[] DIRECOES = {
        Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP
    };
    private final Mob corpo;
    private final List<BlockPos> rota = new ArrayList<>();
    private int proximo, parado;
    private double distanciaAnterior = Double.MAX_VALUE;
    private BlockPos alvo;

    Voo(Mob corpo) { this.corpo = corpo; }

    boolean iniciar(BlockPos destino) {
        alvo = destino == null ? null : destino.immutable();
        rota.clear();
        proximo = parado = 0;
        distanciaAnterior = Double.MAX_VALUE;
        var mundo = (ServerLevel)corpo.level();
        var inicio = corpo.blockPosition();
        var anteriores = new LinkedHashMap<BlockPos, BlockPos>();
        var fila = new ArrayDeque<BlockPos>();
        anteriores.put(inicio, inicio);
        fila.add(inicio);
        BlockPos fim = null;
        while (!fila.isEmpty() && anteriores.size() < 4096) {
            var atual = fila.remove();
            if (seguro(mundo, atual) && (alvo == null || perto(atual, alvo))) {
                fim = atual;
                break;
            }
            for (var direcao : DIRECOES) {
                var seguinte = atual.relative(direcao);
                if (Math.abs(seguinte.getX()-inicio.getX()) > 24
                        || Math.abs(seguinte.getZ()-inicio.getZ()) > 24
                        || Math.abs(seguinte.getY()-inicio.getY()) > 16
                        || anteriores.containsKey(seguinte) || !espacoLivre(mundo, seguinte)) continue;
                anteriores.put(seguinte, atual);
                fila.add(seguinte);
            }
        }
        if (fim == null) return false;
        for (var atual = fim; !atual.equals(inicio); atual = anteriores.get(atual)) rota.add(atual);
        java.util.Collections.reverse(rota);
        return true;
    }

    private static boolean perto(BlockPos pos, BlockPos alvo) {
        return Math.abs(pos.getY()-alvo.getY()) <= 2
            && Math.abs(pos.getX()-alvo.getX()) + Math.abs(pos.getZ()-alvo.getZ()) <= 2;
    }

    private boolean seguro(ServerLevel mundo, BlockPos pos) {
        return Caminho.seguro(mundo, pos) && espacoLivre(mundo, pos);
    }

    private boolean espacoLivre(ServerLevel mundo, BlockPos pos) {
        var caixaAtual = corpo.getBoundingBox();
        double dx=pos.getX()+0.5-corpo.getX(), dy=pos.getY()-corpo.getY(), dz=pos.getZ()+0.5-corpo.getZ();
        var caixa=caixaAtual.move(dx,dy,dz);
        var minimo=BlockPos.containing(caixa.minX-0.2,caixa.minY+1.0e-5,caixa.minZ-0.2);
        var maximo=BlockPos.containing(caixa.maxX+0.2,caixa.maxY-1.0e-5,caixa.maxZ+0.2);
        for (var bloco : BlockPos.betweenClosed(minimo,maximo)) {
            var estado=mundo.getBlockState(bloco);
            if (!Caminho.livre(mundo, bloco) || estado.is(Blocks.CAMPFIRE) || estado.is(Blocks.SOUL_CAMPFIRE)
                    || estado.is(Blocks.MAGMA_BLOCK) || estado.is(Blocks.CACTUS)) return false;
        }
        return mundo.noCollision(corpo, caixa);
    }

    boolean tick() {
        while (proximo < rota.size()) {
            var bloco=rota.get(proximo);
            var destino=new Vec3(bloco.getX()+0.5,bloco.getY(),bloco.getZ()+0.5);
            var delta=destino.subtract(corpo.position());
            double distancia=delta.length();
            if (distancia < 0.3) {
                proximo++;
                parado=0;
                distanciaAnterior=Double.MAX_VALUE;
                continue;
            }
            if (distancia >= distanciaAnterior-0.01) parado++;
            else parado=0;
            if (parado>40) return true;
            distanciaAnterior=distancia;
            corpo.setDeltaMovement(delta.scale(Math.min(0.24,0.24/distancia)));
            return false;
        }
        if (!corpo.onGround()) {
            corpo.setDeltaMovement(new Vec3(0,-0.12,0));
            return false;
        }
        corpo.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    boolean destinoSeguro() {
        return corpo.onGround() && Caminho.seguro((ServerLevel)corpo.level(), corpo.blockPosition());
    }
}
