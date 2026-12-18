<p align="center"><img src="common/src/main/resources/logo.png" width="256" alt="Void Island Control Remastered logo"></p>

# Void Island Control Remastered

Multiplayer void-island (skyblock) world control for **Minecraft 26.4.1 on NeoForge and Fabric**. Island teams, invites, visit / spectate with per-visitor permissions, starting inventory, custom structure islands, and optional void Nether and End.

- CurseForge: https://www.curseforge.com/minecraft/mc-mods/void-island-control-remastered
- Source and issues: https://github.com/kreezxil/VoidIslandControl
- Discord: https://discord.gg/ngNQjT5

Install the jar on the server and on clients. Vanilla clients can join a server running it; they just do not get the island toast. Mod version 2.0.7.1 (the jar metadata shows 2.0.7).

## Requirements

| Loader | Needs |
| --- | --- |
| NeoForge | Minecraft 26.4.1 (NeoForge 26.4.x, `[26.4.1,26.5)`) |
| Fabric | Minecraft 26.4.1 (`>=26.4.1 <26.5`), Fabric Loader 0.20.1 or newer, Fabric API 0.169.5+26.4.1 or newer for 26.4.1. Mod Menu is optional and only adds the Config button. |

Use the jar that matches your loader. Java 25.

## License and attribution (GPLv3)

GNU General Public License v3.0 only. Full text in [`LICENSE.md`](LICENSE.md). Do not add "or later" to inherited Void Island Control code. See [`ATTRIBUTION.md`](ATTRIBUTION.md) for adapted ideas.

- Original mod: Bartz24, https://www.curseforge.com/minecraft/mc-mods/void-island-control, https://github.com/Bartz24/VoidIslandControl
- Remaster and ports: kreezxil, https://github.com/kreezxil/VoidIslandControl

## World presets

Pick a **Void World** type on the Create World screen, or set `level-type` in `server.properties` on a dedicated server.

| Preset | Overworld | Nether | End |
| --- | --- | --- | --- |
| `voidislandcontrol:void` | void | void | void |
| `voidislandcontrol:void_nether` | void | void | vanilla |
| `voidislandcontrol:void_end` | void | vanilla | void |
| `voidislandcontrol:void_overworld` | void | vanilla | vanilla |

- With `defaultVoidWorld = true` the Create World screen preselects the preset that matches `netherVoid` and `endVoid` (it only replaces the vanilla default or Ex Deorum's void world). On a dedicated server, pick the matching `level-type` yourself, e.g. `level-type=voidislandcontrol\:void`.
- Void Nether / End still place structures (fortresses, end cities) when `netherVoidStructures` / `endVoidStructures` are true.
- The void overworld uses the biome in `worldBiome` (default `minecraft:plains`; unknown ids fall back to plains).
- Island management runs in `baseDimension` (0 overworld, -1 nether, 1 end).

## Islands

| Type | Notes |
| --- | --- |
| Grass | Optional oak tree; grass / dirt / coarse dirt |
| Sand | Optional cactus; sand or red sand, sandstone underneath |
| Snow | Optional pumpkins and packed-ice igloo; repainted to plains if the biome is too warm |
| Wood | Planks of a chosen wood; optional water and string; repainted to plains if the biome is too cold |
| Garden of Glass (`gog`) | Uses Botania blocks and items when Botania is installed, otherwise a stone pebble island. No hard dependency. |

- Custom islands: put `<id>.nbt` structure files in `config/voidislandcontrolstructures` and add `<id>` to `customIslands`. A Data structure block with the name `spawn_point` marks where players spawn; the marker is removed when placed.
- The spawn island at 0,0 is built once per world when the server first starts (`islandMainSpawnType`: bedrock, a type name, or random) and the world spawn is set on it.
- `islandBiome` / `islandBiomeRange` paint a biome around each new island.
- Island size, Y level, distance, bottom block (bedrock or secondary block), optional starter chest, optional command block under new islands.
- Spawn protection, island build range, island lockdown, auto-create (all worlds or dedicated servers only), one-chunk mode (16-block world border).
- New players get the starting inventory (`startingItems`; a blank entry leaves that slot empty). Teleports give resistance, fire resistance and regeneration for `buffTimer` ticks.
- `handleRespawn`: players with no bed or respawn anchor respawn on their island (or the spawn island).
- `worldLoadCommands` run once per world, when the first player joins.
- Client toast "Create an island!" while within 100 blocks of 0,0 (off with `hideToasts`, hidden in one-chunk mode).

Island data is stored per world in `<world>/data/voidislandcontrol/vic_data.dat` (UUIDs; names resolve through the server name cache). A 1.20.1 `<world>/data/vic_data.dat` is imported on first load.

### Player commands

Default command name is `/island` (`commandName`, applies after a restart). `/island` alone prints help.

| Command | What it does |
| --- | --- |
| `/island create [type]` | Create your island. Optional type name or index. |
| `/island invite <player>` | Invite another online player to your island. |
| `/island join` | Accept a recent invite (about 60 seconds). |
| `/island leave` | Leave the island and go to spawn. Last member must confirm. Inventory clear follows config. |
| `/island kick <player>` | Owner kicks a member. Their items drop. |
| `/island home` | Teleport to your island. Must be at least `protectionBuildRange` blocks away. |
| `/island spawn` | Teleport to the spawn island. |
| `/island reset [type]` | New island in a new slot. The last member must run it twice to confirm; the old plot is cleared only after that. Inventory reset follows config. |
| `/island onechunk` | One-chunk border mode. Disabled in config by default. |
| `/island visit <player>` | Visible body on that island. Adventure by default; survival if you are an operator or allowed to harvest/place. |
| `/island spectate <player>` | Ghost cam on that island. |
| `/island list` | Names that have an island you can visit or spectate. |
| `/island permission <player> <flag> <true/false>` | Owner-only whitelist flags for that player on your island. |
| `/island permission <player> show` | Show that player's flags on your island. |

Visit, spectate, list, and permissions:

- Visit / spectate work while the target is online or offline if VIC has their island UUID and the name resolves.
- You cannot visit / spectate your own island.
- A visitor is a visible player. Spectator stays the invisible cam.
- Default visit is walk-and-talk only.
- `/island home` / `spawn` / create / join / leave ends the visit and returns survival.
- `allowVisitCommand` disables visit and spectate. List still works.
- `allowPerPlayerOverrides` must be true or `/island permission` does nothing. Overrides are stored on the island, keyed by visitor UUID.

Global visit flags (`commandSettings.visitSettings`, all default false):

| Flag | If true |
| --- | --- |
| `allowBlockInteract` | Chests / machines / right-click blocks |
| `allowItemUse` | Use items in the air |
| `allowEntityInteract` | Frames, villagers, armor stands |
| `allowAttack` | Attack entities |
| `allowPickup` | Pick up items |
| `allowBlockHarvest` | Break / harvest blocks (visitor is put in survival) |
| `allowBlockPlace` | Place blocks (visitor is put in survival) |
| `allowPerPlayerOverrides` | Owners may set the flags above per visitor |

Island lockdown (`islandSettings`, default off):

| Option | Default | Meaning |
| --- | --- | --- |
| `islandLockdown` | false | Yank players back and show the too-far message |
| `islandLockdownRange` | 500 | Distance from island center that triggers it |

Ops are not leashed.

### Admin commands

`/islandAdmin` (permission level 2):

| Command | What it does |
| --- | --- |
| `/islandAdmin kick <player>` | Force-remove a player from their island. |
| `/islandAdmin assign <player> <islandX> <islandY>` | Put a player on an existing island grid cell. |
| `/islandAdmin assignOwner <player>` | Make that player the island owner. |
| `/islandAdmin getIslandHere` | Print grid X/Y and member UUIDs for the island you are standing on. |
| `/islandAdmin list` | List every island, grid coords, and member UUIDs. |

`/startingInv` (permission level 2) saves your current inventory to `startingItems` as `namespace:path*count` or `namespace:path[components]*count`.

### Config command

`/void_island_control_remastered` (permission level 2, console allowed) reads and changes the config without editing the file:

| Command | What it does |
| --- | --- |
| `/void_island_control_remastered` | List every option key. |
| `/void_island_control_remastered <key>` | Show the value, default, and allowed range or values. |
| `/void_island_control_remastered <key> <value>` | Set a true/false, number, enum or text option. |
| `/void_island_control_remastered <key> add <value>` / `remove <index>` / `clear` | Edit a list option (`startingItems`, `customIslands`, `worldLoadCommands`). |

Keys are the exact config key names (case matters). Values go through the same checks as the file, then are saved to `config/voidislandcontrol-common.toml`. Most options apply immediately. `commandName`, `worldBiome` and `baseDimension` apply after a restart; `netherVoid`, `endVoid` and `defaultVoidWorld` are used when a new world is created.

## Config

`config/voidislandcontrol-common.toml` (one file per game instance, not synced from the server). Every option is also in the in-game config screen with a tooltip: on NeoForge from Mods > Void Island Control Remastered > Config, on Fabric from the Mod Menu Config button (Mod Menu required for the button). Both loaders use the same file, sections, keys and defaults. Sections: `worldGenSettings`, `islandSettings` (grass / sand / snow / wood / gog sub-sections), `commandSettings` (`commandBlockPos`, `visitSettings`), `otherSettings`.

Upgrading from 1.20.1: `config/voidislandcontrol.toml` is moved to `voidislandcontrol-common.toml` on first launch (the old file is kept as `voidislandcontrol.toml.migrated`). NeoForge then adds the new options once and keeps a `.bak` of the moved file.

`worldGenType`, `worldGenSpecialParameters`, `cloudLevel` and `horizonLevel` are 1.12.2 options kept so old configs load; modern Minecraft does not use them.

## Addon API

`com.bartz24.voidislandcontrol.api.IslandManager` and `VicEvents` are the API. Register listeners on `VicEvents.CREATE`, `INVITE`, `LEAVE`, `HOME`, `RESET`, `VISIT`, and `SPAWN`. Add island types with `IslandManager.islandGenerations` / `IslandGen`.

## Building

JDK 25. `./gradlew build` builds the unified `common` + `neoforge` + `fabric` project and writes `build/libs/Void-Island-Control-Remastered-<version>-MC26.4.1-NeoForge.jar` and `build/libs/Void-Island-Control-Remastered-<version>-MC26.4.1-Fabric.jar`.

Developer self test (NeoForge only, not in the release jar): `./gradlew :neoforge:runSelfTest` starts a dedicated server from `neoforge/src/selftest` in `neoforge/run-selftest/`; run `/victest all` (and `/victest onechunk`, `/victest dims`) from the console.
