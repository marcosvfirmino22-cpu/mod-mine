package dev.marcos.bot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** A tarefa de procurar árvores naturais e cortar os troncos até juntar o que foi pedido. */
final class CortarMadeira implements Trabalho {

    private static final int PACIENCIA = 3000;
    private final Busca busca;
    private final Mob corpo;
    private final Mochila mochila;
    private final Madeira tipo;
    private final Quebra quebra;
    private final int pedido;
    private final Set<BlockPos> ignorados = new HashSet<>();
    private int juntados = 0;
    private BlockPos alvo;
    private int tentando = 0;
    private final BlockPos origem;
    private String motivo="Caminho bloqueado até a madeira.";

    CortarMadeira(Mochila mochila, int pedido, Madeira tipo) {
        this(mochila, pedido, tipo, mochila.corpo.blockPosition());
    }

    CortarMadeira(Mochila mochila, int pedido, Madeira tipo, BlockPos origem) {
        this.mochila = mochila;
        this.corpo = mochila.corpo;
        this.pedido = pedido;
        this.tipo = tipo;
        this.origem = origem;
        this.busca = new Busca(mochila,origem);
        this.quebra = new Quebra(mochila);
    }

    String progresso() { return busca.progresso(); }
    int juntados() { return juntados; }
    @Override public String descricao() { return "Madeira " + tipo.nome + " • " + juntados + "/" + pedido + busca.progresso(); }
    @Override public String bloqueio() { return motivo; }
    @Override public void salvar(net.minecraft.nbt.CompoundTag n) {
        n.putInt("madeira", pedido);
        n.putInt("juntados", juntados);
        n.putString("tipo", tipo.nome);
        n.putLong("origem", origem.asLong());
    }

    static CortarMadeira restaurar(Mochila bolsa, net.minecraft.nbt.CompoundTag n) {
        var t = new CortarMadeira(bolsa, n.getIntOr("madeira", 1), Madeira.ler(n.getStringOr("tipo", "qualquer")),
            BlockPos.of(n.getLongOr("origem", bolsa.corpo.blockPosition().asLong())));
        t.juntados = n.getIntOr("juntados", 0);
        t.retomar();
        return t;
    }

    @Override public Estado tick() {
        ServerLevel mundo = (ServerLevel) corpo.level();
        if (juntados >= pedido) return Estado.TERMINOU;
        if (quebra.esperar()) return Estado.TRABALHANDO;
        if (alvo==null) {
            alvo=busca.avancar(p -> !ignorados.contains(p) && tipo.aceita(mundo.getBlockState(p))
                && mochila.podeQuebrar(mundo,p) && ehArvore(mundo,p.immutable(),new HashSet<>()));
            if (busca.erro()!=null) { motivo=busca.erro(); return Estado.PAUSADO; }
            if (alvo==null) return !busca.acabou() ? Estado.TRABALHANDO :
                ignorados.isEmpty() ? Estado.SEM_ARVORE : Estado.PAUSADO;
            tentativaNova();
        }
        boolean carregado=mundo.isLoaded(alvo);
        if (carregado && (!tipo.aceita(mundo.getBlockState(alvo)) || !mochila.podeQuebrar(mundo,alvo))) {
            quebra.limpar();
            alvo=null;
            return Estado.TRABALHANDO;
        }
        Vec3 mira = carregado ? pontoDeCorte(mundo, corpo, alvo) : null;
        if (mira == null || !corpo.onGround()) {
            quebra.limpar();
            if (++tentando>PACIENCIA || (tentando%10==1 && !Caminho.viajar(corpo,alvo,1))) {
                ignorados.add(alvo);
                alvo=null;
                corpo.getNavigation().stop();
                if (ignorados.size()>=16) return Estado.PAUSADO;
            }
        } else {
            var resultado = quebra.cortar(alvo, mira, false);
            switch (resultado) {
                case LOTADO -> { return Estado.LOTADO; }
                case BLOQUEADO, FERRAMENTA -> { ignorados.add(alvo); alvo = null; }
                case QUEBROU -> { juntados += tipo == Madeira.QUALQUER ? quebra.ultimoTotal : quebra.ultimoDrop(tipo.item()); alvo = null; }
                default -> {}
            }
        }
        return Estado.TRABALHANDO;
    }

    static Vec3 pontoDeCorte(ServerLevel mundo, Mob corpo, BlockPos pos) {
        return Quebra.pontoDeCorte(mundo, corpo, pos);
    }

    private void tentativaNova() { tentando=0; busca.reiniciar(); }
    @Override public void cancelar() { quebra.limpar(); corpo.getNavigation().stop(); busca.reiniciar(); }
    @Override public void retomar() { tentativaNova(); alvo=null; ignorados.clear(); }

    /**
     * Árvore natural tem folhas que não foram colocadas por um jogador encostadas nos troncos.
     * Só percorre a coluna da mesma madeira para não incluir pilares vizinhos.
     */
    private static boolean ehArvore(ServerLevel mundo, BlockPos inicio, Set<BlockPos> vistos) {
        Block tipo = mundo.getBlockState(inicio).getBlock();
        ArrayDeque<BlockPos> fila = new ArrayDeque<>();
        fila.add(inicio);
        vistos.add(inicio);
        while (!fila.isEmpty() && vistos.size() <= 128) {
            BlockPos atual = fila.poll();
            for (BlockPos vizinho : BlockPos.betweenClosed(atual.offset(-1, -1, -1), atual.offset(1, 1, 1))) {
                if (!mundo.isLoaded(vizinho)) continue;
                BlockState bloco = mundo.getBlockState(vizinho);
                if (bloco.getBlock() instanceof LeavesBlock && !bloco.getValue(LeavesBlock.PERSISTENT)) return true;
                if (vizinho.getX() == inicio.getX() && vizinho.getZ() == inicio.getZ()
                        && bloco.is(tipo) && vistos.add(vizinho.immutable())) {
                    fila.add(vizinho.immutable());
                }
            }
        }
        return false;
    }
}
