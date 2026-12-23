package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

import java.util.ArrayList;
import java.util.List;

public class MadeiraTest {
    @GameTest(maxTicks = 600)
    public void cortarEEntregarSemTocarNaConstrucao(GameTestHelper teste) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) teste.setBlock(x, 0, z, Blocks.STONE);
        }
        // Pilar sem folhas (construção), mais perto do bot que a árvore.
        BlockPos construcao = new BlockPos(2, 1, 1);
        teste.setBlock(construcao, Blocks.OAK_LOG);
        for (int y = 1; y <= 3; y++) teste.setBlock(5, y, 5, Blocks.OAK_LOG);
        teste.setBlock(5, 4, 5, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));

        var dono = teste.spawn(EntityTypes.ARMOR_STAND, 1, 1, 6);
        var corpo = teste.spawn(EntityTypes.EVOKER, 1, 1, 1);
        Bot.prepararCorpo(corpo);
        Bot bot = new Bot(corpo);
        bot.receberMachado(new ItemStack(Items.IRON_AXE));
        bot.pegarMadeira(3);

        List<ItemStack> entregue = new ArrayList<>();
        teste.onEachTick(() -> {
            bot.tick(dono, item -> entregue.add(item.copy()), texto -> { });
            int total = entregue.stream().mapToInt(ItemStack::getCount).sum();
            if (total > 0) {
                teste.assertTrue(total == 3, "Quantidade errada de madeira: " + total);
                teste.assertBlockPresent(Blocks.OAK_LOG, construcao);
                teste.assertTrue(corpo.getMainHandItem().getDamageValue() == 3, "O machado não gastou");
                teste.succeed();
            }
        });
    }
}
