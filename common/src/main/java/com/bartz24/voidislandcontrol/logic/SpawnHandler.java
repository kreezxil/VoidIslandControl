package com.bartz24.voidislandcontrol.logic;

import com.bartz24.voidislandcontrol.api.IslandManager;
import com.bartz24.voidislandcontrol.api.IslandPos;
import com.bartz24.voidislandcontrol.api.VicEvents;
import com.bartz24.voidislandcontrol.command.IslandCommands;
import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.data.VicSavedData;
import com.bartz24.voidislandcontrol.world.IslandPlacer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

public final class SpawnHandler {
    private SpawnHandler() {
    }

    /** Server started: load this world's data, register island types, place the spawn island once. */
    public static void onServerStarted(MinecraftServer server) {
        VicSavedData.load(server);
        ensureIslands();
        if (!Protection.isVicWorld(server)) return;
        VicSavedData data = VicSavedData.get();
        ServerLevel level = IslandManager.baseLevel(server);
        if (!data.spawnCreated) {
            IslandManager.initialIslandDistance = VicConfig.islandSettings.islandDistance;
            BlockPos spawn = IslandManager.spawnPos();
            createSpawnIsland(level, spawn);
            BlockPos land = spawn.offset(IslandManager.getSpawnOffset(IslandManager.spawnIsland()));
            server.setRespawnData(new LevelData.RespawnData(GlobalPos.of(level.dimension(), land), 0.0F, 0.0F));
            data.spawnCreated = true;
            VicSavedData.mark();
        }
        if (IslandManager.worldOneChunk) applyOneChunkBorder(level);
    }

    public static void onServerStopped() {
        VicSavedData.unload();
    }

    /** First join in this world: send to spawn, then auto-create or one-chunk, starting inventory (1.12.2 order). */
    public static void onJoin(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (!Protection.isVicWorld(server)) return;
        if (IslandManager.hasPlayerSpawned(player.getUUID())) return;
        IslandManager.spawnedPlayers.add(player.getUUID().toString());
        VicSavedData.mark();

        boolean auto = VicConfig.islandSettings.autoCreate
                || (server.isDedicatedServer() && VicConfig.islandSettings.autoCreateServersOnly);
        IslandManager.tpPlayerToPos(player, IslandManager.spawnPos(), IslandManager.spawnIsland());
        if (auto && !IslandManager.worldOneChunk) {
            IslandCommands.create(player, new String[]{"create", "bypass"});
        } else {
            if (VicConfig.islandSettings.oneChunk) enableOneChunk(IslandManager.baseLevel(server));
            IslandManager.tpPlayerToPosSpawn(player, IslandManager.spawnPos(), IslandManager.getPlayerIsland(player.getUUID()));
            IslandManager.setStartingInv(player);
            player.clearFire();
        }
        runWorldLoadCommands(player);
    }

    /** handleRespawn: players with no bed / anchor respawn on their island, or at the spawn island. */
    public static void onRespawn(ServerPlayer player, boolean endConquered) {
        if (!VicConfig.islandSettings.handleRespawn || endConquered) return;
        if (!Protection.isVicWorld(player.level().getServer())) return;
        // A bed, anchor or the island point VIC set is still valid: vanilla already used it.
        if (player.getRespawnConfig() != null) return;
        IslandPos island = IslandManager.getPlayerIsland(player.getUUID());
        BlockPos pos = island == null ? IslandManager.spawnPos() : IslandManager.worldPos(island);
        IslandManager.tpPlayerToPos(player, pos, island == null ? IslandManager.spawnIsland() : island);
    }

    public static void tick(ServerPlayer player) {
        IslandManager.tickTransient(player.getUUID());
        if (!Protection.isVic(player.level())) return;
        if (player.level().dimension() != VicConfig.baseLevel() || player.isCreative()) return;

        IslandManager.VisitState visit = IslandManager.getVisitLoc(player.getUUID());
        if (visit != null) {
            GameType want = IslandManager.visitGameType(player);
            if (player.gameMode.getGameModeForPlayer() != want) player.setGameMode(want);
            if (VicConfig.islandSettings.islandLockdown && !IslandManager.isOperator(player)) {
                int dist = VicConfig.islandSettings.islandDistance;
                int cx = visit.x * dist;
                int cz = visit.y * dist;
                if (far(player, cx, cz, VicConfig.islandSettings.islandLockdownRange)) {
                    if (player.tickCount % 60 == 0) {
                        player.sendSystemMessage(Component.literal("You can't be visiting that far away!"));
                    }
                    player.setGameMode(GameType.SURVIVAL);
                    IslandManager.removeVisitLoc(player.getUUID());
                    IslandManager.tpPlayerToPos(player, new BlockPos(cx, VicConfig.islandSettings.islandYLevel, cz),
                            IslandManager.getIslandAtPos(visit.x, visit.y));
                }
            }
        } else if (player.level().getServer().isDedicatedServer() && VicConfig.islandSettings.islandLockdown
                && !IslandManager.isOperator(player)) {
            IslandPos pos = IslandManager.getPlayerIsland(player.getUUID());
            int dist = VicConfig.islandSettings.islandDistance;
            int cx = pos == null ? 0 : pos.getX() * dist;
            int cz = pos == null ? 0 : pos.getY() * dist;
            if (far(player, cx, cz, VicConfig.islandSettings.islandLockdownRange)) {
                if (player.tickCount % 60 == 0) {
                    player.sendSystemMessage(Component.literal("You can't be away from your island or spawn that far away!"));
                }
                player.setGameMode(GameType.SURVIVAL);
                IslandManager.tpPlayerToPos(player, new BlockPos(cx, VicConfig.islandSettings.islandYLevel, cz),
                        pos == null ? IslandManager.spawnIsland() : pos);
            }
        }
    }

    /** Places the 0,0 spawn island: bedrock pad, a named type, or random (islandMainSpawnType). */
    public static void createSpawnIsland(ServerLevel level, BlockPos spawn) {
        ensureIslands();
        String main = VicConfig.islandSettings.islandMainSpawnType;
        if ("bedrock".equalsIgnoreCase(main) || IslandManager.islandGenerations.isEmpty()) {
            IslandPlacer.mainSpawn(level, spawn);
            return;
        }
        int type = "random".equalsIgnoreCase(main)
                ? level.getRandom().nextInt(IslandManager.islandGenerations.size())
                : IslandManager.getIndexOfIslandType(main);
        if (type >= 0 && type < IslandManager.islandGenerations.size()) {
            IslandManager.islandGenerations.get(type).generate(level, spawn);
            IslandPlacer.placeCommandBlock(level, spawn);
        } else {
            IslandPlacer.mainSpawn(level, spawn);
        }
    }

    public static void enableOneChunk(ServerLevel level) {
        IslandManager.worldOneChunk = true;
        applyOneChunkBorder(level);
        VicSavedData.mark();
        com.bartz24.voidislandcontrol.network.VicStatusPayload.sendAll(level.getServer());
    }

    private static void applyOneChunkBorder(ServerLevel level) {
        WorldBorder border = level.getWorldBorder();
        border.setCenter(0, 0);
        border.setSize(16);
        border.setWarningBlocks(1);
    }

    /** (Re)registers the island types from the current config. */
    public static void ensureIslands() {
        IslandPlacer.registerDefaults();
    }

    private static void runWorldLoadCommands(ServerPlayer player) {
        if (IslandManager.worldLoaded) return;
        IslandManager.worldLoaded = true;
        VicSavedData.mark();
        MinecraftServer server = player.level().getServer();
        var source = server.createCommandSourceStack().withSuppressedOutput();
        for (String cmd : VicConfig.commandSettings.worldLoadCommands) {
            if (cmd == null || cmd.isBlank()) continue;
            String c = cmd.replace("@p", player.getScoreboardName());
            server.getCommands().performPrefixedCommand(source, c);
        }
        VicEvents.SPAWN.listeners().forEach(l -> l.accept(player));
    }

    private static boolean far(ServerPlayer player, int x, int z, int range) {
        Vec3 p = player.position();
        return Math.abs(p.x - x) > range || Math.abs(p.z - z) > range;
    }
}
