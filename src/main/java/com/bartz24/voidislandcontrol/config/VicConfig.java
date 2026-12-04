package com.bartz24.voidislandcontrol.config;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;

/**
 * LOCAL (former COMMON) configuration, saved as {@code config/voidislandcontrol-common.toml}.
 * Section and key names match the 1.12.2 remaster and the 1.20.1 port so old files migrate as-is.
 *
 * The plain static holder objects below ({@link #worldGenSettings}, {@link #islandSettings},
 * {@link #commandSettings}, {@link #otherSettings}) are refreshed from the spec by {@link #bake()} whenever
 * the file is loaded or reloaded, so gameplay code reads simple fields.
 *
 * List validators accept any string (including the blank entries the config screen adds); content is parsed later.
 */
public final class VicConfig {
    public enum WorldGenType { VOID, OVERWORLD, SUPERFLAT, WORLDTYPE, CUSTOMIZED }
    public enum BottomBlockType { BEDROCK, SECONDARYBLOCK }
    public enum GrassBlockType { GRASS, DIRT, COARSEDIRT }
    public enum SandBlockType { NORMAL, RED }
    public enum WoodBlockType { OAK, SPRUCE, BIRCH, JUNGLE, ACACIA, DARKOAK }
    public enum CommandBlockType { NONE, IMPULSE, REPEATING, CHAIN }

    public static final String FILE_NAME = "voidislandcontrol-common.toml";
    private static final String P = "voidislandcontrol.configuration.";

    public static final ModConfigSpec SPEC;

    // worldGenSettings
    static final ModConfigSpec.BooleanValue NETHER_VOID, NETHER_VOID_STRUCTURES, END_VOID, END_VOID_STRUCTURES;
    static final ModConfigSpec.EnumValue<WorldGenType> WORLD_GEN_TYPE;
    static final ModConfigSpec.ConfigValue<String> WORLD_GEN_SPECIAL, WORLD_BIOME;
    static final ModConfigSpec.IntValue CLOUD_LEVEL, HORIZON_LEVEL, BASE_DIMENSION;
    // islandSettings
    static final ModConfigSpec.ConfigValue<String> MAIN_SPAWN_TYPE, SPAWN_TYPE, ISLAND_BIOME;
    static final ModConfigSpec.IntValue ISLAND_DISTANCE, PROTECTION_RANGE, ISLAND_SIZE, BIOME_RANGE, ISLAND_Y, BUFF_TIMER, LOCKDOWN_RANGE;
    static final ModConfigSpec.BooleanValue SPAWN_PROTECTION, ISLAND_PROTECTION, SPAWN_CHEST, ONE_CHUNK, AUTO_CREATE,
            AUTO_CREATE_SERVERS, ALLOW_CREATION, RESET_INVENTORY, FORCE_SPAWN, HANDLE_RESPAWN, LOCKDOWN,
            DELETE_ON_ABANDON, DEFAULT_VOID_WORLD;
    static final ModConfigSpec.ConfigValue<List<? extends String>> STARTING_ITEMS, CUSTOM_ISLANDS, WORLD_LOAD_COMMANDS;
    static final ModConfigSpec.EnumValue<BottomBlockType> BOTTOM_BLOCK;
    static final ModConfigSpec.BooleanValue GRASS_ENABLE, GRASS_TREE, SAND_ENABLE, SAND_CACTUS, SNOW_ENABLE, SNOW_PUMPKINS,
            SNOW_IGLOO, WOOD_ENABLE, WOOD_WATER, WOOD_STRING, GOG_ENABLE;
    static final ModConfigSpec.EnumValue<GrassBlockType> GRASS_TYPE;
    static final ModConfigSpec.EnumValue<SandBlockType> SAND_TYPE;
    static final ModConfigSpec.EnumValue<WoodBlockType> WOOD_TYPE;
    // commandSettings
    static final ModConfigSpec.ConfigValue<String> COMMAND_NAME, CB_COMMAND;
    static final ModConfigSpec.BooleanValue ONE_CHUNK_CMD, CB_AUTO, ALLOW_VISIT, ALLOW_HOME;
    static final ModConfigSpec.EnumValue<CommandBlockType> CB_TYPE;
    static final ModConfigSpec.EnumValue<Direction> CB_FACING;
    static final ModConfigSpec.IntValue CB_X, CB_Y, CB_Z;
    static final ModConfigSpec.BooleanValue V_BLOCK, V_ITEM, V_ENTITY, V_ATTACK, V_PICKUP, V_HARVEST, V_PLACE, V_OVERRIDES;
    // otherSettings
    static final ModConfigSpec.BooleanValue HIDE_TOASTS;

    private static ModConfigSpec.Builder section(ModConfigSpec.Builder b, String name, String comment) {
        return b.comment(comment).translation(P + "section." + name).push(name);
    }

    private static ModConfigSpec.Builder opt(ModConfigSpec.Builder b, String key, String comment) {
        return b.comment(comment).translation(P + key);
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> list(ModConfigSpec.Builder b, String key, String comment) {
        return opt(b, key, comment).defineListAllowEmpty(key, List.of(), () -> "", o -> o instanceof String);
    }

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        section(b, "worldGenSettings", "Config Settings for the world generation");
        NETHER_VOID = opt(b, "netherVoid", "Nether dimension will be a void world. Used when a new world is created from the Create World screen (it picks the matching Void World preset). Existing worlds keep the dimensions they were created with.").define("netherVoid", true);
        NETHER_VOID_STRUCTURES = opt(b, "netherVoidStructures", "Nether dimension will generate structures (Only takes effect if nether is a void world)").define("netherVoidStructures", true);
        END_VOID = opt(b, "endVoid", "End dimension will be a void world. Used when a new world is created from the Create World screen (it picks the matching Void World preset). Existing worlds keep the dimensions they were created with.").define("endVoid", true);
        END_VOID_STRUCTURES = opt(b, "endVoidStructures", "End dimension will generate structures (Only takes effect if end is a void world)").define("endVoidStructures", true);
        WORLD_GEN_TYPE = opt(b, "worldGenType", "Legacy 1.12.2 option, kept so old pack configs still load. Modern Minecraft selects overworld generation with the world preset, so this value is not used.").defineEnum("worldGenType", WorldGenType.VOID);
        WORLD_GEN_SPECIAL = opt(b, "worldGenSpecialParameters", "Legacy 1.12.2 option, kept so old pack configs still load. Not used.").define("worldGenSpecialParameters", "");
        WORLD_BIOME = opt(b, "worldBiome", "Biome id used for the whole void overworld in worlds created with a Void World preset, e.g. minecraft:plains. Unknown ids fall back to minecraft:plains.").define("worldBiome", "minecraft:plains");
        CLOUD_LEVEL = opt(b, "cloudLevel", "Legacy 1.12.2 option (level where clouds appear). Modern Minecraft sets cloud height per dimension type, so this value is not used.").defineInRange("cloudLevel", 32, -64, 512);
        HORIZON_LEVEL = opt(b, "horizonLevel", "Legacy 1.12.2 option (level where the horizon appears). Not used by modern Minecraft.").defineInRange("horizonLevel", 40, -64, 512);
        BASE_DIMENSION = opt(b, "baseDimension", "Dimension for island management to occur in. 0 overworld, -1 nether, 1 end.").defineInRange("baseDimension", 0, -1, 1);
        b.pop();

        section(b, "islandSettings", "Config Settings for the islands");
        MAIN_SPAWN_TYPE = opt(b, "islandMainSpawnType", "This is for the island at 0,0! Valids are random, bedrock, sand, snow, wood, grass, gog, or others added by addons/custom islands").define("islandMainSpawnType", "bedrock");
        SPAWN_TYPE = opt(b, "islandSpawnType", "Valids are random, sand, snow, wood, grass, gog, or others added by addons/custom islands").define("islandSpawnType", "random");
        ISLAND_DISTANCE = opt(b, "islandDistance", "Distance between islands").defineInRange("islandDistance", 1000, 16, 1000000);
        PROTECTION_RANGE = opt(b, "protectionBuildRange", "Range where players from other islands are not allowed and the range furthest players of an island can go. Affects spawn too (Max of islandDistance/2)").defineInRange("protectionBuildRange", 500, 0, 1000000);
        SPAWN_PROTECTION = opt(b, "spawnProtection", "Protect spawn from building, destroying, interactions with blocks and machines, etc. Those in creative are ignored").define("spawnProtection", true);
        ISLAND_PROTECTION = opt(b, "islandProtection", "Enables the effect of protectionBuildRange (false disables it)").define("islandProtection", true);
        ISLAND_SIZE = opt(b, "islandSize", "Width of islands").defineInRange("islandSize", 3, 1, 64);
        SPAWN_CHEST = opt(b, "spawnChest", "Spawn a chest on the island").define("spawnChest", false);
        ONE_CHUNK = opt(b, "oneChunk", "Start the world in one chunk mode").define("oneChunk", false);
        STARTING_ITEMS = list(b, "startingItems", "Starting items given to new players. Use the /startingInv command in game. Format: namespace:path*count or namespace:path[components]*count");
        CUSTOM_ISLANDS = list(b, "customIslands", "Custom islands using the structure block data. Files are to be placed in the voidislandcontrolstructures config folder. The names in this list should be the same as the structure names. These names are the ids for the island type as well");
        ISLAND_BIOME = opt(b, "islandBiome", "Biome id painted on new islands, e.g. minecraft:jungle. Empty leaves the biome alone").define("islandBiome", "");
        BIOME_RANGE = opt(b, "islandBiomeRange", "Biome range (width) used for islands").defineInRange("islandBiomeRange", 0, 0, 1024);
        ISLAND_Y = opt(b, "islandYLevel", "Y Level to spawn islands at (Set to 2 above where you want the ground block)").defineInRange("islandYLevel", 88, -60, 316);
        BOTTOM_BLOCK = opt(b, "bottomBlockType", "Type of block to spawn under islands").defineEnum("bottomBlockType", BottomBlockType.BEDROCK);
        AUTO_CREATE = opt(b, "autoCreate", "Automatically give new players islands").define("autoCreate", false);
        AUTO_CREATE_SERVERS = opt(b, "autoCreateServersOnly", "ONLY TAKES EFFECT ON DEDICATED SERVERS-Automatically give new players islands").define("autoCreateServersOnly", false);
        ALLOW_CREATION = opt(b, "allowIslandCreation", "Allow players to create or reset their islands").define("allowIslandCreation", true);
        RESET_INVENTORY = opt(b, "resetInventory", "Reset players inventory with the starting inventory").define("resetInventory", true);
        FORCE_SPAWN = opt(b, "forceSpawn", "Forces players to spawn at the spawn position. By default, the player will be teleported to a safe spot above it if spawning fails. This config disables that").define("forceSpawn", false);
        BUFF_TIMER = opt(b, "buffTimer", "Sets how long the buffs are given when spawning on an island in ticks (1200 is 60 seconds)").defineInRange("buffTimer", 1200, 0, 1000000);
        HANDLE_RESPAWN = opt(b, "handleRespawn", "Should VoidIslandControl handle player respawn? Disabling this would make players without a island respawn at worldspawn instead of 0,0").define("handleRespawn", true);
        LOCKDOWN = opt(b, "islandLockdown", "If true, players are pulled back when they wander too far from their island (or the island they are visiting) and are shown the lockdown message").define("islandLockdown", false);
        LOCKDOWN_RANGE = opt(b, "islandLockdownRange", "Distance from island center that triggers lockdown. Only used when islandLockdown is true").defineInRange("islandLockdownRange", 500, 1, 1000000);
        DELETE_ON_ABANDON = opt(b, "deleteIslandOnAbandonment", "Last member leaving. true clears the plot and frees the grid cell. false keeps both so the island can be recovered.").define("deleteIslandOnAbandonment", false);
        DEFAULT_VOID_WORLD = opt(b, "defaultVoidWorld", "Create World screen. true selects the Void World preset ahead of the vanilla default and Ex Deorum. false leaves the button alone.").define("defaultVoidWorld", true);

        section(b, "grassSettings", "Settings for the grass island");
        GRASS_ENABLE = opt(b, "enableGrassIsland", "Allow grass island to be used").define("enableGrassIsland", true);
        GRASS_TREE = opt(b, "spawnTree", "Spawn a tree").define("spawnTree", true);
        GRASS_TYPE = opt(b, "grassBlockType", "Type of grass/dirt").defineEnum("grassBlockType", GrassBlockType.GRASS);
        b.pop();
        section(b, "sandSettings", "Settings for the sand island");
        SAND_ENABLE = opt(b, "enableSandIsland", "Allow sand island to be used").define("enableSandIsland", true);
        SAND_CACTUS = opt(b, "spawnCactus", "Spawn a cactus").define("spawnCactus", true);
        SAND_TYPE = opt(b, "sandBlockType", "Type of sand").defineEnum("sandBlockType", SandBlockType.RED);
        b.pop();
        section(b, "snowSettings", "Settings for the snow island");
        SNOW_ENABLE = opt(b, "enableSnowIsland", "Allow snow island to be used").define("enableSnowIsland", true);
        SNOW_PUMPKINS = opt(b, "spawnPumpkins", "Spawn pumpkins").define("spawnPumpkins", true);
        SNOW_IGLOO = opt(b, "spawnIgloo", "Spawn an igloo").define("spawnIgloo", false);
        b.pop();
        section(b, "woodSettings", "Settings for the wood island");
        WOOD_ENABLE = opt(b, "enableWoodIsland", "Allow wood island to be used").define("enableWoodIsland", true);
        WOOD_WATER = opt(b, "spawnWater", "Spawn water").define("spawnWater", true);
        WOOD_STRING = opt(b, "spawnString", "Spawn string").define("spawnString", true);
        WOOD_TYPE = opt(b, "woodBlockType", "Type of wood").defineEnum("woodBlockType", WoodBlockType.DARKOAK);
        b.pop();
        section(b, "gogSettings", "Settings for the Garden of Glass island. Uses Botania blocks and items when Botania is installed, otherwise a pebble island");
        GOG_ENABLE = opt(b, "enableGoGIsland", "Allow garden of glass island to be used").define("enableGoGIsland", true);
        b.pop();
        b.pop();

        section(b, "commandSettings", "Config Settings for commands");
        COMMAND_NAME = opt(b, "commandName", "Name of the main command. Changes apply after a restart").define("commandName", "island");
        ONE_CHUNK_CMD = opt(b, "oneChunkCommandAllowed", "Allow the one chunk command to be used").define("oneChunkCommandAllowed", false);
        CB_TYPE = opt(b, "commandBlockType", "Type of command block to spawn").defineEnum("commandBlockType", CommandBlockType.NONE);
        CB_AUTO = opt(b, "commandBlockAuto", "Run always or require redstone").define("commandBlockAuto", false);
        CB_COMMAND = opt(b, "commandBlockCommand", "Command for the command block to run").define("commandBlockCommand", "");
        CB_FACING = opt(b, "commandBlockFacing", "Command Block direction to face").defineEnum("commandBlockFacing", Direction.UP);
        ALLOW_VISIT = opt(b, "allowVisitCommand", "Allows the visit command to be used").define("allowVisitCommand", true);
        ALLOW_HOME = opt(b, "allowHomeCommand", "Allows the home command to be used").define("allowHomeCommand", true);
        WORLD_LOAD_COMMANDS = list(b, "worldLoadCommands", "Commands to run when the world loads (once per world, when the first player joins)");

        section(b, "commandBlockPos", "Offset position for command block from the center block above the bedrock");
        CB_X = opt(b, "x", "The x coordinate (Offset from the center block above the bedrock)").defineInRange("x", 0, -256, 256);
        CB_Y = opt(b, "y", "The y coordinate (Offset from the center block above the bedrock)").defineInRange("y", 0, -256, 256);
        CB_Z = opt(b, "z", "The z coordinate (Offset from the center block above the bedrock)").defineInRange("z", 0, -256, 256);
        b.pop();

        section(b, "visitSettings", "What a visiting (non-op) player may do. All false = walk and talk only. Ops on visit stay survival and ignore these.");
        V_BLOCK = opt(b, "allowBlockInteract", "Allow visitors to right-click blocks and machines (chests, furnaces, etc.)").define("allowBlockInteract", false);
        V_ITEM = opt(b, "allowItemUse", "Allow visitors to use items in the air / on blocks").define("allowItemUse", false);
        V_ENTITY = opt(b, "allowEntityInteract", "Allow visitors to interact with entities (item frames, villagers, armor stands)").define("allowEntityInteract", false);
        V_ATTACK = opt(b, "allowAttack", "Allow visitors to attack entities").define("allowAttack", false);
        V_PICKUP = opt(b, "allowPickup", "Allow visitors to pick up items").define("allowPickup", false);
        V_HARVEST = opt(b, "allowBlockHarvest", "Allow visitors to harvest/break blocks").define("allowBlockHarvest", false);
        V_PLACE = opt(b, "allowBlockPlace", "Allow visitors to place blocks").define("allowBlockPlace", false);
        V_OVERRIDES = opt(b, "allowPerPlayerOverrides", "aka the whitelist. If true, island owners can set per-player visit flags with /island permission. Players with no override still use the flags above.").define("allowPerPlayerOverrides", false);
        b.pop();
        b.pop();

        section(b, "otherSettings", "Config Settings for other stuff");
        HIDE_TOASTS = opt(b, "hideToasts", "Hide the toasts when at spawn").define("hideToasts", false);
        b.pop();

        SPEC = b.build();
    }

    public static WorldGenSettings worldGenSettings = new WorldGenSettings();
    public static IslandSettings islandSettings = new IslandSettings();
    public static CommandSettings commandSettings = new CommandSettings();
    public static OtherSettings otherSettings = new OtherSettings();

    private VicConfig() {
    }

    private static String[] arr(ModConfigSpec.ConfigValue<List<? extends String>> v) {
        List<String> out = new ArrayList<>();
        for (Object o : v.get()) {
            if (o instanceof String s && !s.isBlank()) out.add(s.trim());
        }
        return out.toArray(String[]::new);
    }

    /** startingItems: blank entries stay as empty inventory slots (what /startingInv writes for gaps). */
    private static String[] slots(ModConfigSpec.ConfigValue<List<? extends String>> v) {
        List<String> out = new ArrayList<>();
        for (Object o : v.get()) {
            if (o instanceof String s) out.add(s.trim());
        }
        while (!out.isEmpty() && out.get(out.size() - 1).isEmpty()) out.remove(out.size() - 1);
        return out.toArray(String[]::new);
    }

    /** Copies the spec values into the plain holder objects. Called on config load and reload. */
    public static void bake() {
        WorldGenSettings w = new WorldGenSettings();
        w.netherVoid = NETHER_VOID.get();
        w.netherVoidStructures = NETHER_VOID_STRUCTURES.get();
        w.endVoid = END_VOID.get();
        w.endVoidStructures = END_VOID_STRUCTURES.get();
        w.worldGenType = WORLD_GEN_TYPE.get().name();
        w.worldGenSpecialParameters = WORLD_GEN_SPECIAL.get();
        w.worldBiome = WORLD_BIOME.get();
        w.cloudLevel = CLOUD_LEVEL.get();
        w.horizonLevel = HORIZON_LEVEL.get();
        w.baseDimension = BASE_DIMENSION.get();

        IslandSettings s = new IslandSettings();
        s.islandMainSpawnType = MAIN_SPAWN_TYPE.get();
        s.islandSpawnType = SPAWN_TYPE.get();
        s.islandDistance = ISLAND_DISTANCE.get();
        s.protectionBuildRange = PROTECTION_RANGE.get();
        s.spawnProtection = SPAWN_PROTECTION.get();
        s.islandProtection = ISLAND_PROTECTION.get();
        s.islandSize = ISLAND_SIZE.get();
        s.spawnChest = SPAWN_CHEST.get();
        s.oneChunk = ONE_CHUNK.get();
        s.startingItems = slots(STARTING_ITEMS);
        s.customIslands = arr(CUSTOM_ISLANDS);
        s.islandBiome = ISLAND_BIOME.get();
        s.islandBiomeRange = BIOME_RANGE.get();
        s.islandYLevel = ISLAND_Y.get();
        s.bottomBlockType = BOTTOM_BLOCK.get();
        s.autoCreate = AUTO_CREATE.get();
        s.autoCreateServersOnly = AUTO_CREATE_SERVERS.get();
        s.allowIslandCreation = ALLOW_CREATION.get();
        s.resetInventory = RESET_INVENTORY.get();
        s.forceSpawn = FORCE_SPAWN.get();
        s.buffTimer = BUFF_TIMER.get();
        s.handleRespawn = HANDLE_RESPAWN.get();
        s.islandLockdown = LOCKDOWN.get();
        s.islandLockdownRange = LOCKDOWN_RANGE.get();
        s.deleteIslandOnAbandonment = DELETE_ON_ABANDON.get();
        s.defaultVoidWorld = DEFAULT_VOID_WORLD.get();
        s.grassSettings.enableGrassIsland = GRASS_ENABLE.get();
        s.grassSettings.spawnTree = GRASS_TREE.get();
        s.grassSettings.grassBlockType = GRASS_TYPE.get();
        s.sandSettings.enableSandIsland = SAND_ENABLE.get();
        s.sandSettings.spawnCactus = SAND_CACTUS.get();
        s.sandSettings.sandBlockType = SAND_TYPE.get();
        s.snowSettings.enableSnowIsland = SNOW_ENABLE.get();
        s.snowSettings.spawnPumpkins = SNOW_PUMPKINS.get();
        s.snowSettings.spawnIgloo = SNOW_IGLOO.get();
        s.woodSettings.enableWoodIsland = WOOD_ENABLE.get();
        s.woodSettings.spawnWater = WOOD_WATER.get();
        s.woodSettings.spawnString = WOOD_STRING.get();
        s.woodSettings.woodBlockType = WOOD_TYPE.get();
        s.gogSettings.enableGoGIsland = GOG_ENABLE.get();

        CommandSettings c = new CommandSettings();
        String name = COMMAND_NAME.get();
        c.commandName = name == null || name.isBlank() ? "island" : name.trim();
        c.oneChunkCommandAllowed = ONE_CHUNK_CMD.get();
        c.commandBlockType = CB_TYPE.get();
        c.commandBlockAuto = CB_AUTO.get();
        c.commandBlockCommand = CB_COMMAND.get();
        c.commandBlockFacing = CB_FACING.get();
        c.allowVisitCommand = ALLOW_VISIT.get();
        c.allowHomeCommand = ALLOW_HOME.get();
        c.worldLoadCommands = arr(WORLD_LOAD_COMMANDS);
        c.commandBlockPos.x = CB_X.get();
        c.commandBlockPos.y = CB_Y.get();
        c.commandBlockPos.z = CB_Z.get();
        c.visitSettings.allowBlockInteract = V_BLOCK.get();
        c.visitSettings.allowItemUse = V_ITEM.get();
        c.visitSettings.allowEntityInteract = V_ENTITY.get();
        c.visitSettings.allowAttack = V_ATTACK.get();
        c.visitSettings.allowPickup = V_PICKUP.get();
        c.visitSettings.allowBlockHarvest = V_HARVEST.get();
        c.visitSettings.allowBlockPlace = V_PLACE.get();
        c.visitSettings.allowPerPlayerOverrides = V_OVERRIDES.get();

        OtherSettings o = new OtherSettings();
        o.hideToasts = HIDE_TOASTS.get();

        worldGenSettings = w;
        islandSettings = s;
        commandSettings = c;
        otherSettings = o;
    }

    /** Writes a captured starting inventory back to the config file. */
    public static void setStartingItems(List<String> items) {
        STARTING_ITEMS.set(items);
        STARTING_ITEMS.save();
        bake();
    }

    public static ResourceKey<Level> baseLevel() {
        return switch (worldGenSettings.baseDimension) {
            case -1 -> Level.NETHER;
            case 1 -> Level.END;
            default -> Level.OVERWORLD;
        };
    }

    public static final class WorldGenSettings {
        public boolean netherVoid = true;
        public boolean netherVoidStructures = true;
        public boolean endVoid = true;
        public boolean endVoidStructures = true;
        public String worldGenType = "VOID";
        public String worldGenSpecialParameters = "";
        public String worldBiome = "minecraft:plains";
        public int cloudLevel = 32;
        public int horizonLevel = 40;
        public int baseDimension = 0;
    }

    public static final class IslandSettings {
        public String islandMainSpawnType = "bedrock";
        public String islandSpawnType = "random";
        public int islandDistance = 1000;
        public int protectionBuildRange = 500;
        public boolean spawnProtection = true;
        public boolean islandProtection = true;
        public int islandSize = 3;
        public boolean spawnChest = false;
        public boolean oneChunk = false;
        public String[] startingItems = new String[0];
        public String[] customIslands = new String[0];
        public String islandBiome = "";
        public int islandBiomeRange = 0;
        public int islandYLevel = 88;
        public BottomBlockType bottomBlockType = BottomBlockType.BEDROCK;
        public boolean autoCreate = false;
        public boolean autoCreateServersOnly = false;
        public boolean allowIslandCreation = true;
        public boolean resetInventory = true;
        public boolean forceSpawn = false;
        public boolean handleRespawn = true;
        public int buffTimer = 1200;
        public boolean islandLockdown = false;
        public int islandLockdownRange = 500;
        public boolean deleteIslandOnAbandonment = false;
        public boolean defaultVoidWorld = true;
        public GrassIslandSettings grassSettings = new GrassIslandSettings();
        public SandIslandSettings sandSettings = new SandIslandSettings();
        public SnowIslandSettings snowSettings = new SnowIslandSettings();
        public WoodIslandSettings woodSettings = new WoodIslandSettings();
        public GoGSettings gogSettings = new GoGSettings();
    }

    public static final class GrassIslandSettings {
        public boolean enableGrassIsland = true;
        public boolean spawnTree = true;
        public GrassBlockType grassBlockType = GrassBlockType.GRASS;
    }

    public static final class SandIslandSettings {
        public boolean enableSandIsland = true;
        public boolean spawnCactus = true;
        public SandBlockType sandBlockType = SandBlockType.RED;
    }

    public static final class SnowIslandSettings {
        public boolean enableSnowIsland = true;
        public boolean spawnPumpkins = true;
        public boolean spawnIgloo = false;
    }

    public static final class WoodIslandSettings {
        public boolean enableWoodIsland = true;
        public boolean spawnWater = true;
        public boolean spawnString = true;
        public WoodBlockType woodBlockType = WoodBlockType.DARKOAK;
    }

    public static final class GoGSettings {
        public boolean enableGoGIsland = true;
    }

    public static final class CommandSettings {
        public String commandName = "island";
        public boolean oneChunkCommandAllowed = false;
        public CommandBlockPos commandBlockPos = new CommandBlockPos();
        public CommandBlockType commandBlockType = CommandBlockType.NONE;
        public boolean commandBlockAuto = false;
        public String commandBlockCommand = "";
        public Direction commandBlockFacing = Direction.UP;
        public boolean allowVisitCommand = true;
        public boolean allowHomeCommand = true;
        public String[] worldLoadCommands = new String[0];
        public VisitSettings visitSettings = new VisitSettings();
    }

    public static final class CommandBlockPos {
        public int x = 0;
        public int y = 0;
        public int z = 0;
    }

    public static final class VisitSettings {
        public boolean allowBlockInteract = false;
        public boolean allowItemUse = false;
        public boolean allowEntityInteract = false;
        public boolean allowAttack = false;
        public boolean allowPickup = false;
        public boolean allowBlockHarvest = false;
        public boolean allowBlockPlace = false;
        public boolean allowPerPlayerOverrides = false;
    }

    public static final class OtherSettings {
        public boolean hideToasts = false;
    }
}
