package dev.marcos.bot.mixin;

import java.util.Map;
import java.util.WeakHashMap;
import dev.marcos.bot.Aparencia;
import dev.marcos.bot.client.ModeloJogador;
import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntityRenderDispatcher.class)
abstract class VisualMixin {
    @Unique private final Map<Entity, LivingEntity> botmod$modelos = new WeakHashMap<>();

    // O modelo nunca entra no mundo. Somente o desenho recebe esta cópia.
    @ModifyVariable(method = "extractEntity", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Entity botmod$aparencia(Entity original) {
        var escolha = Aparencia.ler(original);
        if (escolha == null || !(original instanceof Mob m)) return original;
        LivingEntity v = botmod$modelos.get(m);
        if (v == null || v.getType() != (escolha.tipo == null ? EntityTypes.MANNEQUIN : escolha.tipo)) {
            v = escolha.tipo == null
                ? new ModeloJogador(m)
                : escolha.tipo.create(m.level(), EntitySpawnReason.COMMAND);
            if (v == null) return original;
            botmod$modelos.put(m,v);
            v.setId(m.getId());
            v.setCustomName(m.getCustomName());
            v.setCustomNameVisible(true);
            v.tickCount = -1;
        }
        v.copyPosition(m);
        v.xOld=m.xOld; v.yOld=m.yOld; v.zOld=m.zOld;
        v.xo=m.xo; v.yo=m.yo; v.zo=m.zo;
        v.yRotO=m.yRotO; v.xRotO=m.xRotO;
        v.yBodyRot=m.yBodyRot; v.yBodyRotO=m.yBodyRotO;
        v.yHeadRot=m.yHeadRot; v.yHeadRotO=m.yHeadRotO;
        v.setOnGround(m.onGround());
        v.hurtTime=m.hurtTime;
        v.deathTime=m.deathTime;
        v.setInvisible(m.isInvisible());
        if (v.tickCount != m.tickCount) {
            v.tickCount=m.tickCount;
            v.walkAnimation.update(m.walkAnimation.speed(),1,1);
            if (v instanceof ClientMannequin) {
                for (var slot : EquipmentSlot.values()) {
                    if (slot == EquipmentSlot.BODY || slot == EquipmentSlot.SADDLE) continue;
                    var item=m.getItemBySlot(slot);
                    if (!net.minecraft.world.item.ItemStack.matches(item,v.getItemBySlot(slot)))
                        v.setItemSlot(slot,item.copy());
                }
            }
        }
        return v;
    }
}
