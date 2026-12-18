package com.bartz24.voidislandcontrol;

import com.bartz24.voidislandcontrol.command.AdminCommands;
import com.bartz24.voidislandcontrol.command.ConfigCommand;
import com.bartz24.voidislandcontrol.command.IslandCommands;
import com.bartz24.voidislandcontrol.command.StartingInvCommand;
import com.bartz24.voidislandcontrol.config.ConfigMigration;
import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.logic.Protection;
import com.bartz24.voidislandcontrol.logic.SpawnHandler;
import com.bartz24.voidislandcontrol.logic.VicServerLog;
import com.bartz24.voidislandcontrol.neoforge.NeoForgePlatform;
import com.bartz24.voidislandcontrol.network.VicStatusPayload;
import com.bartz24.voidislandcontrol.world.ConfigBiomeSource;
import com.bartz24.voidislandcontrol.world.VoidChunkGenerator;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(References.MODID)
public final class VoidIslandControl {
    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, References.MODID);
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, References.MODID);

    static {
        GENERATORS.register("void", () -> VoidChunkGenerator.CODEC);
        BIOME_SOURCES.register("config_biome", () -> ConfigBiomeSource.CODEC);
    }

    public VoidIslandControl(ModContainer container, IEventBus modBus) {
        ConfigMigration.migrate(FMLPaths.CONFIGDIR.get());
        VicConfig.entries(); // builds the config spec through NeoForgePlatform
        container.registerConfig(ModConfig.Type.LOCAL, NeoForgePlatform.backend.spec(), VicConfig.FILE_NAME);
        modBus.addListener(ModConfigEvent.Loading.class, e -> onConfig(e.getConfig()));
        modBus.addListener(ModConfigEvent.Reloading.class, e -> onConfig(e.getConfig()));
        modBus.addListener(RegisterPayloadHandlersEvent.class, e ->
                e.registrar("1").optional().playToClient(VicStatusPayload.TYPE, VicStatusPayload.CODEC));
        GENERATORS.register(modBus);
        BIOME_SOURCES.register(modBus);

        var bus = NeoForge.EVENT_BUS;
        bus.addListener(RegisterCommandsEvent.class, e -> {
            IslandCommands.register(e.getDispatcher());
            AdminCommands.register(e.getDispatcher());
            StartingInvCommand.register(e.getDispatcher());
            ConfigCommand.register(e.getDispatcher());
        });
        bus.addListener(ServerStartedEvent.class, e -> {
            SpawnHandler.onServerStarted(e.getServer());
            VicServerLog.onStarted(e.getServer());
        });
        bus.addListener(ServerStoppedEvent.class, e -> SpawnHandler.onServerStopped());
        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                SpawnHandler.onJoin(p);
                VicStatusPayload.send(p);
            }
        });
        bus.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                SpawnHandler.onRespawn(p, e.isEndConquered());
                VicStatusPayload.send(p);
            }
        });
        bus.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) VicStatusPayload.send(p);
        });
        bus.addListener(PlayerTickEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) SpawnHandler.tick(p);
        });

        // Protection (replaces the 1.20.1 mixins).
        bus.addListener(BreakBlockEvent.class, e -> {
            if (e.getPlayer() instanceof ServerPlayer p && Protection.denyBreak(p, e.getPos())) e.setCanceled(true);
        });
        bus.addListener(BlockEvent.EntityPlaceEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && Protection.denyPlace(p, e.getPos())) e.setCanceled(true);
        });
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            if (Protection.denyUse(p, e.getPos(), e.getItemStack())) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
            } else if (e.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && Protection.gardenOfGlass(p, e.getPos())) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
            }
        });
        bus.addListener(PlayerInteractEvent.RightClickItem.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && Protection.denyItemUse(p)) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
            }
        });
        bus.addListener(PlayerInteractEvent.EntityInteract.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && Protection.denyEntityInteract(p)) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
            }
        });
        bus.addListener(AttackEntityEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && Protection.denyAttack(p, e.getTarget())) e.setCanceled(true);
        });
        bus.addListener(ItemEntityPickupEvent.Pre.class, e -> {
            if (e.getPlayer() instanceof ServerPlayer p && Protection.denyPickup(p, e.getItemEntity())) {
                e.setCanPickup(TriState.FALSE);
            }
        });
    }

    private static void onConfig(ModConfig config) {
        if (config.getSpec() != NeoForgePlatform.backend.spec()) return;
        VicConfig.bake();
        SpawnHandler.ensureIslands();
    }
}
