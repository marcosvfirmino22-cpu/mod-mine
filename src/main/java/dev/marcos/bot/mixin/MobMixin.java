package dev.marcos.bot.mixin;

import dev.marcos.bot.Bot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class MobMixin {
    // Uma colisão pode atribuir o alvo diretamente. Preserve o alvo atual do golem.
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void botmod$ignorarAjudante(LivingEntity alvo, CallbackInfo info) {
        if ((Object) this instanceof IronGolem && Bot.ehAjudante(alvo)) info.cancel();
    }
}
