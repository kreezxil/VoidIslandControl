package com.bartz24.voidislandcontrol.neoforge;

import com.bartz24.voidislandcontrol.config.SpecBuilder;
import com.bartz24.voidislandcontrol.network.VicStatusPayload;
import com.bartz24.voidislandcontrol.platform.VicPlatform;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

import java.nio.file.Path;

public final class NeoForgePlatform implements VicPlatform {
    public static NeoForgeConfigBackend backend;

    @Override public Path getConfigDir() { return FMLPaths.CONFIGDIR.get(); }
    @Override public boolean isModLoaded(String modId) { return ModList.get().isLoaded(modId); }
    @Override public void sendToPlayer(ServerPlayer player, VicStatusPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(player, payload);
    }

    @Override public SpecBuilder createSpecBuilder() {
        backend = new NeoForgeConfigBackend();
        return backend;
    }

    @Override public String loaderName() { return "NeoForge"; }
}
