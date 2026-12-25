package dev.marcos.bot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.SwingAnimation;

/** Barreira de contenção: tapa água ou lava antes de cavar e recolhe o que sobrar. */
final class Vedacao {
    private Vedacao() {}

    /** Só líquido solto. Blocos encharcados e construções ficam como estão. */
    static boolean tapavel(Mochila bolsa,ServerLevel mundo,BlockPos p) {
        if (!mundo.isLoaded(p) || !mundo.getWorldBorder().isWithinBounds(p)) return false;
        var b=mundo.getBlockState(p);
        return !b.getFluidState().isEmpty() && b.getCollisionShape(mundo,p).isEmpty()
            && !b.hasBlockEntity() && bolsa.podeQuebrar(mundo,p);
    }

    /** Primeiro líquido encostado no bloco; fontes têm prioridade sobre a correnteza. */
    static BlockPos vizinho(ServerLevel mundo,BlockPos p) {
        BlockPos corrente=null;
        for (var d:Direction.values()) {
            var v=p.relative(d);
            if (!mundo.isLoaded(v)) continue;
            var fluido=mundo.getFluidState(v);
            if (fluido.isEmpty()) continue;
            if (fluido.isSource()) return v;
            if (corrente==null) corrente=v;
        }
        return corrente;
    }

    static boolean temBlocos(Mochila bolsa) { return Ponte.blocos(bolsa,false)>0; }

    /** Tábuas nunca viram barreira, porque podem queimar. */
    static boolean tapar(Mochila bolsa,BlockPos p) {
        var mundo=(ServerLevel)bolsa.corpo.level();
        int slot=Ponte.slotMaterial(bolsa,false);
        if (slot<0 || !tapavel(bolsa,mundo,p)) return false;
        var bloco=((BlockItem)bolsa.getItem(slot).getItem()).getBlock();
        if (!mundo.setBlockAndUpdate(p,bloco.defaultBlockState())) return false;
        bolsa.consumirBloco(slot);
        bolsa.marcarPonte(p);
        bolsa.barreiras.add(p.immutable());
        bolsa.corpo.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT,true);
        return true;
    }

    /**
     * Quebra, um por vez, as barreiras que já não seguram líquido.
     * Verdadeiro enquanto estiver trabalhando. Em "fora", ignora a chunk que
     * ainda será escavada.
     */
    static boolean recolher(Mochila bolsa,Quebra quebra,BlockPos fora) {
        var corpo=bolsa.corpo;
        var mundo=(ServerLevel)corpo.level();
        if (!corpo.onGround()) return false;
        for (var i=bolsa.barreiras.iterator();i.hasNext();) {
            var p=i.next();
            if (!mundo.isLoaded(p)) continue;
            if (mundo.getBlockState(p).isAir()) { i.remove(); continue; }
            if ((fora!=null && Escavar.contem(fora,p)) || Caminho.apoia(corpo,p) || vizinho(mundo,p)!=null) continue;
            var mira=Quebra.pontoDeCorte(mundo,corpo,p);
            if (mira==null) continue;
            var resultado=quebra.cortar(p,mira,true);
            if (resultado==Quebra.Resultado.CORTANDO) return true;
            i.remove();
            return resultado==Quebra.Resultado.QUEBROU;
        }
        return false;
    }
}
