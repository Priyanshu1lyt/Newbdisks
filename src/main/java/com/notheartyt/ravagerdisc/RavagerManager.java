package com.notheartyt.ravagerdisc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.phys.Vec3;

public final class RavagerManager {
    private static final class Session {
        private final UUID target;
        private final List<Mob> mobs = new ArrayList<>();
        private boolean attacking;

        private Session(UUID target) { this.target = target; }
    }

    private record Knockback(UUID player, Vec3 velocity) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final List<Knockback> KNOCKBACKS = new ArrayList<>();

    private RavagerManager() {}

    public static void onDiscHit(ServerPlayer thrower, ServerPlayer victim, boolean firstForThrow) {
        if (firstForThrow) {
            Session session = SESSIONS.get(thrower.getUUID());
            if (session == null) spawnCircle(thrower, victim);
            else if (!session.attacking) release(thrower.level().getServer(), session);
        }
        Vec3 away = victim.position().subtract(thrower.position()).multiply(1, 0, 1);
        if (away.lengthSqr() > 1.0e-4) away = away.normalize().scale(Config.KNOCKBACK_POWER);
        KNOCKBACKS.add(new Knockback(victim.getUUID(), new Vec3(away.x, Config.KNOCKBACK_LIFT, away.z)));
    }

    private static void spawnCircle(ServerPlayer thrower, ServerPlayer victim) {
        ServerLevel level = victim.level();
        Session session = new Session(victim.getUUID());
        SESSIONS.put(thrower.getUUID(), session);
        Vec3 center = victim.position();

        for (int i = 0; i < Config.RAVAGER_AMOUNT; i++) {
            double angle = Math.toRadians(i * 360.0 / Config.RAVAGER_AMOUNT);
            Vec3 at = center.add(Math.cos(angle) * Config.RAVAGER_RADIUS, 0, Math.sin(angle) * Config.RAVAGER_RADIUS);
            for (int n = 0; n < 10 && !solid(level, at.add(0, -1, 0)); n++) at = at.add(0, -1, 0);
            for (int n = 0; n < 10 && solid(level, at); n++) at = at.add(0, 1, 0);

            Mob mob = EntityType.RAVAGER.create(level, EntitySpawnReason.COMMAND);
            if (mob == null) continue;
            float yaw = (float) Math.toDegrees(Math.atan2(-(center.x - at.x), center.z - at.z));
            mob.snapTo(at.x, at.y, at.z, yaw, 0f);
            mob.setYHeadRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            if (mob instanceof Raider raider) raider.setCanJoinRaid(false);
            Temporary.add(mob);
            level.addFreshEntity(mob);
            session.mobs.add(mob);
        }

        Sounds.play(level, center, "entity.ravager.roar", SoundSource.HOSTILE, 3f, 1f);
        victim.sendSystemMessage(Component.literal("⚠ ").withStyle(ChatFormatting.DARK_RED)
                .append(Component.literal(Config.RAVAGER_AMOUNT + " Ravagers have surrounded you!")
                        .withStyle(ChatFormatting.RED)));
        thrower.sendSystemMessage(Component.literal("Ravagers locked on ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal(victim.getScoreboardName()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(". Hit again to release them!").withStyle(ChatFormatting.GREEN)));
    }

    private static boolean solid(ServerLevel level, Vec3 at) {
        return level.getBlockState(BlockPos.containing(at)).isSolid();
    }

    private static void release(MinecraftServer server, Session session) {
        session.attacking = true;
        ServerPlayer target = server.getPlayerList().getPlayer(session.target);
        for (Mob mob : session.mobs) {
            if (!mob.isAlive()) continue;
            mob.setNoAi(false);
            if (target != null) mob.setTarget(target);
        }
        if (target == null) return;
        Sounds.play(target.level(), target.position(), "entity.ravager.roar", SoundSource.HOSTILE, 3f, 0.7f);
        target.sendSystemMessage(Component.literal("☠ ").withStyle(ChatFormatting.DARK_RED)
                .append(Component.literal("The Ravagers are coming for you!").withStyle(ChatFormatting.RED)));
    }

    public static void tick(MinecraftServer server) {
        for (Knockback knockback : KNOCKBACKS) {
            ServerPlayer player = server.getPlayerList().getPlayer(knockback.player());
            if (player != null && player.isAlive()) {
                player.setDeltaMovement(knockback.velocity());
                player.hurtMarked = true;
            }
        }
        KNOCKBACKS.clear();

        SESSIONS.values().removeIf(session -> {
            session.mobs.removeIf(mob -> !mob.isAlive() || mob.isRemoved());
            if (session.mobs.isEmpty()) return true;
            if (!session.attacking) return false;
            ServerPlayer target = server.getPlayerList().getPlayer(session.target);
            if (target == null) {
                session.mobs.forEach(Entity::discard);
                return true;
            }
            for (Mob mob : session.mobs) {
                if (mob.level() == target.level() && mob.getTarget() != target) mob.setTarget(target);
            }
            return false;
        });
    }

    public static boolean isSummonedBy(Entity entity, UUID thrower) {
        Session session = SESSIONS.get(thrower);
        return session != null && session.mobs.contains(entity);
    }

    /** Summoned Ravagers can only hurt their target. */
    public static boolean allowDamage(LivingEntity victim, Entity attacker) {
        if (attacker == null || !Temporary.contains(attacker)) return true;
        for (Session session : SESSIONS.values()) {
            if (session.mobs.contains(attacker)) return session.target.equals(victim.getUUID());
        }
        return true;
    }

    public static void onTargetDeath(UUID player) {
        SESSIONS.values().removeIf(session -> {
            if (!session.target.equals(player)) return false;
            session.mobs.forEach(Entity::discard);
            return true;
        });
    }

    public static void onQuit(MinecraftServer server, UUID player) {
        SESSIONS.entrySet().removeIf(entry -> {
            if (!entry.getKey().equals(player) && !entry.getValue().target.equals(player)) return false;
            entry.getValue().mobs.forEach(Entity::discard);
            return true;
        });
    }

    public static void clearAll(MinecraftServer server) {
        SESSIONS.values().forEach(session -> session.mobs.forEach(Entity::discard));
        SESSIONS.clear();
        KNOCKBACKS.clear();
    }
}
