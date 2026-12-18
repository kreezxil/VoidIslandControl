package com.bartz24.voidislandcontrol.fabric;

import com.bartz24.voidislandcontrol.config.SpecBuilder;
import com.bartz24.voidislandcontrol.network.VicStatusPayload;
import com.bartz24.voidislandcontrol.platform.VicPlatform;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;

public final class FabricPlatform implements VicPlatform {
    public static FabricConfigBackend backend;

    @Override public Path getConfigDir() { return FabricLoader.getInstance().getConfigDir(); }
    @Override public boolean isModLoaded(String modId) { return FabricLoader.getInstance().isModLoaded(modId); }

    @Override public void sendToPlayer(ServerPlayer player, VicStatusPayload payload) {
        if (ServerPlayNetworking.canSend(player, VicStatusPayload.TYPE)) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    @Override public SpecBuilder createSpecBuilder() {
        backend = new FabricConfigBackend();
        return backend;
    }

    @Override public String loaderName() { return "Fabric"; }
}
