package dev.marcos.bot;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

public class CenariosMadeiraTest {
    private static void preparar(GameTestHelper teste) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) teste.setBlock(x, 0, z, Blocks.STONE);
        }
        for (int y = 1; y <= 3; y++) teste.setBlock(4, y, 4, Blocks.OAK_LOG);
        teste.setBlock(4, 4, 4, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
    }

    private static Bot chamar(GameTestHelper teste) {
        var corpo = teste.spawn(EntityTypes.EVOKER, 2, 1, 3);
        Bot.prepararCorpo(corpo);
        return new Bot(corpo);
    }

    @GameTest(maxTicks = 320)
    public void colherSemMachadoPertoDeGolem(GameTestHelper teste) {
        preparar(teste);
        var golem = teste.spawn(EntityTypes.IRON_GOLEM, 3, 1, 2);
        var dono = teste.spawn(EntityTypes.ARMOR_STAND, 1, 1, 5);
        Bot bot = chamar(teste);
        float vida = bot.corpo().getHealth();
        List<ItemStack> entrega = new ArrayList<>();
        bot.pegarMadeira(2);
        teste.onEachTick(() -> {
            bot.tick(dono, item -> entrega.add(item.copy()), texto -> {});
            teste.assertTrue(golem.isAlive() && bot.vivo(), "Uma criatura desapareceu");
            teste.assertTrue(bot.corpo().getHealth() == vida, "O ajudante sofreu dano durante a coleta");
            teste.assertTrue(golem.getTargetUnchecked() != bot.corpo(), "O golem mirou no ajudante durante o corte");
            if (!entrega.isEmpty()) {
                teste.assertTrue(entrega.size() == 1 && entrega.getFirst().getItem() == Items.OAK_LOG
                    && entrega.getFirst().getCount() == 2, "Entrega incorreta sem machado");
                teste.assertTrue(!golem.isNoAi() && golem.tickCount > 90, "O golem não ficou ativo durante o corte");
                System.out.println("COLETA_GOLEM_OK: 2 troncos sem machado, vida preservada, tick " + teste.getTick());
                teste.succeed();
            }
        });
    }

    @GameTest(maxTicks = 180)
    public void interromperERecuperarItensUmaVez(GameTestHelper teste) {
        preparar(teste);
        var dono = teste.spawn(EntityTypes.ARMOR_STAND, 1, 1, 5);
        Bot bot = chamar(teste);
        bot.receberMachado(new ItemStack(Items.IRON_AXE));
        bot.pegarMadeira(3);
        List<ItemStack> itens = new ArrayList<>();
        teste.onEachTick(() -> {
            bot.tick(dono, item -> itens.add(item.copy()), texto -> {});
            if (bot.corpo().getMainHandItem().getDamageValue() == 1) {
                bot.setSeguindo(false);
                teste.assertTrue(itens.isEmpty(), "A entrega aconteceu antes da interrupção");
                bot.devolverTudo(itens::add);
                bot.devolverTudo(itens::add);
                teste.assertTrue(itens.size() == 2, "Perda ou duplicação na devolução");
                teste.assertTrue(itens.stream().anyMatch(i -> i.getItem() == Items.IRON_AXE
                    && i.getDamageValue() == 1 && i.getCount() == 1), "Machado não devolvido como esperado");
                teste.assertTrue(itens.stream().anyMatch(i -> i.getItem() == Items.OAK_LOG
                    && i.getCount() == 1), "Tronco não devolvido como esperado");
                System.out.println("DEVOLUCAO_OK: 1 tronco e 1 machado com 1 de desgaste");
                teste.succeed();
            }
        });
    }

    @GameTest(maxTicks = 160)
    public void preservarPilarDiagonalAoTronco(GameTestHelper teste) {
        preparar(teste);
        // O pilar é de outra espécie, toca a árvore só pela diagonal e não toca folhas.
        BlockPos pilar = new BlockPos(3, 1, 3);
        teste.setBlock(pilar, Blocks.BIRCH_LOG);
        var dono = teste.spawn(EntityTypes.ARMOR_STAND, 1, 1, 5);
        Bot bot = chamar(teste);
        bot.receberMachado(new ItemStack(Items.IRON_AXE));
        bot.pegarMadeira(1);
        List<ItemStack> entrega = new ArrayList<>();
        teste.onEachTick(() -> {
            bot.tick(dono, item -> entrega.add(item.copy()), texto -> {});
            if (!entrega.isEmpty()) {
                System.out.println("PILAR_DIAGONAL: material entregue = " + entrega.getFirst());
                teste.assertTrue(teste.getBlockState(pilar).is(Blocks.BIRCH_LOG),
                    "O bot cortou o pilar de bétula vizinho ao carvalho");
                teste.assertTrue(entrega.getFirst().getItem() == Items.OAK_LOG, "Não foi entregue carvalho");
                teste.succeed();
            }
        });
    }
}
