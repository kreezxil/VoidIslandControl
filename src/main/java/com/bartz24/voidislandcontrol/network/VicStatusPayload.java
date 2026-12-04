package com.bartz24.voidislandcontrol.network;

import com.bartz24.voidislandcontrol.References;
import com.bartz24.voidislandcontrol.api.IslandManager;
import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.logic.Protection;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server to client: is this a Void Island world, is it one-chunk, the island command and base dimension (for the toast). */
public record VicStatusPayload(boolean vic, boolean oneChunk, String commandName, String baseDimension) implements CustomPacketPayload {
    public static final Type<VicStatusPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(References.MODID, "status"));
    public static final StreamCodec<ByteBuf, VicStatusPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, VicStatusPayload::vic,
            ByteBufCodecs.BOOL, VicStatusPayload::oneChunk,
            ByteBufCodecs.STRING_UTF8, VicStatusPayload::commandName,
            ByteBufCodecs.STRING_UTF8, VicStatusPayload::baseDimension,
            VicStatusPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static VicStatusPayload current(MinecraftServer server) {
        return new VicStatusPayload(Protection.isVicWorld(server), IslandManager.worldOneChunk,
                VicConfig.commandSettings.commandName, VicConfig.baseLevel().identifier().toString());
    }

    /** Sent only to clients that have the mod (the channel is optional, vanilla clients can join). */
    public static void send(ServerPlayer player) {
        if (player.connection != null && player.connection.hasChannel(TYPE)) {
            PacketDistributor.sendToPlayer(player, current(player.level().getServer()));
        }
    }

    public static void sendAll(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) send(p);
    }
}
