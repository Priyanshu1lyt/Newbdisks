package com.notheartyt.ravagerdisc;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class RavagerDiscItem extends Item {
    public RavagerDiscItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.ravagerdisc.ravager_disc")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (user instanceof ServerPlayer player && !player.isSpectator()) {
            ItemStack stack = player.getItemInHand(hand);
            boolean creative = player.isCreative();
            int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : 40;
            DiscManager.throwFromPlayer(player, stack.copyWithCount(1), slot, creative);
            if (!creative) stack.shrink(1);
            player.swing(hand, true);
        }
        return InteractionResult.SUCCESS;
    }
}
