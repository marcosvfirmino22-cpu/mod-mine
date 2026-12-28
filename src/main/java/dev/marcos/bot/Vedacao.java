package dev.marcos.bot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Contenção local. Planejar uma posição não concede permissão para colocar de longe. */
final class Vedacao {
    private final Mochila bolsa;
    private final Mob corpo;
    private final ServerLevel mundo;
    private int espera, andando, tentativas;
    private boolean semAcesso;
    boolean semAcesso() { return semAcesso; }
    private BlockPos vedado;
    BlockPos vedado() { return vedado; }
    private String erro, status="";

    Vedacao(Mochila bolsa) {
        this.bolsa=bolsa;
        corpo=bolsa.corpo;
        mundo=(ServerLevel)corpo.level();
    }

    String erro() { return erro; }
    String status() { return status; }
    void limpar() {
        if (andando>0) corpo.getNavigation().stop();
        espera=andando=tentativas=0;
        status="";
    }

    boolean esperar() {
        if (espera>0) { espera--; return true; }
        if (andando>0) {
            if (--andando>0 && !corpo.getNavigation().isDone()) return true;
            corpo.getNavigation().stop();
            andando=0;
        }
        status="";
        return false;
    }

    // Um bloco encharcado, alga ou recipiente nunca vira material de aterro.
    static boolean tapavel(Mochila bolsa,ServerLevel mundo,BlockPos p) {
        if (!bolsa.conterLiquidos || !bolsa.podeQuebrar(mundo,p)) return false;
        var b=mundo.getBlockState(p);
        return b.is(Blocks.WATER) || b.is(Blocks.LAVA);
    }

    static List<BlockPos> vizinhos(ServerLevel mundo,BlockPos p) {
        var lista=new ArrayList<BlockPos>();
        for (var d:Direction.values()) {
            var v=p.relative(d);
            if (mundo.isLoaded(v) && !mundo.getFluidState(v).isEmpty()) lista.add(v);
        }
        return lista;
    }

    static boolean temBlocos(Mochila bolsa) { return Ponte.blocos(bolsa,false)>0; }

    static Vec3 mirar(Mochila bolsa,BlockPos p,Vec3 olho) {
        if (olho.distanceToSqr(Vec3.atCenterOf(p))>31) return null;
        var mundo=(ServerLevel)bolsa.corpo.level();
        for (var d:Direction.values()) {
            var base=p.relative(d);
            if (!Caminho.piso(mundo,base) || mundo.getBlockState(base).hasBlockEntity()
                    || !bolsa.podeQuebrar(mundo,base)) continue;
            var mira=Quebra.pontoDeColocacao(mundo,bolsa.corpo,base,p,olho);
            if (mira!=null) return mira;
        }
        return null;
    }

    static boolean tapar(Mochila bolsa,BlockPos p) {
        return colocar(bolsa,p,false);
    }

    boolean erguer(BlockPos p) {
        if (!colocar(bolsa,p,true)) return false;
        status=" • Construindo barreira em "+p.toShortString();
        espera=6;
        return true;
    }

    private static boolean colocar(Mochila bolsa,BlockPos p,boolean parede) {
        var mob=bolsa.corpo;
        var mundo=(ServerLevel)mob.level();
        if (parede) {
            if (!bolsa.conterLiquidos || !bolsa.podeQuebrar(mundo,p) || !mundo.getBlockState(p).isAir()
                    || Ponte.blocos(bolsa,false)<2) return false;
        } else if (!tapavel(bolsa,mundo,p)) return false;
        var pes=mob.blockPosition();
        if (!mob.onGround() || mob.isNoGravity() || !Caminho.seguro(mundo,pes)
                || !Caminho.apoia(mob,pes.below()) || mob.isInWater() || mob.isInLava()
                || mob.getBoundingBox().intersects(new AABB(p))
                || !mundo.getEntities(mob,new AABB(p)).isEmpty()) return false;
        var mira=mirar(bolsa,p,mob.getEyePosition());
        if (mira==null) return false;
        int slot=Ponte.slotMaterial(bolsa,false);
        if (slot<0) return false;
        var bloco=((BlockItem)bolsa.getItem(slot).getItem()).getBlock();
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(mira.x,mira.y,mira.z);
        if (!mundo.setBlockAndUpdate(p,bloco.defaultBlockState())) return false;
        bolsa.consumirBloco(slot);
        bolsa.barreiras.put(p.immutable(),bloco);
        if (bolsa.barreiras.size()>4096) bolsa.barreiras.pollFirstEntry();
        mob.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT,true);
        return true;
    }

    private boolean falha(String causa) {
        limpar();
        erro=causa;
        return false;
    }

    /** Uma ação por vez. Após caminhar, consulte os líquidos e a face novamente. */
    boolean conter(List<BlockPos> alvos,Caminho rota,BlockPos retirar) {
        semAcesso=false;
        vedado=null;
        var de=corpo.blockPosition();
        if (!bolsa.conterLiquidos) return falha("Contenção desligada. Ative Conter líquidos.");
        var ordem=new ArrayList<>(alvos);
        ordem.sort(Comparator.<BlockPos>comparingInt(p->mundo.getFluidState(p).isSource()?0:1)
            .thenComparingDouble(p->p.distSqr(de)));
        var primeiro=ordem.getFirst();
        ordem.removeIf(p->!tapavel(bolsa,mundo,p) || !mundo.getEntities(corpo,new AABB(p)).isEmpty());
        if (ordem.isEmpty()) return falha("Líquido protegido ou espaço ocupado em "+primeiro.toShortString()+".");
        String onde=" em "+primeiro.toShortString()+".";
        if (!temBlocos(bolsa)) return falha("Faltam blocos para conter o líquido"+onde+" Reponha pedra ou terra e continue.");
        if (++tentativas>16) return falha("Não consegui chegar à margem"+onde);
        if (!corpo.onGround()) return true;
        if (!Caminho.seguro(mundo,de)) return falha("Preciso de piso firme e seco para conter o líquido"+onde);
        if (rota==null) rota=new Caminho(mundo,null,null);
        var mapa=rota.buscar(de,null,Caminho.apoioPerigoso(corpo));
        if (rota.saida!=null && !mapa.containsKey(rota.saida)) return falha("Sem caminho de volta à borda.");
        // Em escavações, tente chegar às fontes antes de gastar a reserva
        // com correntes próximas que se formariam de novo.
        int corte=0;
        if (rota.saida!=null) while (corte<ordem.size() && mundo.getFluidState(ordem.get(corte)).isSource()) corte++;
        if (tentar(ordem.subList(0,corte),mapa,retirar) || tentar(ordem.subList(corte,ordem.size()),mapa,retirar))
            return true;
        semAcesso=true;
        return falha("Sem face visível ou acesso seco para conter o líquido"+onde+" Abra acesso pela margem.");
    }

    private boolean tentar(List<BlockPos> ordem,java.util.Map<BlockPos,BlockPos> mapa,BlockPos retirar) {
        if (ordem.isEmpty()) return false;
        var de=corpo.blockPosition();
        for (var p:ordem) {
            boolean lava=mundo.getBlockState(p).is(Blocks.LAVA);
            if (tapar(bolsa,p)) {
                vedado=p;
                status=lava ? " • Contendo lava" : " • Contendo água";
                espera=lava?10:6;
                tentativas=0;
                return true;
            }
        }
        // A busca é limitada à malha de chão seco e, na escavação, à chunk e sua borda.
        for (var pes:mapa.keySet()) {
            if (pes.below().equals(retirar)) continue;
            var centro=Vec3.atBottomCenterOf(pes);
            var olho=centro.add(0,corpo.getEyeHeight(),0);
            for (var p:ordem) {
                if (pes.distSqr(p)>58 || mirar(bolsa,p,olho)==null) continue;
                if (de.equals(pes)) {
                    if (corpo.position().distanceToSqr(centro)<0.005) continue;
                    corpo.getMoveControl().setWantedPosition(centro.x,centro.y,centro.z,Bot.PASSO);
                    espera=3;
                } else {
                    if (!Caminho.andar(corpo,mapa,pes)) continue;
                    andando=60;
                }
                status=" • Indo à margem para conter o líquido";
                return true;
            }
        }
        return false;
    }

    static boolean podeDesmontar(Mochila bolsa,BlockPos p) {
        return podeDesmontar(bolsa,p,null);
    }

    // Exceção exclusiva da escavação. A água ou lava de baixo não sobe.
    // Qualquer face molhada acima ou ao lado ainda impede o desmonte.
    static boolean podeDesmontar(Mochila bolsa,BlockPos p,BlockPos fonteAbaixo) {
        var mundo=(ServerLevel)bolsa.corpo.level();
        if (!mundo.getEntities(bolsa.corpo,new AABB(p.above())).isEmpty()
                || mundo.getBlockState(p.above()).getBlock() instanceof FallingBlock) return false;
        for (var d:Direction.values()) {
            var v=p.relative(d);
            if (!mundo.isLoaded(v) || mundo.getBlockState(v).hasBlockEntity()) return false;
            if (!mundo.getFluidState(v).isEmpty()
                    && !(d==Direction.DOWN && v.equals(fonteAbaixo) && tapavel(bolsa,mundo,v))) return false;
        }
        return true;
    }

    /** Retire apenas a própria barreira, sem soltar líquido, areia ou um jogador. */
    static boolean recolher(Mochila bolsa,Quebra quebra) {
        var corpo=bolsa.corpo;
        var mundo=(ServerLevel)corpo.level();
        if (!bolsa.conterLiquidos || !corpo.onGround() || !Caminho.seguro(mundo,corpo.blockPosition())) return false;
        for (var i=bolsa.barreiras.entrySet().iterator();i.hasNext();) {
            var entrada=i.next();
            var p=entrada.getKey();
            if (!mundo.isLoaded(p)) continue;
            if (!Mochila.mesmoMaterial(mundo,p,entrada.getValue())) { i.remove(); continue; }
            if (corpo.blockPosition().distSqr(p)>58 || Caminho.apoia(corpo,p)
                    || !bolsa.podeQuebrar(mundo,p) || !podeDesmontar(bolsa,p)) continue;
            var mira=Quebra.pontoDeCorte(mundo,corpo,p);
            if (mira==null) continue;
            var resultado=quebra.cortar(p,mira,true);
            if (resultado==Quebra.Resultado.CORTANDO) return true;
            if (resultado==Quebra.Resultado.QUEBROU) { i.remove(); return true; }
        }
        return false;
    }
}
