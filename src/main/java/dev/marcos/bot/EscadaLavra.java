package dev.marcos.bot;

import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/** A altura da saída ativa pode mudar sem deslocar um degrau já reservado. */
final class EscadaLavra {
    private final BlockPos canto;
    // Altura do primeiro degrau de cada lance e posição no perímetro.
    private final TreeMap<Integer,Integer> lances=new TreeMap<>();

    EscadaLavra(BlockPos canto) { this.canto=canto; }

    BlockPos borda(int numero,int h) {
        int i=Math.floorMod(numero,60);
        return switch (i/15) {
            case 0 -> canto.offset(i,h,0);
            case 1 -> canto.offset(15,h,i-15);
            case 2 -> canto.offset(45-i,h,15);
            default -> canto.offset(0,h,60-i);
        };
    }

    // Cada saída encosta em uma das quatro faces da chunk, nunca na diagonal.
    int indice(BlockPos p) {
        int x=p.getX()-canto.getX(), z=p.getZ()-canto.getZ();
        if (x>=0 && x<16) {
            if (z==-1) return x;
            if (z==16) return 45-x;
        }
        if (z>=0 && z<16) {
            if (x==-1) return (60-z)%60;
            if (x==16) return 15+z;
        }
        return -1;
    }

    void iniciar(BlockPos saida,int camada) {
        int i=indice(saida), h=saida.getY()-2;
        if (i<0) return;
        // Só mude a espiral abaixo do trecho já escavado.
        if (lances.isEmpty() || (h<camada && h<lances.firstKey())) lances.put(h,i);
    }

    BlockPos piso(int altura) {
        Map.Entry<Integer,Integer> inicio=lances.ceilingEntry(altura);
        if (inicio==null) return null;
        return borda(inicio.getValue()+inicio.getKey()-altura,altura);
    }

    boolean reservado(BlockPos p) { return p.equals(piso(p.getY())); }

    void salvar(CompoundTag n) {
        if (lances.isEmpty()) return;
        n.putInt("escada",lances.lastEntry().getValue());
        n.putLongArray("lancesEscada",lances.entrySet().stream()
            .mapToLong(e->borda(e.getValue(),e.getKey()).asLong()).toArray());
    }

    void restaurar(CompoundTag n,BlockPos saida,int minimo,int maximo) {
        for (long v:n.getLongArray("lancesEscada").orElse(new long[0])) {
            var p=BlockPos.of(v);
            if (p.getY()<minimo-2 || p.getY()>maximo) continue;
            for (int i=0;i<60;i++) {
                if (p.equals(borda(i,p.getY()))) { lances.put(p.getY(),i); break; }
            }
        }
        // Até 0.14.0 a altura da espiral era implícita em saidaPe.
        if (lances.isEmpty()) lances.put(saida.getY()-2,Math.floorMod(n.getIntOr("escada",0),60));
    }
}
