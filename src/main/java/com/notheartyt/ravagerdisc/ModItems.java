package com.notheartyt.ravagerdisc;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.DispenserBlock;

public final class ModItems {
    public static Item RAVAGER_DISC;

    private ModItems() {}

    public static void register() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(RavagerDiscMod.MOD_ID, "ravager_disc"));

        ItemAttributeModifiers attributes = ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 3.0, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.0, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();

        ItemLore lore = new ItemLore(List.of(
                line("Command-only disc. No upgrades.", ChatFormatting.GRAY),
                Component.empty(),
                pair("1st hit: ", ChatFormatting.RED, Config.RAVAGER_AMOUNT + " Ravagers surround the player"),
                pair("2nd hit: ", ChatFormatting.RED, "the Ravagers hunt that player"),
                pair("Every hit: ", ChatFormatting.YELLOW, "Knockback III"),
                Component.empty(),
                line("When thrown:", ChatFormatting.GRAY),
                line(" 4 Damage", ChatFormatting.DARK_GREEN),
                line(" 12 Range", ChatFormatting.DARK_GREEN),
                line(" 6 Ricochets", ChatFormatting.DARK_GREEN)));

        Item.Properties properties = new Item.Properties()
                .setId(key)
                .stacksTo(1)
                .fireResistant()
                .enchantable(15)
                .attributes(attributes)
                .component(DataComponents.LORE, lore)
                .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                .component(DataComponents.TOOLTIP_DISPLAY,
                        TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true));

        RAVAGER_DISC = Registry.register(BuiltInRegistries.ITEM, key, new RavagerDiscItem(properties));
        DispenserBlock.registerBehavior(RAVAGER_DISC, (source, stack) -> {
            DiscManager.dispense(source, stack);
            return stack;
        });
    }

    private static MutableComponent line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(style -> style.withColor(color).withItalic(false));
    }

    private static Component pair(String head, ChatFormatting color, String tail) {
        return line(head, color).append(line(tail, ChatFormatting.WHITE));
    }
}
