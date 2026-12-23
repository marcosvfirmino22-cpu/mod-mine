package dev.marcos.bot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A tarefa de procurar árvores naturais e cortar os troncos até juntar o que foi pedido. */
final class CortarMadeira implements Trabalho {

    private static final int RAIO = 24;
    private static final int PACIENCIA = 200; // 10 segundos tentando chegar em um tronco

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
    private boolean retornando;

    CortarMadeira(Mochila mochila, int pedido, Madeira tipo) {
        this(mochila, pedido, tipo, mochila.corpo.blockPosition());
    }

    CortarMadeira(Mochila mochila, int pedido, Madeira tipo, BlockPos origem) {
        this.mochila = mochila;
        this.corpo = mochila.corpo;
        this.pedido = pedido;
        this.tipo = tipo;
        this.origem = origem;
        this.quebra = new Quebra(mochila);
    }

    int juntados() { return juntados; }
    @Override public String descricao() { return "Madeira " + tipo.nome + " • " + juntados + "/" + pedido; }
    @Override public String bloqueio() { return "Não consigo voltar até a área de coleta."; }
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
        if (retornando && corpo.blockPosition().distSqr(origem) > 36) {
            if (tentando++ % 20 == 0) corpo.getNavigation().moveTo(origem.getX()+0.5, origem.getY(), origem.getZ()+0.5, Bot.PASSO);
            return tentando > 1200 ? Estado.PAUSADO : Estado.TRABALHANDO;
        }
        retornando = false;
        if (quebra.esperar()) return Estado.TRABALHANDO;
        if (alvo == null || !mundo.isLoaded(alvo) || !tipo.aceita(mundo.getBlockState(alvo))) {
            quebra.limpar();
            alvo = procurar(mundo);
            tentando = 0;
            if (alvo == null) return Estado.SEM_ARVORE;
        }

        Vec3 mira = pontoDeCorte(mundo, corpo, alvo);
        if (mira == null) {
            quebra.limpar();
            if (tentando % 10 == 0) corpo.getNavigation().moveTo(alvo.getX()+0.5, alvo.getY(), alvo.getZ()+0.5, Bot.PASSO);
            if (++tentando > PACIENCIA) {
                ignorados.add(alvo);
                alvo = null;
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

    @Override public void cancelar() { quebra.limpar(); corpo.getNavigation().stop(); }
    @Override public void retomar() { tentando = 0; retornando = true; ignorados.clear(); }

    private BlockPos procurar(ServerLevel mundo) {
        BlockPos centro = corpo.blockPosition();
        List<BlockPos> troncos = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(centro.offset(-RAIO, -4, -RAIO), centro.offset(RAIO, 5, RAIO))) {
            if (!ignorados.contains(pos) && mundo.isLoaded(pos) && tipo.aceita(mundo.getBlockState(pos)) && mochila.podeQuebrar(mundo, pos)) {
                troncos.add(pos.immutable());
            }
        }
        troncos.sort(Comparator.comparingDouble(pos -> pos.distSqr(centro)));

        Set<BlockPos> construcoes = new HashSet<>();
        for (BlockPos tronco : troncos) {
            if (construcoes.contains(tronco)) continue;
            Set<BlockPos> grupo = new HashSet<>();
            if (ehArvore(mundo, tronco, grupo)) return tronco;
            construcoes.addAll(grupo);
        }
        return null;
    }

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
