package dev.marcos.bot;

import dev.marcos.bot.client.TelaCelular;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.CharacterEvent;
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
            tocar(c,110,88);
            c.waitTicks(22);
            tocar(c,110,184);
            c.waitFor(mc->mc.player.containerMenu!=mc.player.inventoryMenu);
            c.runOnClient(mc->mc.player.closeContainer());
            c.waitFor(mc->mc.gui.screen()==null);
            c.runOnClient(mc->mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND));
            c.waitForScreen(TelaCelular.class);
            tocar(c,110,158);
            tocar(c,44,97);
            server.waitFor(s->BotMod.atual(s.getPlayerList().getPlayers().getFirst()).aparencia()==Aparencia.VACA);
            tocar(c,20,18);
            tocar(c,178,88);
            tocar(c,55,185);
            c.runOnClient(mc->{
                var tela=(TelaCelular)mc.gui.screen();
                "carvão".codePoints().forEach(letra->tela.charTyped(new CharacterEvent(letra,0)));
            });
            tocar(c,55,63);
            tocar(c,108,184);
            tocar(c,160,184);
            server.waitFor(s->{
                var pedido=BotMod.atual(s.getPlayerList().getPlayers().getFirst()).pedido;
                return pedido!=null && pedido.linhas.getFirst().recurso==Pedido.Recurso.CARVAO;
            });
            tocar(c,20,18);
            tocar(c,20,18);
            tocar(c,187,189);
            tocar(c,44,88);
            tocar(c,20,18);
            System.out.println("CELULAR_OK • item, bot, mochila, aparência, catálogo e tarefas no cliente");
        }
    }
}
