package dev.marcos.bot;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Abertura local na escavação. Nunca simula a quebra alterando o mundo. */
final class Margem {
    private final Mochila bolsa;
    private final ServerLevel mundo;

    Margem(Mochila bolsa) {
        this.bolsa=bolsa;
        mundo=(ServerLevel)bolsa.corpo.level();
    }

    private boolean paredeFirme(BlockPos p) {
        return Caminho.piso(mundo,p) && !(mundo.getBlockState(p).getBlock() instanceof FallingBlock);
    }

    // Uma abertura na lateral só é admissível se o fluxo não puder sair
    // da casa escavada. Confira de novo antes de cada golpe.
    boolean fechado(BlockPos p,BlockPos liquido) {
        if (p.getY()!=liquido.getY() || p.distManhattan(liquido)!=1
                || !paredeFirme(p.below()) || !Caminho.livre(mundo,p.above())
                || !mundo.getEntities(bolsa.corpo,new AABB(p.above())).isEmpty()) return false;
        for (var d:Direction.Plane.HORIZONTAL) {
            var lado=p.relative(d);
            if (!lado.equals(liquido) && !paredeFirme(lado)) return false;
        }
        return true;
    }

    boolean podeAbrir(BlockPos p,BlockPos liquido) {
        return admissivel(p,liquido,false);
    }

    private boolean admissivel(BlockPos p,BlockPos liquido,boolean preparando) {
        var estado=mundo.getBlockState(p);
        // A mochila também chama as vedações de "ponte" para a coleta não
        // levar os apoios. Aqui só interessa a peça confirmada da contenção.
        boolean propria=Mochila.mesmoMaterial(mundo,p,bolsa.barreiras.get(p));
        // Um raio também pode bater no dique que estamos erguendo a duas
        // casas da fonte. Só reabra a própria tampa ou a janela encostada nela.
        if (propria ? p.distManhattan(liquido)!=1 : !Abertura.natural(estado.getBlock()) || bolsa.ponte(p))
            return false;
        if (estado.getDestroySpeed(mundo,p)<0
                || estado.hasBlockEntity() || !estado.getFluidState().isEmpty()) return false;
        if (!bolsa.conterLiquidos || !Vedacao.temBlocos(bolsa) || !Vedacao.tapavel(bolsa,mundo,liquido)
                || !bolsa.podeQuebrar(mundo,p) || p.getY()<liquido.getY()
                || mundo.getBlockState(p.above()).getBlock() instanceof FallingBlock
                || !mundo.getEntities(bolsa.corpo,new AABB(p).expandTowards(0,1,0)).isEmpty()) return false;
        for (var d:Direction.values()) {
            var v=p.relative(d);
            if (!mundo.isLoaded(v) || mundo.getBlockState(v).hasBlockEntity()) return false;
            if (mundo.getFluidState(v).isEmpty()) continue;
            if (!v.equals(liquido) || (d!=Direction.DOWN && !preparando && !fechado(p,liquido))) return false;
        }
        return true;
    }

    // Só preencha lacunas secas com base estável. Não altere a janela
    // até o mundo confirmar a existência de todas as paredes e do piso.
    Set<BlockPos> lacunas(BlockPos janela,BlockPos liquido,java.util.function.Predicate<BlockPos> permitida) {
        if (janela.getY()!=liquido.getY() || janela.distManhattan(liquido)!=1
                || !permitida.test(janela) || !admissivel(janela,liquido,true)
                || !Caminho.livre(mundo,janela.above())) return Set.of();
        var faltam=new LinkedHashSet<BlockPos>();
        for (var d:Direction.values()) {
            if (d==Direction.UP) continue;
            var p=janela.relative(d);
            if (p.equals(liquido) || paredeFirme(p)) continue;
            if (!permitida.test(p) || !bolsa.podeQuebrar(mundo,p) || !mundo.getBlockState(p).isAir()
                    || !paredeFirme(p.below()) || !mundo.getEntities(bolsa.corpo,new AABB(p)).isEmpty()
                    || !Vedacao.podeDesmontar(bolsa,p)) return Set.of();
            faltam.add(p);
        }
        return faltam;
    }

    // Primeiro a tampa. Depois procure a primeira obstrução entre um apoio
    // alcançável e a fonte. Não retire pedras aleatórias do terreno ao redor.
    List<BlockPos> obstrucoes(BlockPos liquido,Set<BlockPos> rede) {
        var encontrados=new LinkedHashSet<BlockPos>();
        encontrados.add(liquido.above());
        var centro=Vec3.atCenterOf(liquido);
        int raios=0;
        for (var pes:rede) {
            if (pes.distSqr(liquido)>81 || pes.getY()<liquido.getY()-1) continue;
            if (++raios>96) break;
            var olho=Vec3.atBottomCenterOf(pes).add(0,bolsa.corpo.getEyeHeight(),0);
            for (var destino:List.of(centro,centro.add(0,.49,0),centro.add(0,1,0))) {
                var hit=mundo.clip(new ClipContext(olho,destino,ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE,bolsa.corpo));
                if (hit.getType()==HitResult.Type.BLOCK) encontrados.add(hit.getBlockPos().immutable());
            }
        }
        for (var d:Direction.Plane.HORIZONTAL) encontrados.add(liquido.relative(d).above());
        for (var d:Direction.Plane.HORIZONTAL) encontrados.add(liquido.relative(d));
        return new ArrayList<>(encontrados);
    }
}
