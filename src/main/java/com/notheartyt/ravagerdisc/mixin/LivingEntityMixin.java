package com.notheartyt.ravagerdisc.mixin;

import com.notheartyt.ravagerdisc.Temporary;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
    private void rd$noSummonedLoot(ServerLevel level, DamageSource source, CallbackInfo ci) {
        if (Temporary.contains((LivingEntity) (Object) this)) ci.cancel();
    }
}
