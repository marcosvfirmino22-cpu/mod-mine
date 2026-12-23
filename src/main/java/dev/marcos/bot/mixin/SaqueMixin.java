package dev.marcos.bot.mixin;

import dev.marcos.bot.Bot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class SaqueMixin {
    // Sem isto, cada morte do ajudante daria o totem e as esmeraldas de um Invocador.
    @Inject(method = "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;Z)V",
            at = @At("HEAD"), cancellable = true)
    private void botmod$semSaque(ServerLevel mundo, DamageSource causa, boolean porJogador, CallbackInfo info) {
        if (Bot.ehAjudante((Entity) (Object) this)) info.cancel();
    }

    @Inject(method = "dropExperience", at = @At("HEAD"), cancellable = true)
    private void botmod$semExperiencia(ServerLevel mundo, Entity causador, CallbackInfo info) {
        if (Bot.ehAjudante((Entity) (Object) this)) info.cancel();
    }
}
