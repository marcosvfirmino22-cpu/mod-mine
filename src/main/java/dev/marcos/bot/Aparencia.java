package dev.marcos.bot;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;

/** Lista fechada. O nome sincronizado leva a opção ao cliente sem um segundo mob no servidor. */
public enum Aparencia {
    STEVE("Steve", null), PORCO("Porco", EntityTypes.PIG), VACA("Vaca", EntityTypes.COW),
    OVELHA("Ovelha", EntityTypes.SHEEP), GALINHA("Galinha", EntityTypes.CHICKEN),
    COELHO("Coelho", EntityTypes.RABBIT), ALDEAO("Aldeão", EntityTypes.VILLAGER);

    public final String nome;
    public final EntityType<? extends LivingEntity> tipo;
    Aparencia(String nome, EntityType<? extends LivingEntity> tipo) {
        this.nome = nome;
        this.tipo = tipo;
    }

    Component marca() {
        return Component.literal("Bot").withStyle(e -> e.withInsertion("botmod:" + name()));
    }
    public static Aparencia ler(Entity entidade) {
        if (entidade.getType() != EntityTypes.EVOKER) return null;
        var nome = entidade.getCustomName();
        if (nome == null) return null;
        String codigo = nome.getStyle().getInsertion();
        if (codigo != null) for (var a : values()) if (codigo.equals("botmod:" + a.name())) return a;
        return null;
    }
}
