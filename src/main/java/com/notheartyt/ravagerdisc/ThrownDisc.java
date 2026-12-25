package com.notheartyt.ravagerdisc;

import com.mojang.math.Transformation;
import com.notheartyt.ravagerdisc.mixin.DisplayAccessor;
import com.notheartyt.ravagerdisc.mixin.ItemDisplayAccessor;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class ThrownDisc {
    private enum Phase { FLYING, RETURNING, HOVERING }

    private static final double RADIUS = 0.35;

    private final ServerLevel level;
    private final ServerPlayer owner;
    private final BlockPos dispenser;
    private final ItemStack stack;
    private final int homeSlot;
    private final boolean creative;
    private final Display.ItemDisplay display;
    private final Set<Integer> outboundHits = new HashSet<>();
    private final Set<Integer> returnHits = new HashSet<>();
    private final Set<UUID> ravagerTriggered = new HashSet<>();

    private Phase phase = Phase.FLYING;
    private Vec3 pos;
    private Vec3 vel = Vec3.ZERO;
    private Vec3 normal = new Vec3(0, 1, 0);
    private double distanceLeft = Config.RANGE;
    private int ricochetsLeft = Config.MAX_RICOCHETS;
    private int age;
    private int hoverTicks;
    private int stuckTicks;
    private float spin;
    private float spinSign = 1f;
    private boolean braking;
    private boolean phasing;
    private boolean deflected;
    private boolean removed;

    public ThrownDisc(ServerLevel level, ServerPlayer owner, BlockPos dispenser, Vec3 start,
                      ItemStack stack, int homeSlot, boolean creative) {
        this.level = level;
        this.owner = owner;
        this.dispenser = dispenser;
        this.pos = start;
        this.stack = stack;
        this.homeSlot = homeSlot;
        this.creative = creative;

        display = new Display.ItemDisplay(EntityType.ITEM_DISPLAY, level);
        display.setPos(start);
        ((ItemDisplayAccessor) display).rd$setItemStack(stack.copy());
        ((ItemDisplayAccessor) display).rd$setItemTransform(ItemDisplayContext.FIXED);
        DisplayAccessor accessor = (DisplayAccessor) display;
        accessor.rd$setMoveDuration(1);
        accessor.rd$setInterpolationDuration(1);
        accessor.rd$setViewRange(1.5f);
        Temporary.add(display);
        level.addFreshEntity(display);
    }

    public void launch(Vec3 direction) {
        Vec3 forward = direction.normalize();
        vel = forward.scale(Config.THROW_SPEED);
        normal = upFor(forward);
        updateDisplay();
    }

    public boolean isRemoved() { return removed; }

    public boolean ownedBy(UUID id) { return owner != null && owner.getUUID().equals(id); }

    public void tick() {
        if (removed) return;
        age++;
        if (display.isRemoved() || (owner != null && !ownerValid())) {
            dropAndDiscard();
            return;
        }
        switch (phase) {
            case FLYING -> tickFlying();
            case RETURNING -> tickReturning();
            case HOVERING -> tickHovering();
        }
        if (removed) return;
        spin += (phase == Phase.HOVERING ? 19f : 38f) * spinSign;
        updateDisplay();
    }

    private boolean ownerValid() {
        return owner.isAlive() && !owner.isRemoved() && !owner.isSpectator() && owner.level() == level;
    }

    private static Vec3 upFor(Vec3 forward) {
        Vec3 side = forward.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0e-6) side = new Vec3(1, 0, 0);
        return side.cross(forward).normalize();
    }

    private static Vec3 reflect(Vec3 v, Vec3 n) {
        return v.subtract(n.scale(2 * v.dot(n)));
    }

    private void updateDisplay() {
        display.setPos(pos);
        Quaternionf rotation = new Quaternionf()
                .rotationTo(new Vector3f(0, 0, 1), new Vector3f((float) normal.x, (float) normal.y, (float) normal.z))
                .rotateZ((float) Math.toRadians(spin));
        DisplayAccessor accessor = (DisplayAccessor) display;
        accessor.rd$setInterpolationDelay(0);
        accessor.rd$setTransformation(new Transformation(
                new Vector3f(), rotation, new Vector3f(1.15f, 1.15f, 1.15f), new Quaternionf()));
    }

    private BlockHitResult clip(Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                CollisionContext.empty()));
    }

    private void tickFlying() {
        double speed = vel.length();
        if (speed < 1.0e-4) {
            startReturn(true);
            return;
        }
        Vec3 direction = vel.scale(1 / speed);
        if (!level.isLoaded(BlockPos.containing(pos.add(vel)))) {
            startReturn(true);
            return;
        }
        double step = Math.min(speed, distanceLeft);
        BlockHitResult hit = clip(pos, pos.add(direction.scale(step + RADIUS)));
        boolean contact = hit.getType() != HitResult.Type.MISS;
        if (contact) step = Math.max(0, hit.getLocation().distanceTo(pos) - RADIUS);

        Vec3 from = pos;
        pos = pos.add(direction.scale(step));
        pressButtons(from, pos);
        hitEntities(from, pos, true);
        // A shield may have changed the velocity during the hit check.
        distanceLeft -= step;

        if (contact) onBlockContact(hit);
        else if (distanceLeft <= 1.0e-4) startReturn(true);

        if (deflected && age >= 6 && owner != null && phase == Phase.FLYING
                && pos.distanceTo(home()) < 1.3 + owner.getBbWidth() * 0.5) {
            tryCatch();
        }
    }

    private void onBlockContact(BlockHitResult hit) {
        Vec3 face = hit.getDirection().getUnitVec3();
        if (ricochetsLeft <= 0) {
            vel = home().subtract(pos).normalize().scale(vel.length());
            if (vel.dot(face) < 0) vel = reflect(vel, face);
            hitSound();
            sparks(hit.getLocation());
            startReturn(false);
            return;
        }
        vel = reflect(vel, face);
        normal = reflect(normal, face).normalize();
        ricochetsLeft--;
        spinSign = -spinSign;
        deflected = true;
        distanceLeft = Math.min(distanceLeft + Config.RICOCHET_BONUS, Config.RANGE);
        sparks(hit.getLocation());
        hitSound();
    }

    private void hitSound() {
        Sounds.play(level, pos, "item.trident.hit_ground", source(), 1f, 1.4f + level.random.nextFloat() * 0.25f);
    }

    private SoundSource source() {
        return owner != null ? SoundSource.PLAYERS : SoundSource.NEUTRAL;
    }

    private void sparks(Vec3 at) {
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 6, 0.1, 0.1, 0.1, 0.25);
    }

    private void pressButtons(Vec3 from, Vec3 to) {
        double length = from.distanceTo(to);
        if (length < 1.0e-3) return;
        for (double d = 0; d <= length + 0.25; d += 0.25) {
            BlockPos at = BlockPos.containing(from.lerp(to, d / length));
            BlockState state = level.getBlockState(at);
            if (state.is(BlockTags.WOODEN_BUTTONS) && state.getBlock() instanceof ButtonBlock button
                    && !state.getValue(ButtonBlock.POWERED)) {
                button.press(state, level, at, null);
            }
        }
    }

    private boolean canHit(LivingEntity target) {
        if (!target.isAlive() || target.isSpectator() || !target.isPickable()) return false;
        if (owner == null) return true;
        if (target == owner || target == owner.getVehicle()) return false;
        if (RavagerManager.isSummonedBy(target, owner.getUUID())) return false;
        return !(target instanceof OwnableEntity pet && pet.getOwner() == owner);
    }

    private void hitEntities(Vec3 from, Vec3 to, boolean outbound) {
        Set<Integer> hits = outbound ? outboundHits : returnHits;
        AABB area = new AABB(from, to).inflate(1.58);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area, target -> {
            if (!canHit(target) || hits.contains(target.getId())) return false;
            AABB box = target.getBoundingBox().inflate(0.58);
            return box.contains(from) || box.clip(from, to).isPresent();
        });
        targets.sort(Comparator.comparingDouble(target -> target.distanceToSqr(from)));
        for (LivingEntity target : targets) {
            hits.add(target.getId());
            if (target.isBlocking() && vel.dot(target.getLookAngle()) < 0) {
                bounceOffShield(target);
                return;
            }
            hitEntity(target, outbound);
        }
    }

    private void bounceOffShield(LivingEntity target) {
        hitSound();
        Vec3 look = target.getLookAngle();
        Vec3 face = new Vec3(look.x, 0, look.z);
        if (face.lengthSqr() < 1.0e-6) face = vel.scale(-1);
        face = face.normalize();
        if (vel.dot(face) < 0) {
            vel = reflect(vel, face);
            normal = reflect(normal, face).normalize();
            spinSign = -spinSign;
            deflected = true;
        }
    }

    private int enchantment(ResourceKey<Enchantment> key) {
        return EnchantmentHelper.getItemEnchantmentLevel(
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key), stack);
    }

    private void hitEntity(LivingEntity target, boolean outbound) {
        float damage = Config.DAMAGE;
        int sharpness = enchantment(Enchantments.SHARPNESS);
        int smite = enchantment(Enchantments.SMITE);
        int bane = enchantment(Enchantments.BANE_OF_ARTHROPODS);
        if (sharpness > 0) damage += 0.5f + 0.5f * sharpness;
        if (smite > 0 && target.getType().is(EntityTypeTags.UNDEAD)) damage += 2.5f * smite;
        if (bane > 0 && target.getType().is(EntityTypeTags.ARTHROPOD)) damage += 2.5f * bane;

        float before = target.getHealth() + target.getAbsorptionAmount();
        target.hurtServer(level, level.damageSources().thrown(display, owner), damage);
        if (target.isAlive() && target.getHealth() + target.getAbsorptionAmount() >= before) return;

        if (owner != null && target != owner && target.isAlive() && target instanceof ServerPlayer victim) {
            RavagerManager.onDiscHit(owner, victim, ravagerTriggered.add(victim.getUUID()));
        }
        if (!outbound) return;

        int fire = enchantment(Enchantments.FIRE_ASPECT);
        if (fire > 0) target.setRemainingFireTicks(Math.max(target.getRemainingFireTicks(), fire * 80));
        if (bane > 0 && target.getType().is(EntityTypeTags.ARTHROPOD)) {
            int ticks = Math.round((1f + level.random.nextFloat() * 0.5f * bane) * 20f);
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 3));
        }
        Sounds.play(level, pos, "item.trident.hit", source(), 1f, 1f);
    }

    private void startReturn(boolean brake) {
        braking = brake;
        phasing = false;
        stuckTicks = 0;
        phase = Phase.RETURNING;
    }

    private Vec3 home() {
        if (owner != null) return owner.getEyePosition().add(0, -0.4, 0);
        BlockState state = level.getBlockState(dispenser);
        Vec3 center = Vec3.atCenterOf(dispenser);
        if (!state.hasProperty(net.minecraft.world.level.block.DispenserBlock.FACING)) return center;
        return center.add(state.getValue(net.minecraft.world.level.block.DispenserBlock.FACING)
                .getUnitVec3().scale(0.75));
    }

    private void tickReturning() {
        Vec3 home = home();
        double distance = pos.distanceTo(home);
        if (distance > 48) {
            pos = home.add(0, 1.5, 0);
            return;
        }
        if (braking) {
            vel = vel.scale(Config.RETURN_BRAKE);
            if (vel.length() < 0.06) braking = false;
        } else {
            double speed = Math.min(vel.length() + Config.RETURN_ACCELERATION, Config.RETURN_SPEED);
            vel = distance < 1.0e-4 ? Vec3.ZERO : home.subtract(pos).normalize().scale(Math.min(speed, distance));
            tilt(vel);
        }
        Vec3 from = pos;
        moveHome(vel);
        pressButtons(from, pos);
        hitEntities(from, pos, false);

        double after = pos.distanceTo(home);
        if (!braking && !phasing && distance - after < 0.05) {
            if (++stuckTicks > 30) phasing = true;
        } else if (distance - after > 0.2) {
            stuckTicks = 0;
        }
        double reach = (phasing ? 0.7 : 1.3) + (owner == null ? 0 : owner.getBbWidth() * 0.5);
        if (!braking && after < reach) {
            if (owner == null) arriveAtDispenser();
            else tryCatch();
        }
    }

    private void tilt(Vec3 direction) {
        if (direction.lengthSqr() < 1.0e-4) return;
        Vec3 up = upFor(direction.normalize());
        if (up.dot(normal) < 0) up = up.scale(-1);
        Vec3 blended = normal.scale(0.7).add(up.scale(0.3));
        if (blended.lengthSqr() > 1.0e-6) normal = blended.normalize();
    }

    private void moveHome(Vec3 move) {
        if (phasing || move.lengthSqr() < 1.0e-8) {
            pos = pos.add(move);
            return;
        }
        BlockHitResult hit = clip(pos, pos.add(move));
        if (hit.getType() == HitResult.Type.MISS) {
            pos = pos.add(move);
            return;
        }
        Vec3 face = hit.getDirection().getUnitVec3();
        Vec3 slide = move.subtract(face.scale(move.dot(face)));
        if (slide.lengthSqr() < 1.0e-4) slide = face.cross(new Vec3(0, 1, 0));
        if (slide.lengthSqr() < 1.0e-4) slide = new Vec3(1, 0, 0);
        slide = slide.normalize().scale(move.length());
        if (clip(pos, pos.add(slide)).getType() == HitResult.Type.MISS) pos = pos.add(slide);
    }

    private void tryCatch() {
        if (!creative) {
            ItemStack copy = stack.copy();
            boolean stored;
            if (homeSlot >= 0 && owner.getInventory().getItem(homeSlot).isEmpty()) {
                owner.getInventory().setItem(homeSlot, copy);
                stored = true;
            } else {
                stored = owner.getInventory().add(copy);
            }
            if (!stored) {
                if (phase != Phase.HOVERING) {
                    hoverTicks = 0;
                    phase = Phase.HOVERING;
                }
                return;
            }
        }
        Sounds.play(level, owner.position(), "item.trident.return", SoundSource.PLAYERS, 1f, 1f);
        discard();
    }

    private void tickHovering() {
        hoverTicks++;
        Vec3 target = owner.position().add(0, owner.getBbHeight() + 0.6 + Math.sin(hoverTicks * 0.15) * 0.08, 0);
        if (pos.distanceTo(target) > 48) {
            pos = target;
            return;
        }
        vel = target.subtract(pos).scale(0.35);
        pos = pos.add(vel);
        normal = normal.scale(0.8).add(0, 0.2, 0).normalize();
        if (hoverTicks % 10 == 0) tryCatch();
    }

    private void arriveAtDispenser() {
        BlockEntity entity = level.getBlockEntity(dispenser);
        if (entity instanceof DispenserBlockEntity box) {
            for (int slot = 0; slot < box.getContainerSize(); slot++) {
                if (box.getItem(slot).isEmpty()) {
                    box.setItem(slot, stack.copy());
                    Sounds.play(level, pos, "item.trident.return", SoundSource.BLOCKS, 0.6f, 1.1f);
                    discard();
                    return;
                }
            }
        }
        dropAndDiscard();
    }

    public void dropAndDiscard() {
        if (removed) return;
        if (!creative) {
            ItemEntity item = new ItemEntity(level, pos.x, pos.y, pos.z, stack.copy());
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
        }
        discard();
    }

    private void discard() {
        removed = true;
        display.discard();
    }
}
