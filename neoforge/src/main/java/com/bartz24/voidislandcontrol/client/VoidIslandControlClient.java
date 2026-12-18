package com.bartz24.voidislandcontrol.client;

import com.bartz24.voidislandcontrol.References;
import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.network.VicStatusPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = References.MODID, dist = Dist.CLIENT)
public final class VoidIslandControlClient {
    private static final SystemToast.SystemToastId ISLAND_TOAST = new SystemToast.SystemToastId(5000L);
    private static VicStatusPayload status;

    public VoidIslandControlClient(ModContainer container, IEventBus modBus) {
        container.registerExtensionPoint(IConfigScreenFactory.class, VicConfigScreen::create);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, e -> VicConfigScreen.onScreenInit(e.getScreen()));
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, e -> DefaultWorldType.onScreenInit(e.getScreen()));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tickToast());
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> status = null);
        modBus.addListener(RegisterClientPayloadHandlersEvent.class, e ->
                e.register(VicStatusPayload.TYPE, (payload, ctx) -> status = payload));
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
