package dev.marcos.bot.client;

import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.PlayerSkin;

/** Usa o perfil padrão já fornecido pelo cliente, sem baixar ou redistribuir textura. */
public final class ModeloJogador extends ClientMannequin {
    private final WeakReference<Mob> corpo;
    public ModeloJogador(Mob m) {
        super(m.level(), Minecraft.getInstance().playerSkinRenderCache());
        corpo = new WeakReference<>(m);
    }
    @Override public PlayerSkin getSkin() { return DefaultPlayerSkin.getDefaultSkin(); }
    @Override public Component belowNameDisplay() { return null; }
    @Override public float getSwingAnimation(float parcial) {
        var m = corpo == null ? null : corpo.get();
        return m == null ? 0 : m.getSwingAnimation(parcial);
    }
    @Override public SwingDescription getCurrentSwing() {
        var m = corpo == null ? null : corpo.get();
        return m == null ? null : m.getCurrentSwing();
    }
}
