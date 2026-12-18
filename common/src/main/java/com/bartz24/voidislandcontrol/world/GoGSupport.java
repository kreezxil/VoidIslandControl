package com.bartz24.voidislandcontrol.world;

import com.bartz24.voidislandcontrol.api.IslandManager;
import com.bartz24.voidislandcontrol.api.IslandPos;
import com.bartz24.voidislandcontrol.config.VicConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import com.bartz24.voidislandcontrol.platform.Platforms;

/**
 * Garden of Glass island without a hard Botania dependency (1.20.1 design, kept by the owner's decision).
 * If Botania is installed, livingrock, pebbles and the water bowl are used by id.
 */
public final class GoGSupport {
    /** Flip to true to offer the gog island only when Botania is installed (1.12.2 behavior). */
    public static final boolean REQUIRE_BOTANIA = false;

    private GoGSupport() {
    }

    public static boolean enabled() {
        if (!VicConfig.islandSettings.gogSettings.enableGoGIsland) return false;
        return !REQUIRE_BOTANIA || Platforms.get().isModLoaded("botania");
    }

    public static void spawn(ServerLevel level, BlockPos spawn) {
        BlockState rock = IslandPlacer.block("botania:livingrock", Blocks.STONE.defaultBlockState());
        BlockPos center = spawn.below(3);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                level.setBlock(center.offset(x, 0, z), rock, Block.UPDATE_CLIENTS);
            }
        }
        level.setBlockAndUpdate(center.above(), Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(center.north().above(), Blocks.LAVA.defaultBlockState());
        level.setBlockAndUpdate(center.south().above(), Blocks.OAK_SAPLING.defaultBlockState());
    }

    public static InteractionResult onSneakEmpty(ServerPlayer player, BlockPos pos) {
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        IslandPos island = IslandManager.getPlayerIsland(player.getUUID());
        if (island == null || !"gog".equals(island.getType())) return InteractionResult.PASS;
        if (!nearIsland(player, island)) return InteractionResult.PASS;
        ServerLevel level = player.level();
        Block block = level.getBlockState(pos).getBlock();
        if (block != Blocks.GRASS_BLOCK && block != Blocks.DIRT && block != Blocks.DIRT_PATH && block != Blocks.FARMLAND
                && !is(block, "botania:infused_grass") && !is(block, "botania:dry_grass")) {
            return InteractionResult.PASS;
        }
        Item pebble = item("botania:pebble");
        if (pebble == null) return InteractionResult.PASS;
        if (level.getRandom().nextFloat() < 0.8F) {
            player.spawnAtLocation(level, new ItemStack(pebble));
            SoundEvents.GRASS.breakSound().ifPresent(sound -> level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.4F, 1.0F));
        }
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult onBowlWater(ServerPlayer player, BlockPos pos) {
        if (!player.getMainHandItem().is(Items.BOWL)) return InteractionResult.PASS;
        IslandPos island = IslandManager.getPlayerIsland(player.getUUID());
        if (island == null || !"gog".equals(island.getType())) return InteractionResult.PASS;
        if (!nearIsland(player, island)) return InteractionResult.PASS;
        if (!player.level().getFluidState(pos).is(Fluids.WATER) && !player.level().getFluidState(pos.relative(net.minecraft.core.Direction.UP)).is(Fluids.WATER)) {
            return InteractionResult.PASS;
        }
        Item bowl = item("botania:water_bowl");
        if (bowl == null) return InteractionResult.PASS;
        player.getMainHandItem().shrink(1);
        player.getInventory().placeItemBackInInventory(new ItemStack(bowl), net.minecraft.util.Prediction.SERVER_ONLY);
        return InteractionResult.SUCCESS;
    }

    private static boolean nearIsland(ServerPlayer player, IslandPos island) {
        int dist = VicConfig.islandSettings.islandDistance;
        double dx = player.getX() - island.getX() * dist;
        double dz = player.getZ() - island.getY() * dist;
        return Math.abs(dx) < VicConfig.islandSettings.protectionBuildRange
                && Math.abs(dz) < VicConfig.islandSettings.protectionBuildRange;
    }

    private static boolean is(Block block, String id) {
        return id.equals(String.valueOf(BuiltInRegistries.BLOCK.getKey(block)));
    }

    private static Item item(String id) {
        Identifier rl = Identifier.tryParse(id);
        if (rl == null) return null;
        Item item = BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
        return item == null || item == Items.AIR ? null : item;
    }
}
