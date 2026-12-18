package com.bartz24.voidislandcontrol.world;

import com.bartz24.voidislandcontrol.config.VicConfig;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

import java.util.stream.Stream;

/**
 * Single-biome source whose biome comes from {@code worldGenSettings.worldBiome}. Unknown ids use {@code fallback}.
 * The biome is resolved once, the first time the world asks for it.
 */
public class ConfigBiomeSource extends BiomeSource implements NoiseBiomeResolver {
    public static final MapCodec<ConfigBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryOps.retrieveGetter(Registries.BIOME),
            Biome.CODEC.fieldOf("fallback").forGetter(s -> s.fallback)
    ).apply(i, i.stable(ConfigBiomeSource::new)));

    private final HolderGetter<Biome> biomes;
    private final Holder<Biome> fallback;
    private volatile Holder<Biome> resolved;

    public ConfigBiomeSource(HolderGetter<Biome> biomes, Holder<Biome> fallback) {
        this.biomes = biomes;
        this.fallback = fallback;
    }

    private Holder<Biome> biome() {
        Holder<Biome> b = resolved;
        if (b == null) {
            b = fallback;
            Identifier id = Identifier.tryParse(VicConfig.worldGenSettings.worldBiome == null ? "" : VicConfig.worldGenSettings.worldBiome.trim());
            if (id != null) {
                var found = biomes.get(ResourceKey.create(Registries.BIOME, id));
                if (found.isPresent()) b = found.get();
            }
            resolved = b;
        }
        return b;
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.of(biome());
    }

    @Override
    public NoiseBiomeResolver createResolver(Climate.Sampler sampler) {
        return this;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        return biome();
    }
}
