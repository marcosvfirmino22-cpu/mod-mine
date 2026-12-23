package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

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
        var fim = teste.absolutePos(new BlockPos(7, 1, 4));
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

    @GameTest
    public void alcanceEObstaculos(GameTestHelper teste) {
        piso(teste);
        var mob = teste.spawn(EntityTypes.EVOKER, 1, 1, 4);
        Bot.prepararCorpo(mob);
        var tronco = new BlockPos(6, 2, 4);
        teste.setBlock(tronco, Blocks.OAK_LOG);
        var pos = teste.absolutePos(tronco);
        var mundo = teste.getLevel();
        // Mede até a face próxima, deixando a mira na altura dos olhos.
        double y = pos.getY() + 0.5 - mob.getEyeHeight();
        mob.snapTo(pos.getX() - 4.6, y, pos.getZ() + 0.5, 0, 0);
        teste.assertTrue(CortarMadeira.pontoDeCorte(mundo, mob, pos) == null, "Cortaria a 4,6 blocos");
        mob.snapTo(pos.getX() - 4.4, y, pos.getZ() + 0.5, 0, 0);
        teste.assertTrue(CortarMadeira.pontoDeCorte(mundo, mob, pos) != null, "Face visível a 4,4 blocos fora do alcance");
        teste.setBlock(4, 2, 4, Blocks.STONE);
        teste.assertTrue(CortarMadeira.pontoDeCorte(mundo, mob, pos) == null, "Atravessou uma parede");
        teste.succeed();
    }

    @GameTest
    public void enxergarBaseDePerto(GameTestHelper teste) {
        piso(teste);
        var mob = teste.spawn(EntityTypes.EVOKER, 3, 1, 4);
        Bot.prepararCorpo(mob);
        teste.setBlock(4, 1, 4, Blocks.OAK_LOG);
        teste.setBlock(4, 2, 4, Blocks.OAK_LOG);
        var base = teste.absolutePos(new BlockPos(4, 1, 4));
        mob.snapTo(base.getX() - 0.31, base.getY(), base.getZ() + 0.5, 0, 0);
        teste.assertTrue(CortarMadeira.pontoDeCorte(teste.getLevel(), mob, base) != null,
            "O tronco de cima escondeu a face visível do tronco de baixo");
        teste.succeed();
    }

    @GameTest
    public void seguirSemTeletransporte(GameTestHelper teste) {
        piso(teste);
        var mob = teste.spawn(EntityTypes.EVOKER, 1, 1, 4);
        Bot.prepararCorpo(mob);
        var bot = new Bot(mob);
        var dono = teste.makeMockPlayer(GameType.SURVIVAL);
        dono.snapTo(mob.getX() + 26, mob.getY(), mob.getZ(), 0, 0);
        dono.setOnGround(true);
        var inicio = mob.position();
        bot.tick(dono, item -> {}, texto -> {});
        teste.assertTrue(inicio.distanceTo(mob.position()) < 0.01, "O bot se teleportou ao seguir");
        bot.setSeguindo(false);
        teste.assertTrue(mob.getNavigation().isDone(), "Parar não interrompeu a caminhada");
        teste.succeed();
    }

    @GameTest(maxTicks = 100)
    public void ritmoComMachadoDeFerro(GameTestHelper teste) {
        medirCortes(teste, new ItemStack(Items.IRON_AXE), 10);
    }

    @GameTest(maxTicks = 250)
    public void ritmoSemMachado(GameTestHelper teste) {
        medirCortes(teste, ItemStack.EMPTY, 60);
    }

    private static void medirCortes(GameTestHelper teste, ItemStack ferramenta, long duracao) {
        piso(teste);
        for (int y = 1; y <= 3; y++) teste.setBlock(4, y, 4, Blocks.OAK_LOG);
        teste.setBlock(4, 4, 4, Blocks.OAK_LEAVES);
        var mob = teste.spawn(EntityTypes.EVOKER, 2, 1, 4);
        Bot.prepararCorpo(mob);
        var bot = new Bot(mob);
        if (!ferramenta.isEmpty()) bot.receberMachado(ferramenta);
        var tarefa = new CortarMadeira(bot.bolsa, 3, Madeira.QUALQUER);
        List<Long> tempos = new ArrayList<>();
        teste.onEachTick(() -> {
            if (teste.getTick() < 5) return;
            var estado = tarefa.tick();
            if (teste.getTick() % 50 == 0) System.out.println("RITMO " + teste.getTick() + " " + estado + " " + tarefa.descricao() + " chão " + mob.onGround());
            if (tarefa.juntados() > tempos.size()) tempos.add(teste.getTick() - 4);
            if (tempos.size() == 3) {
                System.out.println("RITMO cortes com " + ferramenta + " (ticks): " + tempos);
                var esperado = List.of(duracao, 2 * duracao + 6, 3 * duracao + 12);
                teste.assertTrue(tempos.equals(esperado), "Intervalos de corte incorretos: " + tempos);
                teste.succeed();
            }
        });
    }
}
