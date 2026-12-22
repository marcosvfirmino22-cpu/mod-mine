package dev.marcos.bot;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/** O bot: por enquanto usa o corpo de um Invocador, sem os ataques e feitiços dele. */
public final class Bot {
    private static final String MARCA = "botmod:ajudante";
    private static final double VELOCIDADE = 1.3;
    private final Mob corpo;
    private boolean seguindo = true;
    private int espera = 0;

    private Bot(Mob corpo) {
        this.corpo = corpo;
    }

    static Bot criar(ServerPlayer dono) {
        ServerLevel mundo = dono.level();
        Entity entidade = BuiltInRegistries.ENTITY_TYPE
            .getValue(Identifier.withDefaultNamespace("evoker"))
            .create(mundo, EntitySpawnReason.COMMAND);
        if (!(entidade instanceof Mob mob)) return null;

        mob.snapTo(dono.getX(), dono.getY(), dono.getZ(), dono.getYRot(), 0.0F);
        prepararCorpo(mob);
        return mundo.addFreshEntity(mob) ? new Bot(mob) : null;
    }

    static void prepararCorpo(Mob mob) {
        mob.addTag(MARCA);
        mob.removeAllGoals(goal -> true); // quem decide o que fazer é o nosso código
        mob.setCustomName(Component.literal("Bot"));
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
    }

    /** A marca acompanha o corpo mesmo se o nome mudar ou a região for recarregada. */
    public static boolean ehAjudante(Entity alvo) {
        return alvo != null && alvo.getType() == EntityType.EVOKER && alvo.entityTags().contains(MARCA);
    }

    void tick(ServerPlayer dono) {
        if (!seguindo || corpo.level() != dono.level()) return;
        if (--espera > 0) return; // recalcula o caminho a cada meio segundo
        espera = 10;

        double distancia = corpo.distanceToSqr(dono); // distância ao quadrado
        if (distancia > 24 * 24 && dono.onGround()) {
            corpo.teleportTo(dono.getX(), dono.getY(), dono.getZ()); // ficou muito para trás
        } else if (distancia > 4 * 4) {
            corpo.getNavigation().moveTo(dono, VELOCIDADE);
        } else {
            corpo.getNavigation().stop();
        }
    }

    void setSeguindo(boolean valor) {
        seguindo = valor;
        espera = 0;
        if (!valor) corpo.getNavigation().stop();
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
