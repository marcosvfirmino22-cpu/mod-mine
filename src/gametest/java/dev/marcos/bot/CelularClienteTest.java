package dev.marcos.bot;

import dev.marcos.bot.client.TelaCelular;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.InteractionHand;

/** Percorre o item e os botões reais, inclusive os pacotes entre cliente e servidor. */
public class CelularClienteTest implements FabricClientGameTest {
    private void tocar(ClientGameTestContext c,int x,int y) {
        c.waitTicks(4);
        c.runOnClient(mc->{
            if (!(mc.gui.screen() instanceof TelaCelular t)) throw new AssertionError("Celular fechado");
            if (!t.mouseClicked(new MouseButtonEvent((t.width-220)/2+x,(t.height-234)/2+y,new MouseButtonInfo(0,0)),false))
                throw new AssertionError("Botão ausente em "+x+", "+y);
        });
        c.waitTicks(3);
    }

    @Override public void runTest(ClientGameTestContext c) {
        try(var jogo=c.worldBuilder().create()) {
            c.waitFor(mc->mc.player!=null && mc.gui.screen()==null && mc.player.getMainHandItem().is(Celular.ITEM),400);
            c.runOnClient(mc->mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND));
            c.waitForScreen(TelaCelular.class);
            tocar(c,110,169);
            var server=jogo.getServer();
            server.waitFor(s->BotMod.atual(s.getPlayerList().getPlayers().getFirst())!=null);
            c.waitTicks(22);
            tocar(c,51,180);
            tocar(c,154,90);
            server.waitFor(s->BotMod.atual(s.getPlayerList().getPlayers().getFirst()).bolsa.raio==128);
            tocar(c,20,18);
            tocar(c,152,149);
            tocar(c,44,77);
            server.waitFor(s->BotMod.atual(s.getPlayerList().getPlayers().getFirst()).aparencia()==Aparencia.VACA);
            tocar(c,20,18);
            tocar(c,50,86);
            tocar(c,41,181);
            tocar(c,51,46);
            tocar(c,41,82);
            tocar(c,95,180);
            tocar(c,20,18);
            tocar(c,148,56);
            tocar(c,98,180);
            c.waitFor(mc->mc.player.containerMenu!=mc.player.inventoryMenu);
            System.out.println("CELULAR_OK • item, bot, raio, aparência, lista e inventário no cliente");
        }
    }
}
