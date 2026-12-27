package dev.marcos.bot;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Uma rede por dono. O índice só avança durante a entrega da mesma carga. */
final class RedeBaus {
    static final int LIMITE = 10;
    private final List<BlockPos> locais = new ArrayList<>();
    private String base = "";
    private int indice;
    private int cheios;

    int total() { return locais.size(); }
    String dimensao() { return base; }
    BlockPos local(int i) { return locais.get(i); }
    BlockPos atual() { return locais.isEmpty() ? null : local(indice); }
    int numero() { return locais.isEmpty() ? 0 : indice+1; }
    void reiniciar() { indice=cheios=0; }

    String lista() {
        if (locais.isEmpty()) return "Sem depósitos. Entrega ao dono.";
        var texto=new StringBuilder("Depósitos "+total()+"/"+LIMITE+" • "+base);
        for (int i=0;i<total();i++)
            texto.append("\n").append(i+1).append(". ").append(local(i).toShortString());
        return texto.toString();
    }

    boolean ocupa(ServerLevel mundo, BlockPos canto) {
        for (var p:locais) if (Deposito.ocupa(mundo,p,canto)) return true;
        return false;
    }

    String impedimento(ServerLevel mundo, String dimensao, BlockPos pos) {
        if (!locais.isEmpty() && !base.equals(dimensao))
            return "A rede está em "+base+". Cadastre os depósitos na mesma dimensão.";
        int i=locais.indexOf(pos);
        if (i<0 && mundo.isLoaded(pos)) {
            var estado=mundo.getBlockState(pos);
            if (estado.getBlock() instanceof ChestBlock && estado.getValue(ChestBlock.TYPE)!=ChestType.SINGLE)
                i=locais.indexOf(pos.relative(ChestBlock.getConnectedDirection(estado)));
        }
        if (i>=0) return "Esse depósito já é o nº "+(i+1)+".";
        if (total()>=LIMITE) return "Limite de "+LIMITE+" depósitos. Remova um para adicionar outro.";
        return null;
    }

    void adicionar(String dimensao, BlockPos pos) {
        base=dimensao;
        locais.add(pos.immutable());
    }

    void remover(int i) {
        locais.remove(i);
        if (locais.isEmpty()) base="";
        reiniciar();
    }

    void limpar() {
        locais.clear();
        base="";
        reiniciar();
    }

    /** Cada destino é tentado no máximo uma vez por viagem. */
    boolean avancar(boolean cheio) {
        if (cheio) cheios++;
        if (indice+1>=total()) return false;
        indice++;
        return true;
    }

    String bloqueio(String ultimo) {
        if (total()<=1) return ultimo;
        if (cheios==total()) return "Todos os depósitos estão cheios para esta carga. Restante na mochila.";
        return "Rede sem espaço ou acesso. "+cheios+" de "+total()+" cheios. Último destino • "+ultimo;
    }

    void salvar(CompoundTag n) {
        if (locais.isEmpty()) return;
        n.putString("base",base);
        n.putLong("bau",local(0).asLong());
        n.putLongArray("baus",locais.stream().mapToLong(BlockPos::asLong).toArray());
    }

    void carregar(CompoundTag n) {
        limpar();
        for (long valor:n.getLongArray("baus").orElse(new long[0])) {
            var p=BlockPos.of(valor);
            if (!locais.contains(p)) locais.add(p);
            if (total()==LIMITE) break;
        }
        // Mundos até a 0.16.1 guardavam só um destino.
        if (locais.isEmpty() && n.contains("bau")) locais.add(BlockPos.of(n.getLongOr("bau",0)));
        if (!locais.isEmpty()) base=n.getStringOr("base","");
    }
}
