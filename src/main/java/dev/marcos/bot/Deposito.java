package dev.marcos.bot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;

final class Deposito {
    static Container abrir(Mochila bolsa, BlockPos pos) {
        ServerLevel mundo = (ServerLevel) bolsa.corpo.level();
        if (!acessivel(bolsa, mundo, pos)) return null;
        var bloco = mundo.getBlockState(pos);
        if (bloco.getBlock() instanceof ChestBlock bau) {
            if (bloco.getValue(ChestBlock.TYPE) != ChestType.SINGLE &&
                    !acessivel(bolsa, mundo, pos.relative(ChestBlock.getConnectedDirection(bloco)))) return null;
            return ChestBlock.getContainer(bau, bloco, mundo, pos, false);
        }
        return mundo.getBlockEntity(pos) instanceof BarrelBlockEntity barril ? barril : null;
    }

    private static boolean acessivel(Mochila bolsa, ServerLevel mundo, BlockPos pos) {
        return bolsa.podeQuebrar(mundo, pos) && mundo.getBlockEntity(pos) instanceof BaseContainerBlockEntity caixa
            && (bolsa.dono == null || caixa.canOpen(bolsa.dono));
    }
}
