package com.bartz24.voidislandcontrol.world;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Paints biome columns (full world height) the way /fillbiome does, then resends the changed chunks. */
public final class BiomePainter {
    private BiomePainter() {
    }

    public static Holder<Biome> biome(ServerLevel level, String id) {
        if (id == null || id.isBlank()) return null;
        Identifier rl = Identifier.tryParse(id.trim());
        if (rl == null) return null;
        return level.registryAccess().lookupOrThrow(Registries.BIOME).get(ResourceKey.create(Registries.BIOME, rl)).orElse(null);
    }

    /** Paints the square of block columns from (minX,minZ) to (maxX,maxZ) inclusive. */
    public static void paint(ServerLevel level, int minX, int minZ, int maxX, int maxZ, Holder<Biome> biome, Predicate<Holder<Biome>> filter) {
        if (biome == null) return;
        int qMinX = QuartPos.fromBlock(minX), qMaxX = QuartPos.fromBlock(maxX);
        int qMinZ = QuartPos.fromBlock(minZ), qMaxZ = QuartPos.fromBlock(maxZ);
        List<ChunkAccess> changed = new ArrayList<>();
        for (int cz = SectionPos.blockToSectionCoord(minZ); cz <= SectionPos.blockToSectionCoord(maxZ); cz++) {
            for (int cx = SectionPos.blockToSectionCoord(minX); cx <= SectionPos.blockToSectionCoord(maxX); cx++) {
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, true);
                if (chunk == null) continue;
                boolean[] any = {false};
                chunk.fillBiomesFromNoise((qx, qy, qz) -> {
                    Holder<Biome> current = chunk.getNoiseBiome(qx, qy, qz);
                    if (qx >= qMinX && qx <= qMaxX && qz >= qMinZ && qz <= qMaxZ && filter.test(current)) {
                        if (!current.equals(biome)) any[0] = true;
                        return biome;
                    }
                    return current;
                });
                if (any[0]) {
                    chunk.markUnsaved();
                    changed.add(chunk);
                }
            }
        }
        if (!changed.isEmpty()) level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
    }
}
