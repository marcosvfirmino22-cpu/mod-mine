package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

public class ProtecaoGolemTest {
    @GameTest(maxTicks = 120)
    public void conviverComGolem(GameTestHelper teste) {
        // Mantém os dois próximos, com a IA normal do golem ativa por cinco segundos.
        for (int x = 1; x <= 6; x++) {
            for (int z = 1; z <= 6; z++) {
                teste.setBlock(x, 0, z, Blocks.STONE);
                if (x == 1 || x == 6 || z == 1 || z == 6) {
                    teste.setBlock(x, 1, z, Blocks.STONE);
                    teste.setBlock(x, 2, z, Blocks.STONE);
                }
            }
        }
        var golem = teste.spawn(EntityTypes.IRON_GOLEM, 3, 1, 3);
        var bot = teste.spawn(EntityTypes.EVOKER, 4, 1, 3);
        Bot.prepararCorpo(bot);
        float vida = bot.getHealth();
        teste.onEachTick(() -> {
            teste.assertTrue(golem.isAlive() && bot.isAlive(), "Uma das criaturas desapareceu");
            teste.assertTrue(golem.getTargetUnchecked() != bot, "O golem perseguiu o bot");
            teste.assertTrue(bot.getHealth() == vida, "O bot sofreu dano ao lado do golem");
            // Só encerra após a última leitura, pois succeed() já remove as criaturas.
            if (teste.getTick() >= 100) {
                teste.assertTrue(golem.tickCount >= 90 && !golem.isNoAi(), "A IA do golem não foi exercitada");
                teste.succeed();
            }
        });
    }

    @GameTest
    public void protegerApenasAjudante(GameTestHelper teste) {
        var golem = teste.spawn(EntityTypes.IRON_GOLEM, 1, 1, 1);
        var bot = teste.spawn(EntityTypes.EVOKER, 2, 1, 1);
        Bot.prepararCorpo(bot);
        var comum = teste.spawn(EntityTypes.EVOKER, 1, 1, 2);
        comum.setCustomName(Component.literal("Bot"));

        teste.assertTrue(!golem.canAttack(bot), "O golem aceitou o ajudante como inimigo");
        golem.setTarget(bot);
        teste.assertTrue(golem.getTargetUnchecked() == null, "O golem mirou no ajudante");

        float vida = bot.getHealth();
        teste.assertTrue(!golem.doHurtTarget(teste.getLevel(), bot), "O golpe não foi bloqueado");
        teste.assertTrue(bot.getHealth() == vida, "O ajudante perdeu vida");

        teste.assertTrue(golem.canAttack(comum), "O nome protegeu um invocador comum");
        golem.setTarget(comum);
        golem.setTarget(bot);
        teste.assertTrue(golem.getTargetUnchecked() == comum, "O golem perdeu o alvo válido");
        golem.setTarget(null);
        teste.assertTrue(golem.getTargetUnchecked() == null, "O golem não pôde abandonar o alvo");

        var zumbi = teste.spawn(EntityTypes.ZOMBIE, 2, 1, 2);
        zumbi.setTarget(bot);
        teste.assertTrue(zumbi.getTargetUnchecked() == bot, "A proteção afetou outro tipo de criatura");
        teste.succeed();
    }
}
