package com.notheartyt.ravagerdisc.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface DisplayAccessor {
    @Invoker("setTransformation") void rd$setTransformation(Transformation value);
    @Invoker("setTransformationInterpolationDuration") void rd$setInterpolationDuration(int ticks);
    @Invoker("setTransformationInterpolationDelay") void rd$setInterpolationDelay(int ticks);
    @Invoker("setPosRotInterpolationDuration") void rd$setMoveDuration(int ticks);
    @Invoker("setViewRange") void rd$setViewRange(float range);
}
