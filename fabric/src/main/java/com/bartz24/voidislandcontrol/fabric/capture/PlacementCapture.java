package com.bartz24.voidislandcontrol.fabric.capture;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Records block changes while a server-side item use on a block is running (placement protection). */
public final class PlacementCapture {
    private static final ThreadLocal<List<Map<BlockPos, BlockState>>> CAPTURES = ThreadLocal.withInitial(ArrayList::new);

    private PlacementCapture() {
    }

    public static void begin(Level level) {
        if (!level.isClientSide()) CAPTURES.get().add(new HashMap<>());
    }

    /** Ends the innermost capture and returns the changed positions with their old states, or null. */
    public static Map<BlockPos, BlockState> end(Level level) {
        if (level.isClientSide()) return null;
        List<Map<BlockPos, BlockState>> stack = CAPTURES.get();
        if (stack.isEmpty()) return null;
        return stack.remove(stack.size() - 1);
    }

    public static void record(Level level, BlockPos pos, BlockState oldState) {
        if (level.isClientSide()) return;
        List<Map<BlockPos, BlockState>> stack = CAPTURES.get();
        if (stack.isEmpty()) return;
        stack.get(stack.size() - 1).putIfAbsent(pos.immutable(), oldState);
    }
}
