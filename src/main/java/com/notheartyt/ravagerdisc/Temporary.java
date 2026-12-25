package com.notheartyt.ravagerdisc;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Entity;

/** Entities created by this mod: never saved and never drop loot. */
public final class Temporary {
    private static final Set<Entity> ENTITIES = Collections.newSetFromMap(new WeakHashMap<>());

    private Temporary() {}

    public static synchronized void add(Entity entity) { ENTITIES.add(entity); }

    public static synchronized boolean contains(Entity entity) { return ENTITIES.contains(entity); }
}
