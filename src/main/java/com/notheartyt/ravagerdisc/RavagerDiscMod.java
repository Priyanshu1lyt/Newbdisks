package com.notheartyt.ravagerdisc;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public class RavagerDiscMod implements ModInitializer {
    public static final String MOD_ID = "ravagerdisc";

    @Override
    public void onInitialize() {
        ModItems.register();

        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> dispatcher.register(
                Commands.literal("ravagerdisc")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> give(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> give(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"))))));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            DiscManager.tick();
            RavagerManager.tick(server);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                RavagerManager.allowDamage(entity, source.getEntity()));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                DiscManager.dropOwned(player);
                RavagerManager.onTargetDeath(player.getUUID());
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            DiscManager.dropOwned(handler.player);
            RavagerManager.onQuit(server, handler.player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            DiscManager.dropAll();
            RavagerManager.clearAll(server);
        });
    }

    private static int give(CommandSourceStack source, ServerPlayer player) {
        ItemStack stack = new ItemStack(ModItems.RAVAGER_DISC);
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            player.drop(stack, false);
        }
        player.sendSystemMessage(Component.literal("You received the ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal("Ravager Disc").withStyle(ChatFormatting.DARK_RED))
                .append(Component.literal(".").withStyle(ChatFormatting.GREEN)));
        return 1;
    }
}
