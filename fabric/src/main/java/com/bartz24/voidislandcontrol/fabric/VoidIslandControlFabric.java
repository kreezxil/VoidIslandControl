package com.bartz24.voidislandcontrol.fabric;

import com.bartz24.voidislandcontrol.References;
import com.bartz24.voidislandcontrol.command.AdminCommands;
import com.bartz24.voidislandcontrol.command.ConfigCommand;
import com.bartz24.voidislandcontrol.command.IslandCommands;
import com.bartz24.voidislandcontrol.command.StartingInvCommand;
import com.bartz24.voidislandcontrol.config.ConfigMigration;
import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.logic.Protection;
import com.bartz24.voidislandcontrol.logic.SpawnHandler;
import com.bartz24.voidislandcontrol.logic.VicServerLog;
import com.bartz24.voidislandcontrol.network.VicStatusPayload;
import com.bartz24.voidislandcontrol.platform.Platforms;
import com.bartz24.voidislandcontrol.world.ConfigBiomeSource;
import com.bartz24.voidislandcontrol.world.VoidChunkGenerator;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

public final class VoidIslandControlFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        var configDir = Platforms.get().getConfigDir();
        ConfigMigration.migrate(configDir);
        // Touching VicConfig builds the spec through FabricPlatform; then read the file.
        VicConfig.entries();
        FabricPlatform.backend.load(configDir);
        VicConfig.bake();

        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Identifier.fromNamespaceAndPath(References.MODID, "void"),
                VoidChunkGenerator.CODEC);
        Registry.register(BuiltInRegistries.BIOME_SOURCE, Identifier.fromNamespaceAndPath(References.MODID, "config_biome"),
                ConfigBiomeSource.CODEC);

        PayloadTypeRegistry.clientboundPlay().register(VicStatusPayload.TYPE, VicStatusPayload.CODEC);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            IslandCommands.register(dispatcher);
            AdminCommands.register(dispatcher);
            StartingInvCommand.register(dispatcher);
            ConfigCommand.register(dispatcher);
        });

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SpawnHandler.onServerStarted(server);
            VicServerLog.onStarted(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SpawnHandler.onServerStopped());

        ServerPlayerEvents.JOIN.register(player -> {
            SpawnHandler.onJoin(player);
            VicStatusPayload.send(player);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            SpawnHandler.onRespawn(newPlayer, alive);
            VicStatusPayload.send(newPlayer);
        });
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) ->
                VicStatusPayload.send(player));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) SpawnHandler.tick(p);
        });

        // Protection (same rules as the NeoForge events).
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayer p && Protection.denyBreak(p, pos)) return false;
            return true;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            if (Protection.denyUse(p, hit.getBlockPos(), player.getItemInHand(hand))) return InteractionResult.FAIL;
            if (hand == InteractionHand.MAIN_HAND && Protection.gardenOfGlass(p, hit.getBlockPos())) return InteractionResult.SUCCESS;
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!level.isClientSide() && player instanceof ServerPlayer p && Protection.denyItemUse(p)) return InteractionResult.FAIL;
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!level.isClientSide() && player instanceof ServerPlayer p && Protection.denyEntityInteract(p)) return InteractionResult.FAIL;
            return InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!level.isClientSide() && player instanceof ServerPlayer p && Protection.denyAttack(p, entity)) return InteractionResult.FAIL;
            return InteractionResult.PASS;
        });
        // Block placement and item pickup protection are handled by mixins (ItemStackMixin, ItemEntityMixin).
    }
}
