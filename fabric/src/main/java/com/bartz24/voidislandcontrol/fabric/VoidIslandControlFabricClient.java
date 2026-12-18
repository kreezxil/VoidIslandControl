package com.bartz24.voidislandcontrol.fabric;

import com.bartz24.voidislandcontrol.client.DefaultWorldType;
import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.network.VicStatusPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

public final class VoidIslandControlFabricClient implements ClientModInitializer {
    private static final SystemToast.SystemToastId ISLAND_TOAST = new SystemToast.SystemToastId(5000L);
    private static VicStatusPayload status;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(VicStatusPayload.TYPE, (payload, context) -> status = payload);
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> DefaultWorldType.onScreenInit(screen));
        ClientTickEvents.END_CLIENT_TICK.register(client -> tickToast());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> status = null);
    }

    /** 1.12.2 island toast: "Create an island!" while within 100 blocks of 0,0 in the island dimension. */
    private static void tickToast() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gui == null) return;
        var toasts = mc.gui.toastManager();
        boolean show = status != null && status.vic() && !status.oneChunk() && !VicConfig.otherSettings.hideToasts
                && player.level().dimension().identifier().toString().equals(status.baseDimension())
                && Math.abs(player.getX()) < 100 && Math.abs(player.getZ()) < 100;
        if (show) {
            SystemToast.addOrUpdate(toasts, ISLAND_TOAST, Component.translatable("voidislandcontrol.toast.title"),
                    Component.translatable("voidislandcontrol.toast.message", "/" + status.commandName()));
        } else if (toasts.getToast(SystemToast.class, ISLAND_TOAST) != null) {
            SystemToast.forceHide(toasts, ISLAND_TOAST);
        }
    }
}
