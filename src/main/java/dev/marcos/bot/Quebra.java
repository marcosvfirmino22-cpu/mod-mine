package dev.marcos.bot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Uma única regra de alcance, tempo, drops e desgaste para todas as tarefas. */
final class Quebra {
    enum Resultado { CORTANDO, QUEBROU, LOTADO, BLOQUEADO, FERRAMENTA }
    private static final double ALCANCE = Player.DEFAULT_BLOCK_INTERACTION_RANGE;
    private static final int PAUSA_ENTRE_BLOCOS = 6;
    private final Mochila mochila;
    private final Mob corpo;
    private BlockPos anterior;
    private BlockState estado;
    private double progresso;
    private int pausa;
    int ultimoTotal;
    private java.util.List<ItemStack> drops = java.util.List.of();
    int ultimoDrop(net.minecraft.world.item.Item tipo) {
        return drops.stream().filter(s -> s.is(tipo)).mapToInt(ItemStack::getCount).sum();
    }

    Quebra(Mochila mochila) { this.mochila = mochila; corpo = mochila.corpo; }
    boolean esperar() {
        if (pausa == 0) return false;
        pausa--;
        return true;
    }
    void limpar() {
        if (anterior != null) ((ServerLevel) corpo.level()).destroyBlockProgress(corpo.getId(), anterior, -1);
        progresso = 0;
        anterior = null;
    }

    /** Mede até a face visível atingida pelo raio, sem atravessar uma parede. */
    static Vec3 pontoDeCorte(ServerLevel mundo, Mob corpo, BlockPos pos) {
        return pontoDeCorte(mundo, corpo, pos, corpo.getEyePosition());
    }

    static Vec3 pontoDeCorte(ServerLevel mundo, Mob corpo, BlockPos pos, Vec3 olho) {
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
        mira = atingir(mundo, corpo, pos, olho, face);
        if (mira != null) return mira;
        // Camadas finas de neve e blocos parciais podem não cobrir o centro do cubo.
        for (var caixa : mundo.getBlockState(pos).getShape(mundo, pos).toAabbs()) {
            var ponto = caixa.getCenter().add(pos.getX(), pos.getY(), pos.getZ());
            mira = atingir(mundo, corpo, pos, olho, ponto);
            if (mira != null) return mira;
        }
        return null;
    }

    /** Uma quina pode continuar à vista quando o centro do bloco fica oculto. */
    static Vec3 miraDeEscavacao(ServerLevel n,Mob mob,BlockPos p,Vec3 olho) {
        if (olho.distanceToSqr(Vec3.atCenterOf(p))>31) return null;
        var normal=pontoDeCorte(n,mob,p,olho);
        if (normal!=null) return normal;
        for (double x:new double[]{0.065,0.935}) for (double y:new double[]{0.065,0.935})
            for (double z:new double[]{0.065,0.935}) {
                var hit=atingir(n,mob,p,olho,new Vec3(p.getX()+x,p.getY()+y,p.getZ()+z));
                if (hit!=null) return hit;
            }
        return null;
    }

    static Vec3 atingir(ServerLevel mundo, Mob corpo, BlockPos pos, Vec3 olho, Vec3 ponto) {
        var hit = mundo.clip(new ClipContext(olho, ponto, ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE, corpo));
        if (hit.getType() != HitResult.Type.BLOCK || !pos.equals(hit.getBlockPos())) return null;
        return olho.distanceToSqr(hit.getLocation()) <= ALCANCE * ALCANCE ? hit.getLocation() : null;
    }

    static Vec3 pontoDeColocacao(ServerLevel mundo, Mob corpo, BlockPos base, BlockPos bloco, Vec3 olho) {
        for (var face : Direction.values()) {
            if (!base.relative(face).equals(bloco)) continue;
            int dx=face.getStepX(), dy=face.getStepY(), dz=face.getStepZ();
            for (double a : new double[]{-0.4,0,0.4}) for (double b : new double[]{-0.4,0,0.4}) {
                var ponto=new Vec3(base.getX()+0.5+0.499*dx+(dx==0 ? a : 0),
                    base.getY()+0.5+0.499*dy+(dy==0 ? (dx==0 ? b : a) : 0),
                    base.getZ()+0.5+0.499*dz+(dz==0 ? b : 0));
                var hit=mundo.clip(new ClipContext(olho,ponto,ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE,corpo));
                if (hit.getType()==HitResult.Type.BLOCK && base.equals(hit.getBlockPos())
                        && hit.getDirection()==face && olho.distanceToSqr(hit.getLocation())<=ALCANCE*ALCANCE)
                    return hit.getLocation();
            }
        }
        return null;
    }

    /** A escolha da ferramenta e o tempo de quebra usam a mesma velocidade. */
    static double velocidade(ServerLevel mundo, ItemStack ferramenta, BlockState bloco) {
        double base = ferramenta.getDestroySpeed(bloco);
        if (base > 1 && ferramenta.isEnchanted()) {
            var eficiencia = mundo.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.EFFICIENCY);
            int nivel = ferramenta.getEnchantments().getLevel(eficiencia);
            if (nivel > 0) base += nivel * nivel + 1;
        }
        return base;
    }

    Resultado cortar(BlockPos alvo, Vec3 mira, boolean minerando) {
        return cortar(alvo,mira,minerando,minerando);
    }

    // Recupere material de obra sem gastar a carga de um pedido na fabricação de ferramentas.
    Resultado recolherApoio(BlockPos alvo, Vec3 mira) {
        return cortar(alvo,mira,false,true);
    }

    private Resultado cortar(BlockPos alvo, Vec3 mira, boolean usarCarga, boolean materialDeObra) {
        ServerLevel mundo = (ServerLevel) corpo.level();
        BlockState bloco = mundo.getBlockState(alvo);
        float dureza = bloco.getDestroySpeed(mundo, alvo);
        if (dureza < 0 || bloco.hasBlockEntity() || !mochila.podeQuebrar(mundo, alvo)) {
            limpar();
            return Resultado.BLOQUEADO;
        }
        if (!alvo.equals(anterior) || estado != bloco) {
            limpar();
            if (!Oficina.preparar(mochila, bloco, usarCarga)) return Resultado.FERRAMENTA;
            anterior = alvo.immutable();
            estado = bloco;
        }
        corpo.getNavigation().stop();
        corpo.getLookControl().setLookAt(mira.x, mira.y, mira.z);

        ItemStack ferramenta = corpo.getMainHandItem();
        double velocidade = velocidade(mundo, ferramenta, bloco);
        if (!corpo.onGround()) velocidade /= 5;
        if (corpo.isEyeInFluid(FluidTags.WATER)) velocidade /= 5;

        // Cada tick contribui com a velocidade válida naquele instante.
        double resistencia = dureza * 30.0;
        progresso += velocidade;
        corpo.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        if (progresso + 1e-7 < resistencia) {
            mundo.destroyBlockProgress(corpo.getId(), alvo, (int) (10 * progresso / resistencia));
            return Resultado.CORTANDO;
        }

        var itens = Block.getDrops(bloco, mundo, alvo, null, corpo, ferramenta);
        limpar();
        if (!mochila.cabe(itens)) return Resultado.LOTADO;
        if (!mundo.destroyBlock(alvo, false)) return Resultado.BLOQUEADO;
        drops = itens;
        ultimoTotal = 0;
        for (ItemStack item : itens) {
            ultimoTotal += item.getCount();
            mochila.guardar(item,materialDeObra);
        }
        if (!ferramenta.isEmpty() && dureza > 0) ferramenta.hurtAndBreak(1, corpo, EquipmentSlot.MAINHAND);
        if (velocidade < resistencia) pausa = PAUSA_ENTRE_BLOCOS;
        return Resultado.QUEBROU;
    }
}
