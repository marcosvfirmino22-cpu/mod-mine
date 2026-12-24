package dev.marcos.bot.mixin;

import dev.marcos.bot.Aparencia;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class SomMixin {
    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void botmod$somDaAparencia(SoundEvent som, float volume, float tom, CallbackInfo info) {
        Entity entidade = (Entity)(Object)this;
        var aparencia = Aparencia.ler(entidade);
        if (aparencia == null) return;
        var substituto = Aparencia.somDoInvocador(aparencia, som);
        if (substituto == som) return;
        if (substituto != null) entidade.playSound(substituto, volume, tom);
        info.cancel();
    }

    @Inject(method = "playStepSound(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
            at = @At("HEAD"), cancellable = true)
    private void botmod$passoDaAparencia(BlockPos pos, BlockState estado, CallbackInfo info) {
        Entity entidade = (Entity)(Object)this;
        var aparencia = Aparencia.ler(entidade);
        if (aparencia == null) return;
        var som = Aparencia.somDePasso(aparencia);
        if (som == null) return;
        entidade.playSound(som, 0.15F, 1.0F);
        info.cancel();
    }
}
