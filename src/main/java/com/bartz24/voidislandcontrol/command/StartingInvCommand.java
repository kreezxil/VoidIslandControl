package com.bartz24.voidislandcontrol.command;

import com.bartz24.voidislandcontrol.config.VicConfig;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** /startingInv (op level 2): captures your inventory into islandSettings.startingItems. */
public final class StartingInvCommand {
    private StartingInvCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("startingInv")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(ctx -> capture(ctx.getSource().getPlayerOrException())));
    }

    private static int capture(ServerPlayer player) {
        RegistryOps<Tag> ops = player.level().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        List<String> items = new ArrayList<>();
        int size = player.getInventory().getContainerSize();
        int last = -1;
        for (int i = 0; i < size; i++) if (!player.getInventory().getItem(i).isEmpty()) last = i;
        for (int i = 0; i <= last; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            items.add(stack.isEmpty() ? "" : describe(stack, ops));
        }
        VicConfig.setStartingItems(items);
        player.sendSystemMessage(Component.literal("Starting inventory captured to config/" + VicConfig.FILE_NAME));
        return 1;
    }

    /** id[components]*count, readable by the item argument parser. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static String describe(ItemStack stack, RegistryOps<Tag> ops) {
        StringBuilder out = new StringBuilder(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        DataComponentPatch patch = stack.getComponentsPatch();
        if (!patch.isEmpty()) {
            List<String> parts = new ArrayList<>();
            DataComponentPatch.SplitResult split = patch.split();
            for (net.minecraft.core.component.TypedDataComponent<?> typed : split.added()) {
                DataComponentType type = typed.type();
                if (type.codec() == null) continue;
                String id = String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type));
                Optional<Tag> tag = type.codec().encodeStart(ops, typed.value()).result();
                tag.ifPresent(t -> parts.add(id + "=" + t));
            }
            for (DataComponentType<?> type : split.removed()) {
                parts.add("!" + BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type));
            }
            if (!parts.isEmpty()) out.append('[').append(String.join(",", parts)).append(']');
        }
        return out.append('*').append(stack.getCount()).toString();
    }
}
