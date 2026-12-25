package com.notheartyt.ravagerdisc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.Vec3;

public final class DiscManager {
    private static final List<ThrownDisc> ACTIVE = new ArrayList<>();

    private DiscManager() {}

    public static void throwFromPlayer(ServerPlayer player, ItemStack stack, int slot, boolean creative) {
        Vec3 start = player.getEyePosition().add(0, -0.25, 0);
        ThrownDisc disc = new ThrownDisc(player.level(), player, null, start, stack, slot, creative);
        disc.launch(player.getLookAngle());
        ACTIVE.add(disc);
        Sounds.play(player.level(), start, "item.trident.throw", SoundSource.PLAYERS, 1f, 1f);
    }

    public static void dispense(BlockSource source, ItemStack stack) {
        Direction facing = source.state().getValue(DispenserBlock.FACING);
        BlockPos pos = source.pos();
        Vec3 direction = facing.getUnitVec3();
        Vec3 start = Vec3.atCenterOf(pos).add(direction.scale(0.75));
        ThrownDisc disc = new ThrownDisc(source.level(), null, pos, start, stack.copyWithCount(1), -1, false);
        disc.launch(direction);
        ACTIVE.add(disc);
        stack.shrink(1);
        Sounds.play(source.level(), start, "item.trident.throw", SoundSource.BLOCKS, 1f, 1f);
    }

    public static void tick() {
        for (ThrownDisc disc : List.copyOf(ACTIVE)) disc.tick();
        ACTIVE.removeIf(ThrownDisc::isRemoved);
    }

    public static void dropOwned(ServerPlayer player) {
        for (ThrownDisc disc : ACTIVE) {
            if (disc.ownedBy(player.getUUID())) disc.dropAndDiscard();
        }
        ACTIVE.removeIf(ThrownDisc::isRemoved);
    }

    public static void dropAll() {
        ACTIVE.forEach(ThrownDisc::dropAndDiscard);
        ACTIVE.clear();
    }
}
