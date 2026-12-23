package dev.marcos.bot.client;

import com.google.gson.JsonParser;
import dev.marcos.bot.Celular;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

public final class Cliente implements ClientModInitializer {
    @Override public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Celular.Resposta.TIPO,(pacote,contexto)->{
            var mc=Minecraft.getInstance();
            if (mc.player==null) return;
            var dados=JsonParser.parseString(pacote.estado()).getAsJsonObject();
            if (mc.gui.screen() instanceof TelaCelular tela) tela.atualizar(dados);
            else if (pacote.abrir() && mc.gui.screen()==null) mc.gui.setScreen(new TelaCelular(dados));
        });
    }
}
