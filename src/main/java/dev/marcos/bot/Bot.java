package dev.marcos.bot;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** O bot: por enquanto usa o corpo de um Invocador, sem os ataques e feitiços dele. */
public final class Bot {
    private static final String MARCA = "botmod:ajudante";
    static final double PASSO = 1.0;
    private final Mob corpo;
    private boolean seguindo = true;
    private int espera = 0;
    private final List<ItemStack> mochila = new ArrayList<>();
    private CortarMadeira tarefa;
    private boolean entregando = false;

    Bot(Mob corpo) {
        this.corpo = corpo;
    }

    static Bot criar(ServerPlayer dono) {
        ServerLevel mundo = dono.level();
        Mob mob = EntityTypes.EVOKER.create(mundo, EntitySpawnReason.COMMAND);
        if (mob == null) return null;

        mob.snapTo(dono.getX(), dono.getY(), dono.getZ(), dono.getYRot(), 0.0F);
        prepararCorpo(mob);
        return mundo.addFreshEntity(mob) ? new Bot(mob) : null;
    }

    static void prepararCorpo(Mob mob) {
        mob.addTag(MARCA);
        var jogador = DefaultAttributes.getSupplier(EntityTypes.PLAYER);
        for (var atributo : List.of(Attributes.MOVEMENT_SPEED, Attributes.STEP_HEIGHT, Attributes.JUMP_STRENGTH)) {
            mob.getAttribute(atributo).setBaseValue(jogador.getBaseValue(atributo));
        }
        mob.removeAllGoals(goal -> true); // quem decide o que fazer é o nosso código
        mob.setCustomName(Component.literal("Bot"));
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
    }

    /** A marca acompanha o corpo mesmo se o nome mudar ou a região for recarregada. */
    public static boolean ehAjudante(Entity alvo) {
        return alvo != null && alvo.getType() == EntityTypes.EVOKER && alvo.entityTags().contains(MARCA);
    }

    /** Um passo do bot. "entregar" recebe os itens quando o bot chega ao dono. */
    void tick(LivingEntity dono, Consumer<ItemStack> entregar, Consumer<String> falar) {
        if (corpo.level() != dono.level()) return;

        if (tarefa != null) {
            CortarMadeira.Estado estado = tarefa.tick();
            if (estado == CortarMadeira.Estado.TRABALHANDO) return;
            falar.accept(estado == CortarMadeira.Estado.TERMINOU
                ? "Peguei a madeira. Estou levando."
                : "Não achei mais árvore que eu alcance. Levo o que peguei: " + tarefa.juntados() + ".");
            tarefa.cancelar();
            tarefa = null;
            entregando = true;
            espera = 0;
        }

        if (!seguindo && !entregando) return;
        double distancia = corpo.distanceToSqr(dono); // distância ao quadrado
        if (entregando && distancia <= 4 * 4) {
            mochila.forEach(entregar);
            mochila.clear();
            entregando = false;
            seguindo = true;
        }
        // Para assim que chegar, mesmo entre dois cálculos de caminho.
        if (distancia <= 3 * 3) {
            corpo.getNavigation().stop();
            espera = 0;
        } else if (--espera <= 0) {
            corpo.getNavigation().moveTo(dono, PASSO);
            espera = 10;
        }
    }

    void pegarMadeira(int quantidade) {
        cancelarTarefa();
        tarefa = new CortarMadeira(corpo, mochila, quantidade);
    }

    /** Fica com o machado; devolve o que ele já segurava (vazio se não tinha). */
    ItemStack receberMachado(ItemStack machado) {
        if (tarefa != null) tarefa.reiniciarCorte();
        ItemStack antigo = corpo.getMainHandItem().copy();
        corpo.setItemSlot(EquipmentSlot.MAINHAND, machado.copy());
        corpo.setGuaranteedDrop(EquipmentSlot.MAINHAND); // se o bot morrer, o machado cai
        return antigo;
    }

    static boolean ehMachado(ItemStack item) {
        return item.is(ItemTags.AXES);
    }

    void setSeguindo(boolean valor) {
        cancelarTarefa();
        seguindo = valor;
        espera = 0;
        if (!valor) corpo.getNavigation().stop();
    }

    private void cancelarTarefa() {
        if (tarefa != null) tarefa.cancelar();
        tarefa = null;
        entregando = false;
    }

    /** Devolve o machado e a mochila, para nada sumir junto com o bot. */
    void devolverTudo(Consumer<ItemStack> destino) {
        cancelarTarefa();
        if (corpo.isAlive() && !corpo.getMainHandItem().isEmpty()) {
            destino.accept(corpo.getMainHandItem().copy());
            corpo.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        mochila.forEach(destino);
        mochila.clear();
    }

    Mob corpo() {
        return corpo;
    }

    boolean vivo() {
        return corpo.isAlive();
    }

    void remover() {
        corpo.discard();
    }

    static int avisar(CommandContext<CommandSourceStack> c, String texto) {
        c.getSource().sendSuccess(() -> Component.literal(texto), false);
        return 1;
    }
}
