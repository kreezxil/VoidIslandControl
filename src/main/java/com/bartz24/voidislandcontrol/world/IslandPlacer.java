package com.bartz24.voidislandcontrol.world;

import com.bartz24.voidislandcontrol.References;
import com.bartz24.voidislandcontrol.api.IslandGen;
import com.bartz24.voidislandcontrol.api.IslandManager;
import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.config.VicConfig.BottomBlockType;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StructureMode;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Default island shapes, ported from the 1.12.2 remaster (IslandRegistry): same blocks, same offsets
 * from the island spawn point ({@code islandYLevel} at the grid center; the ground sits 3 below it).
 */
public final class IslandPlacer {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int SET = Block.UPDATE_CLIENTS;

    private IslandPlacer() {
    }

    private static int half() {
        return (int) Math.floor(VicConfig.islandSettings.islandSize / 2F);
    }

    private static void bottom(ServerLevel level, BlockPos pos, BlockState secondary) {
        BottomBlockType type = VicConfig.islandSettings.bottomBlockType;
        if (type == BottomBlockType.BEDROCK) level.setBlock(pos.below(4), Blocks.BEDROCK.defaultBlockState(), SET);
        else if (type == BottomBlockType.SECONDARYBLOCK) level.setBlock(pos.below(4), secondary, SET);
    }

    public static void registerDefaults() {
        IslandManager.islandGenerations.clear();
        VicConfig.IslandSettings cfg = VicConfig.islandSettings;
        if (cfg.grassSettings.enableGrassIsland) {
            IslandManager.registerIsland(new IslandGen("grass", new BlockPos(0, 7, 0)) {
                @Override
                public void generate(ServerLevel level, BlockPos spawn) {
                    BlockState top = switch (cfg.grassSettings.grassBlockType) {
                        case DIRT -> Blocks.DIRT.defaultBlockState();
                        case COARSEDIRT -> Blocks.COARSE_DIRT.defaultBlockState();
                        default -> Blocks.GRASS_BLOCK.defaultBlockState();
                    };
                    int h = half();
                    for (int x = -h; x <= h; x++) {
                        for (int z = -h; z <= h; z++) {
                            BlockPos pos = spawn.offset(x, 0, z);
                            level.setBlock(pos.below(3), top, SET);
                            bottom(level, pos, Blocks.DIRT.defaultBlockState());
                        }
                    }
                    if (cfg.grassSettings.spawnTree) tree(level, spawn);
                    chest(level, spawn);
                    islandBiome(level, spawn);
                }
            });
        }
        if (cfg.sandSettings.enableSandIsland) {
            IslandManager.registerIsland(new IslandGen("sand", new BlockPos(0, 2, 0)) {
                @Override
                public void generate(ServerLevel level, BlockPos spawn) {
                    boolean red = cfg.sandSettings.sandBlockType == VicConfig.SandBlockType.RED;
                    BlockState sand = red ? Blocks.RED_SAND.defaultBlockState() : Blocks.SAND.defaultBlockState();
                    BlockState stone = red ? Blocks.RED_SANDSTONE.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
                    int h = half();
                    for (int x = -h; x <= h; x++) {
                        for (int z = -h; z <= h; z++) {
                            BlockPos pos = spawn.offset(x, 0, z);
                            level.setBlock(pos.below(3), sand, SET);
                            bottom(level, pos, stone);
                        }
                    }
                    if (cfg.sandSettings.spawnCactus) {
                        BlockPos pos = spawn.offset(-1, 0, 1);
                        level.setBlock(pos.below(2), Blocks.CACTUS.defaultBlockState(), SET);
                        level.setBlock(pos.below(1), Blocks.CACTUS.defaultBlockState(), SET);
                        level.setBlock(pos, Blocks.CACTUS.defaultBlockState(), SET);
                    }
                    chest(level, spawn);
                    islandBiome(level, spawn);
                }
            });
        }
        if (cfg.snowSettings.enableSnowIsland) {
            IslandManager.registerIsland(new IslandGen("snow", new BlockPos(0, 2, 0)) {
                @Override
                public void generate(ServerLevel level, BlockPos spawn) {
                    int h = half() + 1;
                    boolean igloo = cfg.snowSettings.spawnIgloo;
                    BlockState ice = Blocks.PACKED_ICE.defaultBlockState();
                    // 1.12.2: columns hotter than 1.0 were turned into plains so the snow does not melt.
                    BiomePainter.paint(level, spawn.getX() - h, spawn.getZ() - h, spawn.getX() + h, spawn.getZ() + h,
                            plains(level), b -> b.value().getBaseTemperature() > 1.0F);
                    for (int x = -h; x <= h; x++) {
                        for (int z = -h; z <= h; z++) {
                            BlockPos pos = spawn.offset(x, 0, z);
                            if (Math.abs(x) == h || Math.abs(z) == h) {
                                if (igloo) {
                                    level.setBlock(pos.below(3), ice, SET);
                                    level.setBlock(pos.below(2), ice, SET);
                                    level.setBlock(pos.below(1), ice, SET);
                                }
                            } else {
                                if (!(x == 0 && z == 0) && igloo) level.setBlock(pos, ice, SET);
                                level.setBlock(pos.below(3), Blocks.SNOW_BLOCK.defaultBlockState(), SET);
                                bottom(level, pos, ice);
                                if (((x == -1 && z == 1) || (x == 1 && z == 1)) && cfg.snowSettings.spawnPumpkins) {
                                    level.setBlock(pos.below(2), Blocks.PUMPKIN.defaultBlockState(), SET);
                                } else {
                                    level.setBlock(pos.below(2), Blocks.SNOW.defaultBlockState(), SET);
                                }
                            }
                        }
                    }
                    chest(level, spawn);
                    islandBiome(level, spawn);
                }
            });
        }
        if (cfg.woodSettings.enableWoodIsland) {
            IslandManager.registerIsland(new IslandGen("wood", new BlockPos(0, 2, 0)) {
                @Override
                public void generate(ServerLevel level, BlockPos spawn) {
                    BlockState wood = switch (cfg.woodSettings.woodBlockType) {
                        case OAK -> Blocks.OAK_PLANKS.defaultBlockState();
                        case SPRUCE -> Blocks.SPRUCE_PLANKS.defaultBlockState();
                        case BIRCH -> Blocks.BIRCH_PLANKS.defaultBlockState();
                        case JUNGLE -> Blocks.JUNGLE_PLANKS.defaultBlockState();
                        case ACACIA -> Blocks.ACACIA_PLANKS.defaultBlockState();
                        default -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
                    };
                    int h = half();
                    // 1.12.2: columns colder than 0.5 were turned into plains so the water does not freeze.
                    BiomePainter.paint(level, spawn.getX() - h, spawn.getZ() - h, spawn.getX() + h, spawn.getZ() + h,
                            plains(level), b -> b.value().getBaseTemperature() < 0.5F);
                    for (int x = -h; x <= h; x++) {
                        for (int z = -h; z <= h; z++) {
                            BlockPos pos = spawn.offset(x, 0, z);
                            if (x == 0 && z == 0 && cfg.woodSettings.spawnWater) {
                                level.setBlock(pos.below(3), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
                            } else {
                                level.setBlock(pos.below(3), wood, SET);
                            }
                            bottom(level, pos, wood);
                        }
                    }
                    if (cfg.woodSettings.spawnString) {
                        level.setBlock(spawn.offset(-1, -2, 1), Blocks.TRIPWIRE.defaultBlockState(), SET);
                    }
                    chest(level, spawn);
                    islandBiome(level, spawn);
                }
            });
        }
        if (GoGSupport.enabled()) {
            IslandManager.registerIsland(new IslandGen("gog", new BlockPos(0, 2, 0)) {
                @Override
                public void generate(ServerLevel level, BlockPos spawn) {
                    GoGSupport.spawn(level, spawn);
                    chest(level, spawn);
                    islandBiome(level, spawn);
                }
            });
        }
        for (String name : cfg.customIslands) {
            if (name == null || name.isBlank()) continue;
            String id = name.endsWith(".nbt") ? name.substring(0, name.length() - 4) : name;
            StructureTemplate template = loadTemplate(id);
            IslandManager.registerIsland(new IslandGen(id, customSpawnPoint(template)) {
                @Override
                public void generate(ServerLevel level, BlockPos spawn) {
                    placeCustom(level, spawn, template);
                    islandBiome(level, spawn);
                }
            });
        }
    }

    /** 1.12.2 hand-built oak: 3 logs, two 5x5 leaf layers, a 3x3 layer and a top leaf. */
    private static void tree(ServerLevel level, BlockPos spawn) {
        for (int y = 0; y < 5; y++) {
            for (int x = -2; x < 3; x++) {
                for (int z = -2; z < 3; z++) {
                    BlockPos pos = spawn.offset(x, -2 + y, z);
                    if (x == 0 && z == 0) {
                        if (y < 3) level.setBlock(pos, Blocks.OAK_LOG.defaultBlockState(), SET);
                        else level.setBlock(pos, leaves(Math.max(1, y - 2)), SET);
                    } else if (y == 2 || y == 3) {
                        level.setBlock(pos, leaves(Math.abs(x) + Math.abs(z) + (y == 3 ? 1 : 0)), SET);
                    } else if (y == 4 && x >= -1 && x <= 1 && z >= -1 && z <= 1) {
                        level.setBlock(pos, leaves(Math.abs(x) + Math.abs(z) + 2), SET);
                    }
                }
            }
        }
    }

    private static BlockState leaves(int distance) {
        return Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, Math.max(1, Math.min(7, distance)));
    }

    private static void chest(ServerLevel level, BlockPos spawn) {
        if (VicConfig.islandSettings.spawnChest) {
            level.setBlock(spawn.offset(0, -2, -1), Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static Holder<Biome> plains(ServerLevel level) {
        return level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(Biomes.PLAINS);
    }

    /** islandBiome / islandBiomeRange: paints the island biome, centered on the island (1.12.2 changeBiome). */
    public static void islandBiome(ServerLevel level, BlockPos spawn) {
        Holder<Biome> biome = BiomePainter.biome(level, VicConfig.islandSettings.islandBiome);
        if (biome == null) return;
        int r = (int) Math.floor(VicConfig.islandSettings.islandBiomeRange / 2F);
        BiomePainter.paint(level, spawn.getX() - r, spawn.getZ() - r, spawn.getX() + r, spawn.getZ() + r, biome, b -> true);
    }

    /** The bedrock pad used when islandMainSpawnType is bedrock. */
    public static void mainSpawn(ServerLevel level, BlockPos spawn) {
        int h = half();
        for (int x = -h; x <= h; x++) {
            for (int z = -h; z <= h; z++) {
                BlockPos pos = spawn.offset(x, 0, z);
                level.setBlock(pos.below(3), Blocks.BEDROCK.defaultBlockState(), SET);
                level.setBlock(pos.below(4), Blocks.BEDROCK.defaultBlockState(), SET);
            }
        }
    }

    public static void placeCommandBlock(ServerLevel level, BlockPos spawn) {
        VicConfig.CommandSettings c = VicConfig.commandSettings;
        Block block = switch (c.commandBlockType) {
            case IMPULSE -> Blocks.COMMAND_BLOCK;
            case REPEATING -> Blocks.REPEATING_COMMAND_BLOCK;
            case CHAIN -> Blocks.CHAIN_COMMAND_BLOCK;
            default -> null;
        };
        if (block == null) return;
        BlockPos pos = spawn.below(3).offset(c.commandBlockPos.x, c.commandBlockPos.y, c.commandBlockPos.z);
        level.setBlock(pos, block.defaultBlockState().setValue(CommandBlock.FACING, c.commandBlockFacing), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof CommandBlockEntity be) {
            be.getCommandBlock().setCommand(c.commandBlockCommand == null ? "" : c.commandBlockCommand);
            be.setAutomatic(c.commandBlockAuto);
            be.setChanged();
        }
    }

    public static Path structureDir() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve(References.MODID + "structures");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        return dir;
    }

    public static StructureTemplate loadTemplate(String id) {
        Path file = structureDir().resolve(id + ".nbt");
        if (!Files.isRegularFile(file)) {
            LOG.warn("Custom island '{}' has no structure file at {}", id, file);
            return null;
        }
        try {
            CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            tag = DataFixTypes.STRUCTURE.updateToCurrentVersion(DataFixers.getDataFixer(), tag, NbtUtils.getDataVersion(tag, 500));
            StructureTemplate template = new StructureTemplate();
            template.load(BuiltInRegistries.BLOCK, tag);
            return template;
        } catch (Exception e) {
            LOG.error("Failed to read custom island '{}' from {}", id, file, e);
            return null;
        }
    }

    private static StructurePlaceSettings settings() {
        return new StructurePlaceSettings();
    }

    /** The structure block in DATA mode with metadata spawn_point marks where players land (1.12.2). */
    private static BlockPos customSpawnPoint(StructureTemplate t) {
        if (t == null) return BlockPos.ZERO;
        BlockPos gen = new BlockPos(-t.getSize().getX() / 2, 0, -t.getSize().getZ() / 2);
        for (StructureTemplate.StructureBlockInfo info : t.filterBlocks(BlockPos.ZERO, settings(), Blocks.STRUCTURE_BLOCK)) {
            if (isSpawnMarker(info)) return info.pos().offset(gen);
        }
        return BlockPos.ZERO;
    }

    private static boolean isSpawnMarker(StructureTemplate.StructureBlockInfo info) {
        if (info.nbt() == null) return false;
        return StructureMode.DATA.name().equalsIgnoreCase(info.nbt().getStringOr("mode", ""))
                && "spawn_point".equals(info.nbt().getStringOr("metadata", ""));
    }

    private static void placeCustom(ServerLevel level, BlockPos pos, StructureTemplate t) {
        if (t == null) {
            level.setBlock(pos.below(2), Blocks.BEDROCK.defaultBlockState(), SET);
            return;
        }
        BlockPos gen = new BlockPos(pos.getX() - t.getSize().getX() / 2, pos.getY(), pos.getZ() - t.getSize().getZ() / 2);
        t.placeInWorld(level, gen, gen, settings(), RandomSource.create(), Block.UPDATE_ALL);
        for (StructureTemplate.StructureBlockInfo info : t.filterBlocks(gen, settings(), Blocks.STRUCTURE_BLOCK)) {
            if (isSpawnMarker(info)) level.setBlock(info.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    public static BlockState block(String id, BlockState fallback) {
        Identifier rl = Identifier.tryParse(id);
        if (rl == null) return fallback;
        return BuiltInRegistries.BLOCK.getOptional(rl).map(Block::defaultBlockState).orElse(fallback);
    }

    /** Clears an island plot (deleteIslandOnAbandonment, reset). */
    public static void clearPlot(ServerLevel level, BlockPos spawn) {
        int r = Math.max(4, VicConfig.islandSettings.islandSize + 8);
        int min = level.getMinY();
        int max = Math.min(level.getMaxY(), spawn.getY() + 24);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = spawn.getX() - r; x <= spawn.getX() + r; x++) {
            for (int z = spawn.getZ() - r; z <= spawn.getZ() + r; z++) {
                for (int y = min; y <= max; y++) {
                    cursor.set(x, y, z);
                    if (!level.getBlockState(cursor).isAir()) {
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), SET);
                    }
                }
            }
        }
    }
}
