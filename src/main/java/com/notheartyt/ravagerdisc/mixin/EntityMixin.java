package com.notheartyt.ravagerdisc.mixin;

import com.notheartyt.ravagerdisc.Temporary;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "shouldBeSaved", at = @At("HEAD"), cancellable = true)
    private void rd$skipTemporary(CallbackInfoReturnable<Boolean> cir) {
        if (Temporary.contains((Entity) (Object) this)) cir.setReturnValue(false);
    }
}
