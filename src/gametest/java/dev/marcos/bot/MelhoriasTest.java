package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public class MelhoriasTest {
    private static void piso(GameTestHelper t) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) t.setBlock(x, 0, z, Blocks.STONE);
        }
    }

    @GameTest(maxTicks = 100)
    public void voltarQuandoFicaMuitoParaTras(GameTestHelper t) {
        piso(t);
        // Plataforma bem acima: longe demais e sem caminho a pé.
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) t.setBlock(x, 40, z, Blocks.STONE);
        }
        var corpo = t.spawn(EntityTypes.EVOKER, 3, 1, 3);
        Bot.prepararCorpo(corpo);
        var bot = new Bot(corpo);
        bot.obrasAoSeguir(false);
        var dono = t.spawn(EntityTypes.ARMOR_STAND, 3, 41, 3);
        t.onEachTick(() -> {
            bot.tick(dono, item -> {}, texto -> {});
            if (corpo.distanceToSqr(dono) <= 25) {
                bot.setSeguindo(false);
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks = 6000)
    public void ignorarTroncoAltoDemais(GameTestHelper t) {
        piso(t);
        for (int y = 1; y <= 12; y++) t.setBlock(4, y, 4, Blocks.OAK_LOG);
        t.setBlock(4, 13, 4, Blocks.OAK_LEAVES);
        // Folhas encostadas também embaixo, para os troncos baixos contarem como árvore.
        t.setBlock(5, 3, 4, Blocks.OAK_LEAVES);
        var corpo = t.spawn(EntityTypes.EVOKER, 2, 1, 4);
        Bot.prepararCorpo(corpo);
        var bot = new Bot(corpo);
        bot.receberMachado(new ItemStack(Items.IRON_AXE));
        bot.bolsa.cavar = false; // sem abrir caminho, o tronco alto é ignorado
        bot.bolsa.raio = 32; // busca curta: o teste não precisa varrer longe
        var tarefa = new CortarMadeira(bot.bolsa, 64, Madeira.CARVALHO);
        t.onEachTick(() -> {
            var estado = tarefa.tick();
            t.assertTrue(estado != Trabalho.Estado.PAUSADO, "Ficou insistindo no tronco alto: "
                +tarefa.bloqueio()+" • "+corpo.position()+" • voo "+bot.vooAtivo()+" • coletados "+tarefa.juntados());
            if (estado == Trabalho.Estado.SEM_ARVORE) {
                t.assertTrue(tarefa.juntados() >= 4, "Cortou pouco: " + tarefa.juntados());
                t.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(4, 12, 4));
                tarefa.cancelar();
                bot.bolsa.regioes.liberar();
                t.succeed();
            }
        });
    }

    @GameTest
    public void salvarMochilaSemSairDoMundo(GameTestHelper t) {
        var p = (ServerPlayer) t.makeMockServerPlayer(GameType.SURVIVAL);
        BotMod.executar(p, "chamar");
        var bot = BotMod.atual(p);
        bot.bolsa.setItem(0, new ItemStack(Items.DIRT, 5));
        BotMod.salvar(p);
        t.assertTrue(BotMod.salvo(p).contains("item0"), "A mochila não foi salva");
        BotMod.executar(p, "remover");
        t.succeed();
    }

    @GameTest(maxTicks = 200)
    public void voltarQuandoPresoNaAgua(GameTestHelper t) {
        // Tanque sem margem segura ao alcance: paredes de vidro em volta da água.
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) t.setBlock(x, 0, z, Blocks.STONE);
        }
        for (int x = 0; x <= 2; x++) {
            for (int z = 0; z <= 2; z++) {
                for (int y = 1; y <= 4; y++) t.setBlock(x, y, z, x == 1 && z == 1 ? Blocks.WATER : Blocks.GLASS);
            }
        }
        var corpo = t.spawn(EntityTypes.EVOKER, 1, 1, 1);
        Bot.prepararCorpo(corpo);
        var bot = new Bot(corpo);
        var dono = t.spawn(EntityTypes.ARMOR_STAND, 6, 1, 6);
        t.onEachTick(() -> {
            bot.tick(dono, item -> {}, texto -> {});
            if (!corpo.isInWater() && corpo.distanceToSqr(dono) <= 25) {
                bot.setSeguindo(false);
                t.succeed();
            }
        });
    }
}
