package dev.marcos.bot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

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
    private static final double ALCANCE = Player.DEFAULT_BLOCK_INTERACTION_RANGE;
    private static final int PAUSA_ENTRE_BLOCOS = 6;
    private static final int PACIENCIA = 200; // 10 segundos tentando chegar em um tronco

    private final Mob corpo;
    private final List<ItemStack> mochila;
    private final int pedido;
    private final Set<BlockPos> ignorados = new HashSet<>();
    private int juntados = 0;
    private BlockPos alvo;
    private int tentando = 0;
    private double progresso;
    private int pausa;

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

        if (pausa > 0) {
            pausa--;
            return Estado.TRABALHANDO;
        }

        if (alvo == null || !mundo.getBlockState(alvo).is(BlockTags.LOGS)) {
            limparRachadura(mundo);
            alvo = procurar(mundo);
            tentando = 0;
            progresso = 0;
            if (alvo == null) return Estado.SEM_ARVORE;
        }

        Vec3 mira = pontoDeCorte(mundo, corpo, alvo);
        if (mira == null) {
            limparRachadura(mundo);
            progresso = 0;
            if (tentando % 10 == 0) {
                corpo.getNavigation().moveTo(alvo.getX() + 0.5, alvo.getY(), alvo.getZ() + 0.5, Bot.PASSO);
            }
            if (++tentando > PACIENCIA) { // não dá para chegar: tenta outro
                ignorados.add(alvo);
                alvo = null;
            }
        } else {
            cortar(mundo, mira);
        }
        return Estado.TRABALHANDO;
    }

    /** Mede até a face visível atingida pelo raio, sem atravessar uma parede. */
    static Vec3 pontoDeCorte(ServerLevel mundo, Mob corpo, BlockPos pos) {
        Vec3 olho = corpo.getEyePosition();
        Vec3 centro = Vec3.atCenterOf(pos);
        if (olho.distanceToSqr(centro) > (ALCANCE + 1) * (ALCANCE + 1)) return null;
        Vec3 mira = atingir(mundo, corpo, pos, olho, centro);
        if (mira != null) return mira;

        // Encostado na árvore, o bloco de cima pode esconder o centro do de baixo.
        // Tenta a face mais próxima e exige a mesma linha de visão desobstruída.
        Vec3 face = new Vec3(
            Math.clamp(olho.x, pos.getX() + 0.0001, pos.getX() + 0.9999),
            Math.clamp(olho.y, pos.getY() + 0.01, pos.getY() + 0.99),
            Math.clamp(olho.z, pos.getZ() + 0.0001, pos.getZ() + 0.9999));
        return atingir(mundo, corpo, pos, olho, face);
    }

    private static Vec3 atingir(ServerLevel mundo, Mob corpo, BlockPos pos, Vec3 olho, Vec3 ponto) {
        var hit = mundo.clip(new ClipContext(olho, ponto, ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE, corpo));
        if (hit.getType() != HitResult.Type.BLOCK || !pos.equals(hit.getBlockPos())) return null;
        return olho.distanceToSqr(hit.getLocation()) <= ALCANCE * ALCANCE ? hit.getLocation() : null;
    }

    private void cortar(ServerLevel mundo, Vec3 mira) {
        corpo.getNavigation().stop();
        corpo.getLookControl().setLookAt(mira.x, mira.y, mira.z);

        BlockState bloco = mundo.getBlockState(alvo);
        ItemStack ferramenta = corpo.getMainHandItem();
        double velocidade = ferramenta.getDestroySpeed(bloco);
        if (velocidade > 1 && ferramenta.isEnchanted()) {
            var eficiencia = mundo.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.EFFICIENCY);
            int nivel = ferramenta.getEnchantments().getLevel(eficiencia);
            if (nivel > 0) velocidade += nivel * nivel + 1;
        }
        if (!corpo.onGround()) velocidade /= 5;
        if (corpo.isEyeInFluid(FluidTags.WATER)) velocidade /= 5;

        // Cada tick contribui com a velocidade válida naquele instante.
        double resistencia = bloco.getDestroySpeed(mundo, alvo) * 30.0;
        progresso += velocidade;
        corpo.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        if (progresso + 1e-7 < resistencia) {
            mundo.destroyBlockProgress(corpo.getId(), alvo, (int) (10 * progresso / resistencia));
            return;
        }

        var itens = Block.getDrops(bloco, mundo, alvo, null, corpo, ferramenta);
        limparRachadura(mundo);
        if (mundo.destroyBlock(alvo, false)) {
            for (ItemStack item : itens) {
                juntados += item.getCount();
                guardar(item);
            }
            if (!ferramenta.isEmpty()) ferramenta.hurtAndBreak(1, corpo, EquipmentSlot.MAINHAND);
            if (velocidade < resistencia) pausa = PAUSA_ENTRE_BLOCOS;
        } else {
            ignorados.add(alvo);
        }
        alvo = null;
    }

    void reiniciarCorte() {
        limparRachadura((ServerLevel) corpo.level());
        progresso = 0;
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
