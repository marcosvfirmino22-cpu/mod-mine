package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityTypes;

public class ProtecaoGolemTest {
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
