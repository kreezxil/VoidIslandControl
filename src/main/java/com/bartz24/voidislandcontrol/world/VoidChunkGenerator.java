package com.bartz24.voidislandcontrol.world;

import com.bartz24.voidislandcontrol.config.VicConfig;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Empty chunks: no terrain, carvers, surface or original mobs. When {@code structures} is true the structure
 * and decoration steps still run, which is how a void nether / end keeps fortresses and end cities.
 * In the nether and end, {@code netherVoidStructures} / {@code endVoidStructures} decide at runtime.
 * The spawn island is placed by {@link IslandPlacer} once per world, not by this generator.
 */
public class VoidChunkGenerator extends ChunkGenerator {
    public static final MapCodec<VoidChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource),
                    Codec.BOOL.optionalFieldOf("structures", false).forGetter(VoidChunkGenerator::structures)
            ).apply(instance, instance.stable(VoidChunkGenerator::new)));

    private final boolean structures;

    public VoidChunkGenerator(BiomeSource biomeSource, boolean structures) {
        super(biomeSource);
        this.structures = structures;
    }

    public boolean structures() {
        return structures;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
    }

    @Override
    public int getGenDepth() {
        return 384;
    }

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState randomState,
                                                       StructureManager structureManager, BiomeManager biomeManager,
                                                       @Nullable WorldGenRegion carverBiomeRegion, Set<Holder<Biome>> possibleBiomes) {
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getSeaLevel() {
        return -63;
    }

    @Override
    public int getMinY() {
        return -64;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return level.getMinY();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        return new NoiseColumn(level.getMinY(), new BlockState[0]);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos, SamplerContext samplerContext) {
        info.add("Void Island Control");
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        if (placeStructures(level)) super.applyBiomeDecoration(level, chunk, structureManager);
    }

    private boolean placeStructures(WorldGenLevel level) {
        if (!structures) return false;
        var key = level.getLevel().dimension();
        if (Level.NETHER.equals(key)) return VicConfig.worldGenSettings.netherVoidStructures;
        if (Level.END.equals(key)) return VicConfig.worldGenSettings.endVoidStructures;
        return true;
    }
}
