package com.bartz24.voidislandcontrol.selftest;

import com.bartz24.voidislandcontrol.References;
import com.bartz24.voidislandcontrol.api.IslandManager;
import com.bartz24.voidislandcontrol.api.IslandPos;
import com.bartz24.voidislandcontrol.command.ConfigCommand;
import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.logic.Protection;
import com.bartz24.voidislandcontrol.logic.SpawnHandler;
import com.bartz24.voidislandcontrol.world.IslandPlacer;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.block.state.properties.StructureMode;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Developer-only self test: /victest <suite>. Uses fake players on a real Void Island server. Not shipped. */
@EventBusSubscriber(modid = References.MODID)
public final class VicSelfTest {
    private static final Logger LOG = LoggerFactory.getLogger("VICTEST");
    private static int pass, fail;
    private static final List<String> failures = new ArrayList<>();
    private static final List<FakePlayer> fakes = new ArrayList<>();
    private static final Map<String, FakePlayer> CACHE = new java.util.HashMap<>();

    private VicSelfTest() {
    }

    static void check(boolean ok, String what) {
        if (ok) {
            pass++;
            LOG.info("PASS {}", what);
        } else {
            fail++;
            failures.add(what);
            LOG.info("FAIL {}", what);
        }
    }

    /** 26.4 removed Commands#getDispatcher, so keep the dispatcher from registration. */
    private static com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher;

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        dispatcher = e.getDispatcher();
        e.getDispatcher().register(Commands.literal("victest").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("suite", StringArgumentType.word()).executes(ctx -> {
                    String suite = StringArgumentType.getString(ctx, "suite");
                    pass = 0;
                    fail = 0;
                    failures.clear();
                    MinecraftServer server = ctx.getSource().getServer();
                    try {
                        run(server, suite);
                    } catch (Throwable t) {
                        LOG.error("exception in suite {}", suite, t);
                        check(false, "exception " + t);
                    } finally {
                        cleanup(server);
                    }
                    String result = "VICTEST " + suite + " pass=" + pass + " fail=" + fail + (failures.isEmpty() ? "" : " failures=" + failures);
                    LOG.info(result);
                    ctx.getSource().sendSuccess(() -> Component.literal(result), false);
                    return fail == 0 ? 1 : 0;
                })));
    }

    private static void run(MinecraftServer server, String suite) throws Exception {
        switch (suite) {
            case "join" -> join(server);
            case "islands" -> islands(server);
            case "team" -> team(server);
            case "reset" -> reset(server);
            case "visit" -> visit(server);
            case "protect" -> protect(server);
            case "respawn" -> respawn(server);
            case "lockdown" -> lockdown(server);
            case "cfgperm" -> cfgperm(server);
            case "behavior" -> behavior(server);
            case "custom" -> custom(server);
            case "biome" -> biome(server);
            case "onechunk" -> oneChunk(server);
            case "dims" -> dims(server);
            case "dump" -> dump(server);
            case "all" -> {
                join(server);
                islands(server);
                team(server);
                reset(server);
                visit(server);
                protect(server);
                respawn(server);
                lockdown(server);
                cfgperm(server);
                behavior(server);
                custom(server);
                biome(server);
            }
            default -> check(false, "unknown suite " + suite);
        }
    }

    // ---------- helpers ----------

    private static ServerLevel base(MinecraftServer server) {
        return IslandManager.baseLevel(server);
    }

    @SuppressWarnings("unchecked")
    private static FakePlayer player(MinecraftServer server, String name) throws Exception {
        UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        FakePlayer p = CACHE.computeIfAbsent(name, n -> new TestPlayer(base(server), new GameProfile(id, n)));
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        server.services().nameToIdCache().add(new NameAndId(id, name));
        var list = server.getPlayerList();
        Field pf = findField(list.getClass(), "players");
        Field pu = findField(list.getClass(), "playersByUUID");
        List<ServerPlayer> l = (List<ServerPlayer>) pf.get(list);
        if (!l.contains(p)) l.add(p);
        ((Map<UUID, ServerPlayer>) pu.get(list)).put(id, p);
        fakes.add(p);
        return p;
    }

    private static Field findField(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    @SuppressWarnings("unchecked")
    private static void cleanup(MinecraftServer server) {
        try {
            var list = server.getPlayerList();
            List<ServerPlayer> l = (List<ServerPlayer>) findField(list.getClass(), "players").get(list);
            Map<UUID, ServerPlayer> m = (Map<UUID, ServerPlayer>) findField(list.getClass(), "playersByUUID").get(list);
            for (FakePlayer p : fakes) {
                l.remove(p);
                m.remove(p.getUUID());
                IslandManager.removeVisitLoc(p.getUUID());
                server.getPlayerList().deop(new NameAndId(p.getGameProfile()));
            }
        } catch (Exception e) {
            LOG.error("cleanup", e);
        }
        fakes.clear();
    }

    /** Runs a command synchronously (performPrefixedCommand would queue it behind the running /victest). */
    private static int cmd(ServerPlayer p, String command) {
        var dispatcher = VicSelfTest.dispatcher;
        try {
            return dispatcher.execute(command, p.createCommandSourceStack());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            LOG.info("command '{}' rejected: {}", command, e.getMessage());
            return 0;
        }
    }

    private static void set(String key, Object value) {
        @SuppressWarnings({"unchecked", "rawtypes"})
        net.neoforged.neoforge.common.ModConfigSpec.ConfigValue v = ConfigCommand.entries().get(key);
        if (v == null) throw new IllegalArgumentException(key);
        v.set(value);
        v.save(); // keep the file equal to memory so a file-watcher reload does not undo the change mid-test
        VicConfig.bake();
        SpawnHandler.ensureIslands();
    }

    private static void reset(String... keys) {
        for (String k : keys) {
            @SuppressWarnings({"unchecked", "rawtypes"})
            net.neoforged.neoforge.common.ModConfigSpec.ConfigValue v = ConfigCommand.entries().get(k);
            v.set(v.getDefault());
            v.save();
        }
        VicConfig.bake();
        SpawnHandler.ensureIslands();
    }

    private static boolean is(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.Block block) {
        boolean ok = level.getBlockState(pos).is(block);
        if (!ok) LOG.info("  expected {} at {} but found {}", block, pos, level.getBlockState(pos));
        return ok;
    }

    private static boolean near(ServerPlayer p, BlockPos pos, double range) {
        return Math.abs(p.getX() - (pos.getX() + 0.5)) <= range && Math.abs(p.getZ() - (pos.getZ() + 0.5)) <= range;
    }

    private static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(item)) n += s.getCount();
        }
        return n;
    }

    private static <E extends net.neoforged.bus.api.Event & ICancellableEvent> boolean canceled(E event) {
        NeoForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    // ---------- suites ----------

    private static void join(MinecraftServer server) throws Exception {
        set("startingItems", List.of("minecraft:oak_sapling*2", "", "minecraft:bone_meal*5"));
        FakePlayer a = player(server, "joinA");
        IslandManager.spawnedPlayers.remove(a.getUUID().toString());
        SpawnHandler.onJoin(a);
        check(IslandManager.hasPlayerSpawned(a.getUUID()), "join: player marked as spawned");
        check(!IslandManager.playerHasIsland(a.getUUID()), "join: no island without autoCreate");
        check(count(a, Items.OAK_SAPLING) == 2 && count(a, Items.BONE_MEAL) == 5, "join: starting inventory given");
        LOG.info("  inv0={} inv1={} inv2={} cfg={}", a.getInventory().getItem(0), a.getInventory().getItem(1), a.getInventory().getItem(2),
                java.util.Arrays.toString(VicConfig.islandSettings.startingItems));
        check(a.getInventory().getItem(1).isEmpty() && a.getInventory().getItem(2).is(Items.BONE_MEAL), "join: blank startingItems entry keeps slot empty");
        check(near(a, IslandManager.spawnPos(), 3), "join: sent to spawn island");
        a.getInventory().clearContent();
        SpawnHandler.onJoin(a);
        check(a.getInventory().isEmpty(), "join: second login does not re-give items");

        set("autoCreate", true);
        FakePlayer b = player(server, "joinB");
        IslandManager.spawnedPlayers.remove(b.getUUID().toString());
        SpawnHandler.onJoin(b);
        IslandPos ib = IslandManager.getPlayerIsland(b.getUUID());
        check(ib != null, "autoCreate: island created on first join");
        if (ib != null) check(near(b, IslandManager.worldPos(ib), 3), "autoCreate: player on new island");
        check(count(b, Items.OAK_SAPLING) == 2, "autoCreate: starting inventory given");
        reset("autoCreate");
        set("autoCreateServersOnly", true);
        FakePlayer c = player(server, "joinC");
        IslandManager.spawnedPlayers.remove(c.getUUID().toString());
        SpawnHandler.onJoin(c);
        check(IslandManager.playerHasIsland(c.getUUID()), "autoCreateServersOnly: island on a dedicated server");
        reset("autoCreateServersOnly", "startingItems");
    }

    private static void islands(MinecraftServer server) throws Exception {
        ServerLevel level = base(server);
        set("spawnChest", true);
        set("spawnIgloo", true);
        String[] types = {"grass", "sand", "snow", "wood", "gog"};
        for (String t : types) {
            FakePlayer p = player(server, "isl_" + t);
            check(cmd(p, "island create " + t) > 0, "create " + t + ": command succeeds");
            IslandPos ip = IslandManager.getPlayerIsland(p.getUUID());
            check(ip != null && t.equals(ip.getType()), "create " + t + ": island registered with type");
            if (ip == null) continue;
            BlockPos s = IslandManager.worldPos(ip);
            check(near(p, s, 3), "create " + t + ": player teleported to island");
            check(p.getRespawnConfig() != null, "create " + t + ": respawn point set on island");
            if (!t.equals("gog")) check(is(level, s.offset(0, -2, -1), Blocks.CHEST), "create " + t + ": spawnChest places chest");
            switch (t) {
                case "grass" -> {
                    check(is(level, s.offset(1, -3, 1), Blocks.GRASS_BLOCK), "grass: grass ground");
                    check(is(level, s.offset(1, -4, 1), Blocks.BEDROCK), "grass: bedrock bottom");
                    check(is(level, s.offset(0, -2, 0), Blocks.OAK_LOG) && is(level, s.offset(0, 0, 0), Blocks.OAK_LOG)
                            && is(level, s.offset(1, 0, 0), Blocks.OAK_LEAVES), "grass: oak tree");
                }
                case "sand" -> {
                    check(is(level, s.offset(1, -3, 1), Blocks.RED_SAND) && is(level, s.offset(1, -4, 1), Blocks.BEDROCK), "sand: red sand ground (default), bedrock bottom");
                    check(is(level, s.offset(-1, -2, 1), Blocks.CACTUS) && is(level, s.offset(-1, 0, 1), Blocks.CACTUS), "sand: 3-tall cactus");
                }
                case "snow" -> {
                    check(is(level, s.offset(0, -3, 0), Blocks.SNOW_BLOCK), "snow: snow block ground");
                    check(is(level, s.offset(-1, -2, 1), Blocks.PUMPKIN) && is(level, s.offset(1, -2, 1), Blocks.PUMPKIN), "snow: pumpkins");
                    check(is(level, s.offset(2, -2, 0), Blocks.PACKED_ICE) && is(level, s.offset(1, 0, 0), Blocks.PACKED_ICE), "snow: igloo walls and roof");
                }
                case "wood" -> {
                    check(is(level, s.offset(1, -3, 1), Blocks.DARK_OAK_PLANKS), "wood: dark oak planks ground (default)");
                    check(level.getFluidState(s.offset(0, -3, 0)).isSource(), "wood: water in center");
                    check(is(level, s.offset(-1, -2, 1), Blocks.TRIPWIRE), "wood: string");
                }
                case "gog" -> {
                    check(is(level, s.offset(1, -3, 1), Blocks.STONE), "gog: stone pad (no Botania fallback)");
                    check(level.getFluidState(s.offset(0, -2, 0)).isSource() && is(level, s.offset(0, -2, 1), Blocks.OAK_SAPLING),
                            "gog: water and sapling");
                    LOG.info("  gog north of water (lava spot, chest on): {}", level.getBlockState(s.offset(0, -2, -1)));
                }
                default -> {
                }
            }
            check(cmd(p, "island create grass") == 0, "create " + t + ": second create refused");
        }
        // home / spawn
        FakePlayer p = player(server, "isl_grass");
        IslandPos ip = IslandManager.getPlayerIsland(p.getUUID());
        check(cmd(p, "island spawn") > 0 && near(p, IslandManager.spawnPos(), 3), "spawn: teleports to spawn island");
        check(cmd(p, "island home") > 0 && near(p, IslandManager.worldPos(ip), 3), "home: teleports back to island");
        check(cmd(p, "island home") == 0, "home: refused when already near the island");
        check(cmd(p, "island list") > 0, "list: runs");
        check(cmd(p, "island") > 0, "help: /island alone runs");
        reset("spawnChest", "spawnIgloo");
    }

    private static void team(MinecraftServer server) throws Exception {
        FakePlayer a = player(server, "teamA");
        FakePlayer b = player(server, "teamB");
        FakePlayer c = player(server, "teamC");
        cmd(a, "island create grass");
        IslandPos ia = IslandManager.getPlayerIsland(a.getUUID());
        check(ia != null, "team: owner island");
        check(cmd(b, "island invite teamC") == 0, "invite: player without island cannot invite");
        check(cmd(a, "island invite teamB") > 0, "invite: owner invites");
        check(cmd(b, "island join") > 0 && IslandManager.getPlayerIsland(b.getUUID()) == ia, "join: invited player joins owner's island");
        check(cmd(c, "island join") == 0, "join: no invite, refused");
        check(cmd(b, "island invite teamC") == 0, "invite: member (not owner) cannot invite");
        check(near(b, IslandManager.worldPos(ia), 3), "join: member teleported to island");
        // kick: items drop
        b.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        BlockPos bpos = b.blockPosition();
        check(cmd(b, "island kick teamA") == 0, "kick: member cannot kick");
        check(cmd(a, "island kick teamB") > 0, "kick: owner kicks member");
        check(!IslandManager.playerHasIsland(b.getUUID()), "kick: member removed");
        check(count(b, Items.DIAMOND) == 0, "kick: kicked player's inventory emptied");
        List<ItemEntity> drops = base(server).getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(bpos).inflate(4),
                ie -> ie.getItem().is(Items.DIAMOND));
        check(!drops.isEmpty(), "kick: items dropped at the kicked player");
        drops.forEach(ItemEntity::discard);
        // leave as member
        cmd(a, "island invite teamB");
        cmd(b, "island join");
        check(cmd(b, "island leave") > 0 && !IslandManager.playerHasIsland(b.getUUID()), "leave: member leaves");
        check(IslandManager.getPlayerIsland(a.getUUID()) == ia, "leave: island stays for owner");
        check(near(b, IslandManager.spawnPos(), 3), "leave: member sent to spawn");
        // last member leave needs confirm
        cmd(a, "island leave");
        check(IslandManager.playerHasIsland(a.getUUID()), "leave: last member must confirm (first run keeps island)");
        cmd(a, "island leave");
        check(!IslandManager.playerHasIsland(a.getUUID()), "leave: second run leaves");
        check(IslandManager.currentIslands.contains(ia) && is(base(server), IslandManager.worldPos(ia).offset(1, -3, 1), Blocks.GRASS_BLOCK),
                "deleteIslandOnAbandonment=false: abandoned island kept");
        set("deleteIslandOnAbandonment", true);
        FakePlayer d = player(server, "teamD");
        cmd(d, "island create grass");
        IslandPos id = IslandManager.getPlayerIsland(d.getUUID());
        cmd(d, "island leave");
        cmd(d, "island leave");
        check(!IslandManager.currentIslands.contains(id) && base(server).getBlockState(IslandManager.worldPos(id).offset(1, -3, 1)).isAir(),
                "deleteIslandOnAbandonment=true: plot cleared and grid cell freed");
        reset("deleteIslandOnAbandonment");
    }

    private static void reset(MinecraftServer server) throws Exception {
        ServerLevel level = base(server);
        FakePlayer a = player(server, "resetA");
        cmd(a, "island create sand");
        IslandPos old = IslandManager.getPlayerIsland(a.getUUID());
        BlockPos s = IslandManager.worldPos(old);
        BlockPos marker = s.offset(3, -3, 3);
        level.setBlockAndUpdate(marker, Blocks.DIAMOND_BLOCK.defaultBlockState());
        a.getInventory().add(new ItemStack(Items.DIAMOND, 1));
        cmd(a, "island reset grass");
        check(IslandManager.getPlayerIsland(a.getUUID()) == old, "reset: first run only asks to confirm");
        check(is(level, marker, Blocks.DIAMOND_BLOCK) && is(level, s.offset(1, -3, 1), Blocks.RED_SAND), "reset: plot untouched before confirm");
        cmd(a, "island reset grass");
        IslandPos now = IslandManager.getPlayerIsland(a.getUUID());
        check(now != null && now != old && "grass".equals(now.getType()), "reset: confirmed reset gives a new grass island");
        check(level.getBlockState(marker).isAir() && level.getBlockState(s.offset(1, -3, 1)).isAir(), "reset: old plot cleared");
        if (now != null) check(near(a, IslandManager.worldPos(now), 3), "reset: player on new island");
        check(count(a, Items.DIAMOND) == 0, "reset: inventory reset (resetInventory=true)");
        // shared island: a member reset must not clear the owner's island
        FakePlayer b = player(server, "resetB");
        cmd(a, "island invite resetB");
        cmd(b, "island join");
        BlockPos ns = IslandManager.worldPos(now);
        cmd(b, "island reset sand");
        check(IslandManager.getPlayerIsland(a.getUUID()) == now && is(level, ns.offset(1, -3, 1), Blocks.GRASS_BLOCK),
                "reset: member reset leaves the owner's island intact");
        IslandPos ib = IslandManager.getPlayerIsland(b.getUUID());
        check(ib != null && ib != now, "reset: member gets own new island");
    }

    private static void visit(MinecraftServer server) throws Exception {
        FakePlayer owner = player(server, "visO");
        FakePlayer v = player(server, "visV");
        cmd(owner, "island create grass");
        IslandPos io = IslandManager.getPlayerIsland(owner.getUUID());
        check(cmd(v, "island visit visO") > 0, "visit: command succeeds");
        check(IslandManager.getVisitLoc(v.getUUID()) != null && !IslandManager.getVisitLoc(v.getUUID()).spectate, "visit: visit state set");
        check(near(v, IslandManager.worldPos(io), 3), "visit: teleported to the island");
        check(v.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "visit: adventure by default");
        check(cmd(v, "island spawn") > 0 && IslandManager.getVisitLoc(v.getUUID()) == null
                && v.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "visit: /island spawn ends visit, survival");
        check(cmd(v, "island spectate visO") > 0 && v.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "spectate: spectator mode");
        cmd(v, "island spawn");
        check(cmd(owner, "island visit visO") == 0, "visit: own island refused");
        check(cmd(v, "island visit nobody_here") == 0, "visit: unknown player refused");
        set("allowVisitCommand", false);
        check(cmd(v, "island visit visO") == 0, "visit: allowVisitCommand=false disables visit");
        reset("allowVisitCommand");
        set("allowBlockHarvest", true);
        cmd(v, "island visit visO");
        check(v.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "visit: survival when allowBlockHarvest");
        cmd(v, "island spawn");
        reset("allowBlockHarvest");
        // per-player overrides need allowPerPlayerOverrides
        set("allowPerPlayerOverrides", true);
        check(cmd(owner, "island permission visV allowBlockPlace true") > 0, "permission: owner sets override");
        cmd(v, "island visit visO");
        check(v.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "permission: override applies to visitor");
        cmd(v, "island spawn");
        check(cmd(owner, "island permission visV show") > 0, "permission show: runs");
        FakePlayer w = player(server, "visW");
        check(cmd(w, "island visit visO") == 0, "allowPerPlayerOverrides: visitor without an override refused (1.20.1 rule)");
        reset("allowPerPlayerOverrides");
    }

    private static void protect(MinecraftServer server) throws Exception {
        ServerLevel level = base(server);
        FakePlayer owner = player(server, "proO");
        FakePlayer member = player(server, "proM");
        FakePlayer v = player(server, "proV");
        FakePlayer lone = player(server, "proL");
        cmd(owner, "island create grass");
        IslandPos io = IslandManager.getPlayerIsland(owner.getUUID());
        cmd(owner, "island invite proM");
        cmd(member, "island join");
        BlockPos ground = IslandManager.worldPos(io).offset(1, -3, 1);
        // owner
        check(!Protection.denyBreak(owner, ground) && !Protection.denyPlace(owner, ground.above()), "owner: may build on own island");
        check(!canceled(new BreakBlockEvent(level, ground, level.getBlockState(ground), owner)), "owner: break event allowed");
        // member follows visitor rules (1.20.1)
        check(Protection.denyBreak(member, ground), "member: break denied by default visit rules");
        check(canceled(new BreakBlockEvent(level, ground, level.getBlockState(ground), member)), "member: break event canceled");
        set("allowBlockHarvest", true);
        check(!Protection.denyBreak(member, ground), "member: break allowed when allowBlockHarvest");
        reset("allowBlockHarvest");
        // visitor
        cmd(v, "island visit proO");
        check(canceled(new BreakBlockEvent(level, ground, level.getBlockState(ground), v)), "visitor: break event canceled");
        check(canceled(new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(), level, ground.above()), level.getBlockState(ground), v)),
                "visitor: place event canceled");
        check(canceled(new PlayerInteractEvent.RightClickBlock(v, InteractionHand.MAIN_HAND, ground,
                new BlockHitResult(Vec3.atCenterOf(ground), Direction.UP, ground, false))), "visitor: right-click block canceled");
        check(canceled(new PlayerInteractEvent.RightClickItem(v, InteractionHand.MAIN_HAND)), "visitor: item use canceled");
        var pig = net.minecraft.world.entity.EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
        pig.setPos(Vec3.atCenterOf(ground.above()));
        level.addFreshEntity(pig);
        check(canceled(new PlayerInteractEvent.EntityInteract(v, InteractionHand.MAIN_HAND, pig, pig.position())), "visitor: entity interact canceled");
        check(canceled(new AttackEntityEvent(v, pig)), "visitor: attack canceled");
        ItemEntity item = new ItemEntity(level, v.getX(), v.getY(), v.getZ(), new ItemStack(Items.STICK));
        level.addFreshEntity(item);
        var pre = new ItemEntityPickupEvent.Pre(v, item);
        NeoForge.EVENT_BUS.post(pre);
        check(pre.canPickup() == net.minecraft.util.TriState.FALSE, "visitor: pickup denied");
        set("allowItemUse", true);
        set("allowEntityInteract", true);
        set("allowAttack", true);
        set("allowPickup", true);
        check(!canceled(new PlayerInteractEvent.RightClickItem(v, InteractionHand.MAIN_HAND)), "visitor: item use allowed by flag");
        check(!canceled(new PlayerInteractEvent.EntityInteract(v, InteractionHand.MAIN_HAND, pig, pig.position())), "visitor: entity interact allowed by flag");
        check(!canceled(new AttackEntityEvent(v, pig)), "visitor: attack allowed by flag");
        var pre2 = new ItemEntityPickupEvent.Pre(v, item);
        NeoForge.EVENT_BUS.post(pre2);
        check(pre2.canPickup() != net.minecraft.util.TriState.FALSE, "visitor: pickup allowed by flag");
        reset("allowItemUse", "allowEntityInteract", "allowAttack", "allowPickup");
        pig.discard();
        item.discard();
        cmd(v, "island spawn");
        // spawn protection: no island, near 0,0
        BlockPos spawnGround = IslandManager.spawnPos().below(3);
        lone.teleportTo(level, 0.5, IslandManager.spawnPos().getY(), 0.5, java.util.Set.of(), 0, 0, true);
        check(Protection.denyBreak(lone, spawnGround), "spawnProtection: player without island cannot break spawn");
        set("spawnProtection", false);
        check(!Protection.denyBreak(lone, spawnGround), "spawnProtection=false: allowed");
        reset("spawnProtection");
        // island protection range for owner
        int range = Math.min(VicConfig.islandSettings.protectionBuildRange, VicConfig.islandSettings.islandDistance / 2);
        BlockPos far = IslandManager.worldPos(io).offset(range + 5, -3, 0);
        check(Protection.denyBreak(owner, far) || Protection.denyPlace(owner, far), "islandProtection: owner denied beyond build range");
        // op bypass
        server.getPlayerList().op(new NameAndId(v.getGameProfile()));
        cmd(v, "island visit proO");
        check(!Protection.denyBreak(v, ground), "op visitor: not restricted");
        cmd(v, "island spawn");
        server.getPlayerList().deop(new NameAndId(v.getGameProfile()));
    }

    private static void respawn(MinecraftServer server) throws Exception {
        ServerLevel level = base(server);
        FakePlayer a = player(server, "respA");
        FakePlayer n = player(server, "respN");
        cmd(a, "island create sand");
        IslandPos ia = IslandManager.getPlayerIsland(a.getUUID());
        a.teleportTo(level, 0.5, 100, 0.5, java.util.Set.of(), 0, 0, true);
        SpawnHandler.onRespawn(a, false);
        check(near(a, new BlockPos(0, 0, 0), 2), "respawn: valid respawn point left to vanilla");
        a.setRespawnPosition(null, false);
        SpawnHandler.onRespawn(a, false);
        check(near(a, IslandManager.worldPos(ia), 3), "respawn: no respawn point -> island");
        n.setRespawnPosition(null, false);
        n.teleportTo(level, 200.5, 100, 200.5, java.util.Set.of(), 0, 0, true);
        SpawnHandler.onRespawn(n, false);
        check(near(n, IslandManager.spawnPos(), 3), "respawn: no island -> spawn island");
        set("handleRespawn", false);
        a.teleportTo(level, 0.5, 100, 0.5, java.util.Set.of(), 0, 0, true);
        a.setRespawnPosition(null, false);
        SpawnHandler.onRespawn(a, false);
        check(near(a, new BlockPos(0, 0, 0), 2), "handleRespawn=false: not moved");
        reset("handleRespawn");
    }

    private static void lockdown(MinecraftServer server) throws Exception {
        ServerLevel level = base(server);
        FakePlayer a = player(server, "lockA");
        FakePlayer v = player(server, "lockV");
        cmd(a, "island create grass");
        IslandPos ia = IslandManager.getPlayerIsland(a.getUUID());
        BlockPos s = IslandManager.worldPos(ia);
        a.teleportTo(level, s.getX() + 300.5, 100, s.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
        SpawnHandler.tick(a);
        check(!near(a, s, 3), "lockdown off: player not pulled back");
        set("islandLockdown", true);
        set("islandLockdownRange", 100);
        SpawnHandler.tick(a);
        check(near(a, s, 3), "lockdown: player pulled back to island");
        cmd(v, "island visit lockA");
        v.teleportTo(level, s.getX() + 300.5, 100, s.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
        SpawnHandler.tick(v);
        check(near(v, s, 3) && IslandManager.getVisitLoc(v.getUUID()) == null, "lockdown: visitor pulled back and visit ended");
        server.getPlayerList().op(new NameAndId(a.getGameProfile()));
        a.teleportTo(level, s.getX() + 300.5, 100, s.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
        SpawnHandler.tick(a);
        check(!near(a, s, 3), "lockdown: ops are not pulled back");
        server.getPlayerList().deop(new NameAndId(a.getGameProfile()));
        reset("islandLockdown", "islandLockdownRange");
    }

    private static void cfgperm(MinecraftServer server) throws Exception {
        FakePlayer np = player(server, "cfgUser");
        var node = dispatcher.getRoot().getChild(ConfigCommand.ROOT);
        check(node != null, "config command registered");
        check(!node.canUse(np.createCommandSourceStack()), "config command: non-op denied");
        check(cmd(np, ConfigCommand.ROOT + " islandSize 5") == 0 && VicConfig.islandSettings.islandSize == 3, "config command: non-op set fails, value unchanged");
        server.getPlayerList().op(new NameAndId(np.getGameProfile()));
        check(node.canUse(np.createCommandSourceStack()), "config command: op allowed");
        check(cmd(np, ConfigCommand.ROOT + " islandSize 5") > 0 && VicConfig.islandSettings.islandSize == 5, "config command: op set applies");
        check(cmd(np, ConfigCommand.ROOT + " islandSize 99") == 0 && VicConfig.islandSettings.islandSize == 5, "config command: out of range rejected");
        check(cmd(np, ConfigCommand.ROOT + " islandSize abc") == 0, "config command: non-number rejected");
        check(cmd(np, ConfigCommand.ROOT + " bottomBlockType LAVA") == 0, "config command: bad enum rejected");
        check(cmd(np, ConfigCommand.ROOT + " bottomBlockType secondaryblock") > 0
                && VicConfig.islandSettings.bottomBlockType == VicConfig.BottomBlockType.SECONDARYBLOCK, "config command: enum case-insensitive");
        check(cmd(np, ConfigCommand.ROOT + " spawnChest maybe") == 0, "config command: bad boolean rejected");
        check(cmd(np, ConfigCommand.ROOT + " IslandSize 4") == 0, "config command: key is case-sensitive");
        check(cmd(np, ConfigCommand.ROOT + " startingItems add minecraft:dirt*3") > 0
                && VicConfig.islandSettings.startingItems.length == 1, "config command: list add");
        check(cmd(np, ConfigCommand.ROOT + " startingItems remove 5") == 0, "config command: list remove bad index rejected");
        check(cmd(np, ConfigCommand.ROOT + " startingItems remove 0") > 0 && VicConfig.islandSettings.startingItems.length == 0, "config command: list remove");
        check(cmd(np, ConfigCommand.ROOT + " islandSize") > 0, "config command: get");
        Path file = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(VicConfig.FILE_NAME);
        String text = Files.readString(file);
        check(text.contains("islandSize = 5"), "config command: value saved to the file");
        server.getPlayerList().deop(new NameAndId(np.getGameProfile()));
        // put back defaults
        reset("islandSize", "bottomBlockType", "startingItems");
        ConfigCommand.entries().get("islandSize").save();
    }

    /** Config change takes effect: islandSize via the command, then a new island is wider. */
    private static void behavior(MinecraftServer server) throws Exception {
        ServerLevel level = base(server);
        FakePlayer a = player(server, "behA");
        set("islandSize", 7);
        set("bottomBlockType", VicConfig.BottomBlockType.SECONDARYBLOCK);
        cmd(a, "island create sand");
        BlockPos s = IslandManager.worldPos(IslandManager.getPlayerIsland(a.getUUID()));
        check(is(level, s.offset(3, -3, 3), Blocks.RED_SAND) && level.getBlockState(s.offset(4, -3, 4)).isAir(), "islandSize=7: 7 wide island");
        check(is(level, s.offset(2, -4, 2), Blocks.RED_SANDSTONE), "bottomBlockType=SECONDARYBLOCK: red sandstone bottom");
        reset("islandSize", "bottomBlockType");
        set("commandBlockType", VicConfig.CommandBlockType.IMPULSE);
        set("commandBlockCommand", "say hi");
        FakePlayer b = player(server, "behB");
        cmd(b, "island create grass");
        BlockPos sb = IslandManager.worldPos(IslandManager.getPlayerIsland(b.getUUID()));
        BlockPos cbPos = sb.below(3).offset(VicConfig.commandSettings.commandBlockPos.x, VicConfig.commandSettings.commandBlockPos.y,
                VicConfig.commandSettings.commandBlockPos.z);
        check(is(level, cbPos, Blocks.COMMAND_BLOCK), "commandBlockType: command block placed");
        check(level.getBlockEntity(cbPos) instanceof net.minecraft.world.level.block.entity.CommandBlockEntity be
                && "say hi".equals(be.getCommandBlock().getCommand()), "commandBlockCommand: command set");
        reset("commandBlockType", "commandBlockCommand");
        set("islandSpawnType", "wood");
        FakePlayer c = player(server, "behC");
        cmd(c, "island create");
        check("wood".equals(IslandManager.getPlayerIsland(c.getUUID()).getType()), "islandSpawnType=wood: default type used");
        reset("islandSpawnType");
        set("allowIslandCreation", false);
        FakePlayer d = player(server, "behD");
        check(cmd(d, "island create") == 0 && !IslandManager.playerHasIsland(d.getUUID()), "allowIslandCreation=false: create refused");
        reset("allowIslandCreation");
    }

    private static void custom(MinecraftServer server) throws Exception {
        ServerLevel level = base(server);
        // Build a 5x2x5 test island far away and save it with a spawn_point marker.
        BlockPos o = new BlockPos(-5000, 100, -5000);
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) level.setBlockAndUpdate(o.offset(x, 0, z), Blocks.MOSS_BLOCK.defaultBlockState());
        BlockPos markerRel = new BlockPos(3, 1, 1);
        level.setBlockAndUpdate(o.offset(markerRel), Blocks.STRUCTURE_BLOCK.defaultBlockState()
                .setValue(net.minecraft.world.level.block.StructureBlock.MODE, StructureMode.DATA));
        if (level.getBlockEntity(o.offset(markerRel)) instanceof StructureBlockEntity sbe) {
            sbe.setMode(StructureMode.DATA);
            sbe.setMetaData("spawn_point");
            sbe.setChanged();
        }
        StructureTemplate t = StructureTemplate.createFromWorld(level, o, new net.minecraft.core.Vec3i(5, 2, 5), "", false, List.of());
        Path dir = IslandPlacer.structureDir();
        NbtIo.writeCompressed(t.save(new CompoundTag()), dir.resolve("testisle.nbt"));
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 2; y++)
            level.setBlockAndUpdate(o.offset(x, y, z), Blocks.AIR.defaultBlockState());
        set("customIslands", List.of("testisle", "missingisle"));
        check(IslandManager.getIndexOfIslandType("testisle") >= 0, "custom: island type registered");
        for (var g : IslandManager.islandGenerations) LOG.info("  gen {} offset {}", g.identifier, g.spawnOffset);
        var tt = IslandPlacer.loadTemplate("testisle");
        LOG.info("  template size {} structure blocks {}", tt == null ? null : tt.getSize(),
                tt == null ? null : tt.filterBlocks(BlockPos.ZERO, new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(), Blocks.STRUCTURE_BLOCK).stream().map(i -> i.pos() + " " + i.nbt()).toList());
        FakePlayer a = player(server, "custA");
        check(cmd(a, "island create testisle") > 0, "custom: create succeeds");
        IslandPos ia = IslandManager.getPlayerIsland(a.getUUID());
        BlockPos s = IslandManager.worldPos(ia);
        LOG.info("  custom island {} type {} at {} offset {}", ia.getX() + "," + ia.getY(), ia.getType(), s, IslandManager.getSpawnOffset(ia));
        BlockPos gen = new BlockPos(s.getX() - 2, s.getY(), s.getZ() - 2);
        check(is(level, gen, Blocks.MOSS_BLOCK) && is(level, gen.offset(4, 0, 4), Blocks.MOSS_BLOCK), "custom: structure placed");
        check(level.getBlockState(gen.offset(markerRel)).isAir(), "custom: spawn_point marker removed");
        BlockPos expected = gen.offset(markerRel);
        check(Math.abs(a.getX() - (expected.getX() + 0.5)) < 0.01 && Math.abs(a.getZ() - (expected.getZ() + 0.5)) < 0.01,
                "custom: player spawns at the spawn_point marker (x/z) got " + a.position() + " expected " + expected);
        FakePlayer b = player(server, "custB");
        check(cmd(b, "island create missingisle") > 0 && is(level, IslandManager.worldPos(IslandManager.getPlayerIsland(b.getUUID())).below(2), Blocks.BEDROCK),
                "custom: missing file falls back to a bedrock block");
        reset("customIslands");
    }

    private static void biome(MinecraftServer server) throws Exception {
        ServerLevel level = base(server);
        var plains = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
        check(level.getBiome(new BlockPos(3000, 64, 3000)).is(Biomes.PLAINS), "worldBiome: void overworld is plains by default");
        set("islandBiome", "minecraft:jungle");
        set("islandBiomeRange", 32);
        FakePlayer a = player(server, "biomeA");
        cmd(a, "island create grass");
        BlockPos s = IslandManager.worldPos(IslandManager.getPlayerIsland(a.getUUID()));
        check(level.getBiome(s).is(Biomes.JUNGLE), "islandBiome: island center painted jungle");
        check(level.getBiome(s.offset(12, 0, 12)).is(Biomes.JUNGLE), "islandBiome: painted within range");
        check(level.getBiome(s.offset(40, 0, 40)).is(Biomes.PLAINS), "islandBiome: outside range unchanged");
        reset("islandBiome", "islandBiomeRange");
        // snow island in a hot biome becomes plains (1.12.2)
        set("islandBiome", "minecraft:desert");
        set("islandBiomeRange", 0);
        FakePlayer b = player(server, "biomeB");
        cmd(b, "island create grass");
        BlockPos sb = IslandManager.worldPos(IslandManager.getPlayerIsland(b.getUUID()));
        check(level.getBiome(net.minecraft.core.QuartPos.fromBlock(sb.getX()), net.minecraft.core.QuartPos.fromBlock(sb.getY()),
                net.minecraft.core.QuartPos.fromBlock(sb.getZ())).is(Biomes.DESERT), "islandBiome: range 0 still paints the island column (4x4 biome cell)");
        reset("islandBiome", "islandBiomeRange");
        check(plains != null, "biome registry ok");
    }

    private static void oneChunk(MinecraftServer server) throws Exception {
        FakePlayer a = player(server, "oneA");
        check(cmd(a, "island onechunk") == 0 && !IslandManager.worldOneChunk, "onechunk: disabled by default");
        set("oneChunkCommandAllowed", true);
        check(cmd(a, "island onechunk") > 0 && IslandManager.worldOneChunk, "onechunk: enabled by command");
        ServerLevel level = base(server);
        check(level.getWorldBorder().getSize() == 16 && level.getWorldBorder().getCenterX() == 0, "onechunk: 16-block world border");
        check(cmd(a, "island onechunk") == 0, "onechunk: second run refused");
        check(cmd(a, "island visit visO") == 0, "onechunk: visit refused in one chunk mode");
        check(cmd(a, "island reset") > 0, "onechunk: reset resets the chunk");
        check(is(level, IslandManager.spawnPos().below(3), Blocks.BEDROCK) || !level.getBlockState(IslandManager.spawnPos().below(3)).isAir(),
                "onechunk: spawn island rebuilt after reset");
        reset("oneChunkCommandAllowed");
    }

    private static void dims(MinecraftServer server) {
        for (ResourceKey<Level> key : List.of(Level.OVERWORLD, Level.NETHER, Level.END)) {
            ServerLevel level = server.getLevel(key);
            var gen = level.getChunkSource().getGenerator();
            int solid = 0;
            for (int cx = -2; cx <= 2; cx++) {
                for (int cz = -2; cz <= 2; cz++) {
                    int off = key == Level.END ? 0 : 20;
                    var chunk = level.getChunk(cx + off, cz + off);
                    for (int x = 0; x < 16; x += 2) for (int z = 0; z < 16; z += 2)
                        for (int y = level.getMinY(); y < level.getMaxY(); y += 2)
                            if (!chunk.getBlockState(new BlockPos(x, y, z)).isAir()) solid++;
                }
            }
            LOG.info("DIM {} generator={} biomeSource={} solidSamples={}", key.identifier(), gen.getClass().getSimpleName(),
                    gen.getBiomeSource().getClass().getSimpleName(), solid);
            check(true, "dims: " + key.identifier() + " " + gen.getClass().getSimpleName() + " solid=" + solid);
        }
    }

    private static void dump(MinecraftServer server) {
        LOG.info("DUMP oneChunk={} worldLoaded={} spawned={} islands={}", IslandManager.worldOneChunk, IslandManager.worldLoaded,
                IslandManager.spawnedPlayers.size(), IslandManager.currentIslands.size());
        for (IslandPos p : IslandManager.currentIslands) {
            LOG.info("DUMP island {} {},{} members={} perms={}", p.getType(), p.getX(), p.getY(), p.getPlayerUUIDs(), p.write());
        }
        check(true, "dump");
    }
}
