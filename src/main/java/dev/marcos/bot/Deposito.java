package dev.marcos.bot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;

final class Deposito {
    static boolean ocupa(ServerLevel mundo, BlockPos pos, BlockPos canto) {
        if (Escavar.contem(canto, pos)) return true;
        if (!mundo.isLoaded(pos)) {
            // Na divisa, não assuma que uma metade ainda descarregada seja um baú simples.
            for (var lado : net.minecraft.core.Direction.Plane.HORIZONTAL)
                if (Escavar.contem(canto, pos.relative(lado))) return true;
            return false;
        }
        var estado = mundo.getBlockState(pos);
        return estado.getBlock() instanceof ChestBlock && estado.getValue(ChestBlock.TYPE) != ChestType.SINGLE
            && Escavar.contem(canto, pos.relative(ChestBlock.getConnectedDirection(estado)));
    }

    static boolean existe(ServerLevel mundo, BlockPos pos) {
        return mundo.getBlockState(pos).getBlock() instanceof ChestBlock
            || mundo.getBlockEntity(pos) instanceof BarrelBlockEntity;
    }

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
