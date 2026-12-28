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

    private final Busca busca;
    private final Mob corpo;
    private final Mochila mochila;
    private final Madeira tipo;
    private final Quebra quebra;
    private final int pedido;
    private final Set<BlockPos> ignorados = new HashSet<>();
    private int juntados = 0;
    private int desistencias = 0;
    private BlockPos alvo;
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
    boolean concluido() { return juntados>=pedido; }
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
        if (mochila.pilar.ativo()) {
            var estado=mochila.pilar.tick(alvo);
            if (estado==Estado.PAUSADO) motivo=mochila.pilar.erro();
            if (estado!=null) return estado;
        }
        if (juntados >= pedido) return Estado.TERMINOU;
        if (quebra.esperar()) return Estado.TRABALHANDO;
        if (alvo==null) {
            boolean podeConstruir=Ponte.blocos(mochila)>0;
            alvo=busca.avancar(p -> !ignorados.contains(p) && tipo.aceita(mundo.getBlockState(p))
                && mochila.podeQuebrar(mundo,p) && (mochila.cavar || podeConstruir || alcancavel(mundo,p)) && ehArvore(mundo,p.immutable(),new HashSet<>()));
            if (busca.erro()!=null) { motivo=busca.erro(); return Estado.PAUSADO; }
            if (alvo==null) return !busca.acabou() ? Estado.TRABALHANDO :
                ignorados.isEmpty() ? Estado.SEM_ARVORE : Estado.PAUSADO;
            busca.reiniciar();
        }
        boolean carregado=mundo.isLoaded(alvo);
        if (carregado && (!tipo.aceita(mundo.getBlockState(alvo)) || !mochila.podeQuebrar(mundo,alvo))) {
            busca.reiniciar();
            quebra.limpar();
            alvo=null;
            return Estado.TRABALHANDO;
        }
        Vec3 mira = !carregado ? null : mochila.pilar.ativo()
            ? Quebra.miraDeEscavacao(mundo,corpo,alvo,corpo.getEyePosition()) : pontoDeCorte(mundo, corpo, alvo);
        if (busca.ponte.ativa() || mira == null || !corpo.onGround()) {
            quebra.limpar();
            if (!busca.aproximar(alvo)) {
                if (busca.ponte.erro()!=null) { motivo=busca.ponte.erro(); return Estado.PAUSADO; }
                desistir(alvo);
                alvo=null;
                corpo.getNavigation().stop();
                if (++desistencias>=16) return Estado.PAUSADO;
            }
        } else {
            if (Caminho.apoia(corpo,alvo) || Caminho.pisoDeJogador(mundo,alvo)) {
                quebra.limpar(); ignorados.add(alvo); alvo=null;
                return Estado.TRABALHANDO;
            }
            var resultado = quebra.cortar(alvo, mira, false);
            switch (resultado) {
                case LOTADO -> {
                    if (!mochila.pilar.ativo()) return Estado.LOTADO;
                    motivo="Libere espaço na mochila para descer do pilar.";
                    return Estado.PAUSADO;
                }
                case BLOQUEADO, FERRAMENTA -> { ignorados.add(alvo); alvo = null; }
                case QUEBROU -> {
                    juntados += tipo == Madeira.QUALQUER ? quebra.ultimoTotal : quebra.ultimoDrop(tipo.item());
                    alvo = concluido() ? null : mochila.pilar.proximo(p->busca.dentro(p) && !ignorados.contains(p)
                        && tipo.aceita(mundo.getBlockState(p)) && ehArvore(mundo,p,new HashSet<>()),
                        busca::dentro,p->true);
                }
                default -> {}
            }
        }
        return Estado.TRABALHANDO;
    }

    static Vec3 pontoDeCorte(ServerLevel mundo, Mob corpo, BlockPos pos) {
        return Quebra.pontoDeCorte(mundo, corpo, pos);
    }

    @Override public void cancelar() { mochila.pilar.interromper(); quebra.limpar(); corpo.getNavigation().stop(); busca.reiniciar(); }
    @Override public void retomar() { busca.reiniciar(); alvo=null; ignorados.clear(); desistencias=0; }

    /** Do chão, o bot só alcança troncos até uns cinco blocos acima dos pés. */
    private static boolean alcancavel(ServerLevel mundo, BlockPos tronco) {
        for (int d = 1; d <= 6; d++) {
            BlockPos abaixo = tronco.below(d);
            BlockState bloco = mundo.getBlockState(abaixo);
            if (!bloco.is(net.minecraft.tags.BlockTags.LOGS) && !(bloco.getBlock() instanceof LeavesBlock)
                    && !bloco.getCollisionShape(mundo, abaixo).isEmpty()) return true;
        }
        return false;
    }

    /** Se não deu para chegar neste tronco, os de cima na mesma coluna também não dão. */
    private void desistir(BlockPos tronco) {
        var mundo = (ServerLevel) corpo.level();
        ignorados.add(tronco);
        for (BlockPos acima = tronco.above(); mundo.isLoaded(acima) && tipo.aceita(mundo.getBlockState(acima));
                acima = acima.above()) ignorados.add(acima);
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
