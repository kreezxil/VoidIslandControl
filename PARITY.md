# Parity: 26.4.1 NeoForge + Fabric multiloader (2.0.7.1)

Target: Minecraft 26.4.1, NeoForge 26.4.1.0-beta, Fabric Loader 0.20.1 with Fabric API 0.169.5+26.4.1. Source: branch `26.4/neoforge` (2.0.6.4, commit 81db69d). Mod version 2.0.7.1; the jar metadata (`neoforge.mods.toml`, `fabric.mod.json`) shows 2.0.7.

## Layout

Unified multiloader project. Branch `multi/26.4.1`.

| Module | Contents |
| --- | --- |
| `common` | All shared gameplay code and resources, compiled against vanilla 26.4.1 (NeoForm 26.4.1-1). Not a jar of its own; each loader compiles its sources and resources in. |
| `neoforge` | `VoidIslandControl` / `VoidIslandControlClient` entry points, `VicConfigScreen`, `NeoForgePlatform`, `NeoForgeConfigBackend`, `neoforge.mods.toml`, developer self test (`src/selftest`). |
| `fabric` | `VoidIslandControlFabric` / `VoidIslandControlFabricClient` entry points, `FabricPlatform`, `FabricConfigBackend`, `FabricConfigScreen`, `VicModMenuIntegration`, mixins, `fabric.mod.json`. |

- Loader differences go through `platform.VicPlatform`, loaded with `ServiceLoader` (`META-INF/services/com.bartz24.voidislandcontrol.platform.VicPlatform` in each loader). It covers config registration, events / callbacks, networking and loader checks.
- Config access goes through `config.ConfigValue` and `config.SpecBuilder`, so `VicConfig` and the config command are the same code on both loaders.
- Module mapping from 26.4 NeoForge (flat `src/`): `src/main/java` gameplay classes and `src/main/resources` moved to `common/src/main`; the mod entry points and client classes moved to `neoforge/src/main`; `src/selftest` moved to `neoforge/src/selftest`; templates moved to `neoforge/src/main/templates`.
- Build: JDK 25, Gradle 9.9.4, ModDevGradle 2.0.151 (NeoForge and `common`), Loom 1.20.2 (Fabric, unobfuscated). `./gradlew build` writes both jars to `build/libs/`.

## Fabric implementation

- **Config:** Fabric has no built-in TOML config, so `FabricConfigBackend` reads `config/voidislandcontrol-common.toml` with NightConfig 3.9.0 (bundled inside the Fabric jar) and writes it with its own writer in the same format as NeoForge. Same file name, sections, keys, defaults and ranges as NeoForge. The 1.20.1 `voidislandcontrol.toml` migration also runs on Fabric.
- **Config screen:** native `FabricConfigScreen`, opened from the Mods list only when Mod Menu is installed. It is built from the same option list and translation keys as the NeoForge screen.
- **Mod Menu:** optional. `VicModMenuIntegration` (entrypoint `modmenu` in `fabric.mod.json`, `suggests` only) adds the Config button. The mod runs without Mod Menu.
- **Protection:** break, block use, item use, entity interact and attack use Fabric API events (registered in `VoidIslandControlFabric`). Three mixins cover what Fabric API has no event for:
  - `ItemStackMixin` (`ItemStack.useOn`): place protection.
  - `LevelMixin` (`Level.setBlock`): records the blocks an item use changes, so a denied placement can be undone.
  - `ItemEntityMixin` (`ItemEntity.playerTouch`): item pickup protection.
  - `PlacementCapture` (`fabric/capture`, outside the mixin package): shared placement-recording state for `ItemStackMixin` and `LevelMixin`.
- **Networking:** the island toast packet is sent only when the client connection can receive it.

## Test coverage (26.4.1)

Dedicated servers, production jars, fresh void world (`level-type=voidislandcontrol\:void_end`):

- **NeoForge dedicated server:** clean startup, no mod, registry, data or tag errors. `/void_island_control_remastered` get / set / list add / out-of-range rejection.
- **NeoForge self test** (`:neoforge:runSelfTest`, fake players): `/victest all` 160 passed / 0 failed, `/victest onechunk` 7 / 0, `/victest dims` 3 / 0. Covers `/island` create, invite, join, kick, leave, home, spawn, list, reset, visit, spectate, permissions, protection, respawn, lockdown and custom islands.
- **Fabric dedicated server:** clean startup, no mod, mixin, registry, data or tag errors. Same config command results as NeoForge; changed values (int, bool, list) still present after a restart. `/island` from the console reports "A player is required", as on NeoForge.
- **Config parity:** the default `voidislandcontrol-common.toml` written by Fabric and by NeoForge is byte-identical, and matches the 2.0.6.4 file. Fabric reads a NeoForge-written file, including inline lists, correctly.
- **Not tested:** client UI (Create World screen, NeoForge and Fabric config screens, island toast), Mod Menu, real players joining either server, and `/island` run by a real player on Fabric.

## Open issues

0 open issues on github.com/kreezxil/VoidIslandControl (checked 2026-12-17).

## Differences between NeoForge and Fabric

- NeoForge uses NeoForge events for all protection checks; Fabric uses Fabric API events plus the mixins above.
- NeoForge config screen is in the NeoForge Mods list; on Fabric the config screen needs Mod Menu.
- The developer self test exists only for NeoForge.

---

# Parity: 26.3 NeoForge port

Source of the port: branch `multi/1.20.1` (last commit 652bc27), checked against the 1.12.2 `master` source for features. Target: Minecraft 26.3, NeoForge 26.3.0.119, ModDevGradle, single NeoForge project (the 1.20.1 MultiLoader `common` / `fabric` / `forge` / `neoforge` layout was flattened).

## Feature inventory

| Feature | 1.12.2 | 1.20.1 | 26.3 |
| --- | --- | --- | --- |
| Void world type / presets | world type | `void`, `void_overworld` presets | `void`, `void_overworld`, `void_nether`, `void_end` |
| `netherVoid` / `endVoid` | yes | config only, not used | Create World screen picks the matching preset |
| `netherVoidStructures` / `endVoidStructures` | yes | yes | yes |
| `worldBiome` | yes | not used (fixed plains) | config biome source on the void overworld |
| `islandBiome` / `islandBiomeRange` | yes | not used | painted around each new island |
| Island shapes (grass tree, cactus, igloo, pumpkins, water, string) | yes | simplified | 1.12.2 shapes restored |
| Garden of Glass | Botania | pebble fallback | pebble fallback, Botania blocks when present |
| Custom structure islands + `spawn_point` marker | yes | islands only | islands + `spawn_point` marker |
| Spawn island at 0,0 (`islandMainSpawnType`) | yes | rebuilt per new player | built once per world at server start, world spawn set |
| Starting inventory on first join | yes | missing | yes |
| `handleRespawn` (issue #1) | yes | missing | yes |
| Island toast + `hideToasts` | yes | missing | yes (optional packet) |
| Auto-create, one-chunk, command block, world-load commands | yes | yes | yes |
| Protection: break | yes | yes (mixin) | yes (event) |
| Protection: place / block use | yes | dead code | yes (event) |
| Visitor `allowItemUse` (air) / `allowEntityInteract` | n/a | not enforced | enforced (visitors only) |
| Attack / pickup protection | yes | yes (mixin) | yes (event) |
| Visit / spectate / list / permission | remaster | yes | yes (unchanged rules) |
| `/islandAdmin`, `/startingInv` | yes | yes | yes (`/startingInv` saves item components) |
| In-game config screen | n/a | no | yes |
| Operator config command | n/a | no | `/void_island_control_remastered` |

## Bugs fixed from 1.20.1

1. `ServerPlayerGameModeMixin` sat inside `ServerPlayerMixin.java`; all mixins are replaced by NeoForge events.
2. A static "loaded" flag leaked island data between worlds in one session; data is now per world (`SavedData`, `data/voidislandcontrol/vic_data.dat`), reset on server stop. The 1.20.1 `data/vic_data.dat` is imported.
3. A login tick hack could clear the island list and teleported every player to 0,0 at tick 40; removed.
4. The chunk generator placed a pad in every 0,0 chunk; removed (islands are placed by the mod only).
5. The spawn island was rebuilt for each new player; now built once per world.
6. `/island reset` wiped the plot before the last member confirmed; now it only clears after the leave goes through, and only when the last member leaves.
7. Spawn protection applied in non-void worlds; now only in Void Island worlds.
8. The world preset tag used `replace: true` and hid other mods' world types; now `replace: false`.
9. Code that treated the first island in the list as the spawn island now uses the 0,0 island.
10. Blank `startingItems` entries (what `/startingInv` writes for empty slots) were dropped, shifting later items into earlier slots; they now stay empty slots (2.0.6.2).

Issue #2 (1.12.2 crash creating a world) is closed and does not apply to this code. Issue #1 (`handleRespawn` option) is implemented.

## Decisions kept from 1.20.1

- Joined members follow the visitor rules (`visitSettings` plus per-player overrides).
- Invite is owner-only, kicked players' items drop at their position, create always honors the type argument, visit blocks visitors without an override when `allowPerPlayerOverrides` is true.
- Garden of Glass works without Botania.

## Config

- File: `config/voidislandcontrol-common.toml`, NeoForge LOCAL config (per instance, not synced). Section and key names are the same as 1.20.1's `config/voidislandcontrol.toml`, which is migrated on first launch.
- Every option has a translation key and tooltip for the config screen.
- Legacy options kept so old configs load, documented as unused: `worldGenType`, `worldGenSpecialParameters`, `cloudLevel`, `horizonLevel`.

## Testing

`src/selftest` (developer only, not shipped) runs on a real Void Island dedicated server with fake players: `/victest all` (160 checks: join / auto-create / starting inventory, all five island types, create / invite / join / kick / leave / home / spawn / list / help, reset confirmation and plot clearing, visit / spectate / permissions, protection events for owner / member / visitor / op / spawn, handleRespawn, lockdown, config command permissions and validation, config-driven behavior, custom structure islands with spawn_point, biome painting), `/victest onechunk` (7 checks), `/victest dims` (generator per dimension for each preset). NeoForge GameTests were not used because the GameTest server does not run in a Void Island world, and the mod only acts in one.

## Known differences

- 26.3 is NeoForge only. 26.4.1 has NeoForge and Fabric jars (see top); no Forge jar.
- 1.12.2 and 1.20.1 worlds are not converted beyond importing the 1.20.1 island data file.
- The toast uses the vanilla system toast style instead of the 1.12.2 custom texture.
- Garden of Glass fallback (from 1.20.1): the lava source is placed next to the water, so it turns into obsidian; with `spawnChest` on, the chest takes the lava's spot. Left as in 1.20.1.
- `islandBiomeRange` 0 paints the island's 4x4 biome cell (modern biomes are stored per 4x4 cell, 1.12.2 painted one column).
- The void End still gets the end spikes and exit portal from the dragon fight.

## Todo / roadmap

None found in the repository.
