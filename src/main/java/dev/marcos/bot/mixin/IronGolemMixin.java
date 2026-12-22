package dev.marcos.bot.mixin;

import dev.marcos.bot.Bot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(IronGolem.class)
abstract class IronGolemMixin {
    // Exclui o ajudante da busca para o golem poder escolher outro inimigo.
    @Inject(method = "canAttack(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void botmod$filtrarAlvo(LivingEntity alvo, CallbackInfoReturnable<Boolean> retorno) {
        if (Bot.ehAjudante(alvo)) retorno.setReturnValue(false);
    }

    // Protege também contra golpes diretos, antes da animação, do dano e do arremesso.
    @Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
    private void botmod$impedirGolpe(ServerLevel mundo, Entity alvo, CallbackInfoReturnable<Boolean> retorno) {
        if (Bot.ehAjudante(alvo)) retorno.setReturnValue(false);
    }
}
