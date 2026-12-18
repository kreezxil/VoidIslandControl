package com.bartz24.voidislandcontrol.platform;

import com.bartz24.voidislandcontrol.config.SpecBuilder;
import com.bartz24.voidislandcontrol.network.VicStatusPayload;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;

/** Loader-specific services. Each loader module provides one implementation via {@link java.util.ServiceLoader}. */
public interface VicPlatform {
    /** The game's config directory ({@code config/}). */
    Path getConfigDir();

    boolean isModLoaded(String modId);

    /** Sends the status payload to one player (only if that client has the mod). */
    void sendToPlayer(ServerPlayer player, VicStatusPayload payload);

    /** Creates the config spec builder for this loader. Called once, when {@code VicConfig} initializes. */
    SpecBuilder createSpecBuilder();

    /** Human readable loader name, for logs. */
    String loaderName();
}
