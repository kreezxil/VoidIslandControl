package com.bartz24.voidislandcontrol.data;

import com.bartz24.voidislandcontrol.References;
import com.bartz24.voidislandcontrol.api.IslandManager;
import com.bartz24.voidislandcontrol.api.IslandPos;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Per-world island data, stored by the server's saved-data storage at
 * {@code <world>/data/voidislandcontrol/vic_data.dat}. The NBT layout is the one the 1.20.1 port wrote to
 * {@code <world>/data/vic_data.dat}; that file is imported once if present.
 *
 * The live state stays in the {@link IslandManager} statics (the public addon API). {@link #load(MinecraftServer)}
 * fills them when a server starts and {@link IslandManager#resetWorldState()} clears them when it stops, so
 * switching worlds in single player never carries islands across.
 */
public class VicSavedData extends SavedData {
    private static final Logger LOG = LogUtils.getLogger();
    public static final Codec<VicSavedData> CODEC = CompoundTag.CODEC.xmap(VicSavedData::new, VicSavedData::write);
    public static final SavedDataType<VicSavedData> TYPE =
            new SavedDataType<>(Identifier.fromNamespaceAndPath(References.MODID, "vic_data"), VicSavedData::new, CODEC, null);

    private static VicSavedData current;

    /** true once the spawn island at 0,0 has been placed in this world. */
    public boolean spawnCreated;

    public VicSavedData() {
    }

    private VicSavedData(CompoundTag nbt) {
        apply(nbt);
    }

    public static void load(MinecraftServer server) {
        IslandManager.resetWorldState();
        VicSavedData data = server.getDataStorage().get(TYPE);
        if (data == null) {
            data = new VicSavedData();
            Path legacy = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("vic_data.dat");
            if (Files.isRegularFile(legacy)) {
                try {
                    CompoundTag nbt = NbtIo.read(legacy);
                    if (nbt != null) {
                        data.apply(nbt);
                        data.spawnCreated = true;
                        LOG.info("Imported Void Island Control data from {}", legacy);
                    }
                } catch (Exception e) {
                    LOG.error("Could not read legacy Void Island Control data {}", legacy, e);
                }
            }
            server.getDataStorage().set(TYPE, data);
        }
        current = data;
    }

    public static void unload() {
        current = null;
        IslandManager.resetWorldState();
    }

    public static VicSavedData get() {
        return current;
    }

    /** Marks the island data dirty so it is written with the next world save. */
    public static void mark() {
        if (current != null) current.setDirty();
    }

    private void apply(CompoundTag nbt) {
        IslandManager.currentIslands.clear();
        ListTag list = nbt.getListOrEmpty("Positions");
        for (int i = 0; i < list.size(); i++) {
            IslandPos pos = IslandPos.read(list.getCompoundOrEmpty(i));
            if (pos.getX() == 0 && pos.getY() == 0 && pos.getPlayerUUIDs().isEmpty()) continue;
            IslandManager.currentIslands.add(pos);
        }
        IslandManager.spawnedPlayers.clear();
        ListTag spawned = nbt.getListOrEmpty("SpawnedPlayers");
        for (int i = 0; i < spawned.size(); i++) {
            String name = spawned.getCompoundOrEmpty(i).getStringOr("name", "");
            if (!name.isBlank()) IslandManager.spawnedPlayers.add(name);
        }
        IslandManager.worldOneChunk = nbt.getBooleanOr("oneChunkWorld", false);
        IslandManager.initialIslandDistance = nbt.getIntOr("initialDist", IslandManager.initialIslandDistance);
        IslandManager.worldLoaded = nbt.getBooleanOr("worldLoaded", false);
        spawnCreated = nbt.getBooleanOr("spawnCreated", !IslandManager.currentIslands.isEmpty() || !IslandManager.spawnedPlayers.isEmpty());
    }

    private CompoundTag write() {
        CompoundTag nbt = new CompoundTag();
        ListTag list = new ListTag();
        for (IslandPos pos : IslandManager.currentIslands) {
            if (pos.getX() == 0 && pos.getY() == 0 && pos.getPlayerUUIDs().isEmpty()) continue;
            list.add(pos.write());
        }
        nbt.put("Positions", list);
        ListTag spawned = new ListTag();
        for (String name : IslandManager.spawnedPlayers) {
            CompoundTag tag = new CompoundTag();
            tag.putString("name", name);
            spawned.add(tag);
        }
        nbt.put("SpawnedPlayers", spawned);
        nbt.putBoolean("oneChunkWorld", IslandManager.worldOneChunk);
        nbt.putInt("initialDist", IslandManager.initialIslandDistance);
        nbt.putBoolean("worldLoaded", IslandManager.worldLoaded);
        nbt.putBoolean("spawnCreated", spawnCreated);
        return nbt;
    }
}
