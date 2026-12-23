package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** O ajudante usa o corpo de um Invocador, mas não pode virar uma fonte de totens. */
public class SaqueTest {
    @GameTest(maxTicks = 80)
    public void morteNaoSoltaTotem(GameTestHelper teste) {
        for (int x = 0; x < 6; x++) {
            for (int z = 0; z < 6; z++) teste.setBlock(x, 0, z, Blocks.STONE);
        }
        var corpo = teste.spawn(EntityTypes.EVOKER, 2, 1, 2);
        Bot.prepararCorpo(corpo);
        corpo.kill(teste.getLevel());
        teste.runAfterDelay(40, () -> {
            teste.assertItemEntityNotPresent(Items.TOTEM_OF_UNDYING, new BlockPos(2, 1, 2), 8);
            teste.succeed();
        });
    }
}
