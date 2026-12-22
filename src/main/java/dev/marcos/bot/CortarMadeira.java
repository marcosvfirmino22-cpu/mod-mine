package dev.marcos.bot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A tarefa de procurar árvores naturais e cortar os troncos até juntar o que foi pedido. */
final class CortarMadeira {
    enum Estado { TRABALHANDO, TERMINOU, SEM_ARVORE }

    private static final int RAIO = 24;
    private static final double ALCANCE = 5.0;
    private static final int PACIENCIA = 200; // 10 segundos tentando chegar em um tronco

    private final Mob corpo;
    private final List<ItemStack> mochila;
    private final int pedido;
    private final Set<BlockPos> ignorados = new HashSet<>();
    private int juntados = 0;
    private BlockPos alvo;
    private int tentando = 0;
    private int cortando = 0;

    CortarMadeira(Mob corpo, List<ItemStack> mochila, int pedido) {
        this.corpo = corpo;
        this.mochila = mochila;
        this.pedido = pedido;
    }

    int juntados() {
        return juntados;
    }

    Estado tick() {
        ServerLevel mundo = (ServerLevel) corpo.level();
        if (juntados >= pedido) return Estado.TERMINOU;

        if (alvo == null || !mundo.getBlockState(alvo).is(BlockTags.LOGS)) {
            limparRachadura(mundo);
            alvo = procurar(mundo);
            tentando = 0;
            cortando = 0;
            if (alvo == null) return Estado.SEM_ARVORE;
        }

        double alcance = corpo.getEyePosition().distanceToSqr(alvo.getX() + 0.5, alvo.getY() + 0.5, alvo.getZ() + 0.5);
        if (alcance > ALCANCE * ALCANCE) {
            limparRachadura(mundo);
            cortando = 0;
            if (tentando % 10 == 0) {
                corpo.getNavigation().moveTo(alvo.getX() + 0.5, alvo.getY(), alvo.getZ() + 0.5, Bot.PASSO);
            }
            if (++tentando > PACIENCIA) { // não dá para chegar: tenta outro
                ignorados.add(alvo);
                alvo = null;
            }
        } else {
            cortar(mundo);
        }
        return Estado.TRABALHANDO;
    }

    private void cortar(ServerLevel mundo) {
        corpo.getNavigation().stop();
        corpo.getLookControl().setLookAt(alvo.getX() + 0.5, alvo.getY() + 0.5, alvo.getZ() + 0.5);

        BlockState bloco = mundo.getBlockState(alvo);
        ItemStack ferramenta = corpo.getMainHandItem();
        // Mesma conta do jogo para um jogador: a ferramenta certa acelera o corte.
        float velocidade = Math.max(1.0F, ferramenta.getDestroySpeed(bloco));
        int duracao = Math.max(1, (int) Math.ceil(bloco.getDestroySpeed(mundo, alvo) * 30 / velocidade));

        cortando++;
        mundo.destroyBlockProgress(corpo.getId(), alvo, cortando * 10 / duracao);
        if (cortando < duracao) return;

        for (ItemStack item : Block.getDrops(bloco, mundo, alvo, null, corpo, ferramenta)) {
            juntados += item.getCount();
            guardar(item);
        }
        limparRachadura(mundo);
        mundo.destroyBlock(alvo, false);
        if (!ferramenta.isEmpty()) ferramenta.hurtAndBreak(1, corpo, EquipmentSlot.MAINHAND);
        alvo = null;
    }

    private void guardar(ItemStack novo) {
        for (ItemStack item : mochila) {
            if (ItemStack.isSameItemSameComponents(item, novo)
                    && item.getCount() + novo.getCount() <= item.getMaxStackSize()) {
                item.grow(novo.getCount());
                return;
            }
        }
        mochila.add(novo.copy());
    }

    void cancelar() {
        limparRachadura((ServerLevel) corpo.level());
        corpo.getNavigation().stop();
    }

    private void limparRachadura(ServerLevel mundo) {
        if (alvo != null) mundo.destroyBlockProgress(corpo.getId(), alvo, -1);
    }

    /** O tronco de árvore natural mais próximo que o bot ainda não desistiu de alcançar. */
    private BlockPos procurar(ServerLevel mundo) {
        BlockPos centro = corpo.blockPosition();
        List<BlockPos> troncos = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(centro.offset(-RAIO, -4, -RAIO), centro.offset(RAIO, 5, RAIO))) {
            if (!ignorados.contains(pos) && mundo.getBlockState(pos).is(BlockTags.LOGS)) {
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
