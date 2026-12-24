package dev.marcos.bot;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Lista fechada. O nome sincronizado leva a opção ao cliente sem um segundo mob no servidor. */
public enum Aparencia {
    STEVE("Steve", null), PORCO("Porco", EntityTypes.PIG), VACA("Vaca", EntityTypes.COW),
    OVELHA("Ovelha", EntityTypes.SHEEP), GALINHA("Galinha", EntityTypes.CHICKEN),
    COELHO("Coelho", EntityTypes.RABBIT), ALDEAO("Aldeão", EntityTypes.VILLAGER),
    PAPAGAIO("Papagaio", EntityTypes.PARROT);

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

    public static SoundEvent somDoInvocador(Aparencia aparencia, SoundEvent som) {
        if (som==null) return null;
        var chave = BuiltInRegistries.SOUND_EVENT.getKey(som);
        if (chave == null || !chave.getNamespace().equals("minecraft")
                || !chave.getPath().startsWith("entity.evoker.")) return som;
        if (aparencia == STEVE) {
            return chave.getPath().endsWith(".hurt") ? SoundEvents.PLAYER_HURT
                : chave.getPath().endsWith(".death") ? SoundEvents.PLAYER_DEATH : null;
        }
        boolean ambiente = chave.getPath().endsWith(".ambient");
        boolean dano = chave.getPath().endsWith(".hurt");
        boolean morte = chave.getPath().endsWith(".death");
        if (!ambiente && !dano && !morte) return null;
        return switch (aparencia) {
            case PORCO -> ambiente ? SoundEvents.PIG_AMBIENT : dano ? SoundEvents.PIG_HURT : SoundEvents.PIG_DEATH;
            case VACA -> ambiente ? SoundEvents.COW_AMBIENT : dano ? SoundEvents.COW_HURT : SoundEvents.COW_DEATH;
            case OVELHA -> ambiente ? SoundEvents.SHEEP_AMBIENT : dano ? SoundEvents.SHEEP_HURT : SoundEvents.SHEEP_DEATH;
            case GALINHA -> ambiente ? SoundEvents.CHICKEN_AMBIENT : dano ? SoundEvents.CHICKEN_HURT : SoundEvents.CHICKEN_DEATH;
            case COELHO -> ambiente ? SoundEvents.RABBIT_AMBIENT : dano ? SoundEvents.RABBIT_HURT : SoundEvents.RABBIT_DEATH;
            case ALDEAO -> ambiente ? SoundEvents.VILLAGER_AMBIENT : dano ? SoundEvents.VILLAGER_HURT : SoundEvents.VILLAGER_DEATH;
            case PAPAGAIO -> ambiente ? SoundEvents.PARROT_AMBIENT : dano ? SoundEvents.PARROT_HURT : SoundEvents.PARROT_DEATH;
            case STEVE -> null;
        };
    }

    public static SoundEvent somDePasso(Aparencia aparencia) {
        return switch (aparencia) {
            case PORCO -> SoundEvents.PIG_STEP;
            case VACA -> SoundEvents.COW_STEP;
            case OVELHA -> SoundEvents.SHEEP_STEP;
            case GALINHA -> SoundEvents.CHICKEN_STEP;
            case COELHO -> SoundEvents.RABBIT_JUMP;
            case PAPAGAIO -> SoundEvents.PARROT_STEP;
            case STEVE, ALDEAO -> null;
        };
    }
}
