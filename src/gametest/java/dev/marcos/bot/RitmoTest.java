package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public class RitmoTest {
    private static void piso(GameTestHelper teste) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) teste.setBlock(x, 0, z, Blocks.STONE);
        }
    }

    @GameTest(maxTicks = 60)
    public void caminharNoPlano(GameTestHelper teste) {
        piso(teste);
        var jogador = teste.makeMockPlayer(GameType.SURVIVAL);
        var mob = teste.spawn(EntityTypes.EVOKER, 1, 1, 4);
        Bot.prepararCorpo(mob);
        double base = jogador.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        System.out.println("RITMO base=" + base + " alcance=" + jogador.blockInteractionRange());
        teste.assertTrue(Math.abs(mob.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) - base) < 1.0e-6,
            "Atributo de velocidade diferente do jogador");
        var fim = teste.absolutePos(new net.minecraft.core.BlockPos(7, 1, 4));
        teste.runAfterDelay(3, () -> {
            mob.getNavigation().moveTo(fim.getX() + 0.5, fim.getY(), fim.getZ() + 0.5, Bot.PASSO);
        });
        teste.runAfterDelay(10, () -> {
            var inicio = mob.position();
            teste.runAfterDelay(10, () -> {
                double velocidade = inicio.distanceTo(mob.position()) * 2;
                System.out.println("RITMO blocos/s=" + velocidade + " velocidade=" + mob.getSpeed());
                teste.assertTrue(Math.abs(velocidade - 4.317) < 0.10, "Caminhada fora do padrão: " + velocidade);
                teste.succeed();
            });
        });
    }
}
