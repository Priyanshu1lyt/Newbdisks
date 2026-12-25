package com.notheartyt.ravagerdisc;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

public final class Sounds {
    private Sounds() {}

    public static void play(ServerLevel level, Vec3 at, String id, SoundSource source, float volume, float pitch) {
        SoundEvent sound = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id));
        level.playSound(null, at.x, at.y, at.z, sound, source, volume, pitch);
    }
}
