package dev.marcos.bot.mixin;

import dev.marcos.bot.Bot;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class CorpoMixin {
    // A mochila é salva no dono. Não duplique o equipamento no arquivo da região.
    @Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
    private void botmod$naoSalvarCorpo(CallbackInfoReturnable<Boolean> retorno) {
        if (Bot.ehAjudante((Entity) (Object) this)) retorno.setReturnValue(false);
    }
}
