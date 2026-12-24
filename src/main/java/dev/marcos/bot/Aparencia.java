package dev.marcos.bot;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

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
        boolean ambiente = chave.getPath().endsWith(".ambient");
        boolean dano = chave.getPath().endsWith(".hurt");
        boolean morte = chave.getPath().endsWith(".death");
        if (!ambiente && !dano && !morte) return null;
        if (aparencia==STEVE && ambiente) return null;
        String entidade=switch (aparencia) {
            case STEVE -> "player";
            case PORCO -> "pig";
            case VACA -> "cow";
            case OVELHA -> "sheep";
            case GALINHA -> "chicken";
            case COELHO -> "rabbit";
            case ALDEAO -> "villager";
            case PAPAGAIO -> "parrot";
        };
        String tipo=ambiente ? "ambient" : dano ? "hurt" : "death";
        return evento("entity."+entidade+"."+tipo);
    }

    public static SoundEvent somDePasso(Aparencia aparencia) {
        String path=switch (aparencia) {
            case PORCO -> "entity.pig.step";
            case VACA -> "entity.cow.step";
            case OVELHA -> "entity.sheep.step";
            case GALINHA -> "entity.chicken.step";
            case COELHO -> "entity.rabbit.jump";
            case PAPAGAIO -> "entity.parrot.step";
            case STEVE, ALDEAO -> null;
        };
        return path==null ? null : evento(path);
    }

    static SoundEvent evento(String caminho) {
        return BuiltInRegistries.SOUND_EVENT.getValue(Identifier.fromNamespaceAndPath("minecraft",caminho));
    }
}
