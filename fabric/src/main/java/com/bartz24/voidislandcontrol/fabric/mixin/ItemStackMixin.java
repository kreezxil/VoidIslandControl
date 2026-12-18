package com.bartz24.voidislandcontrol.fabric.mixin;

import com.bartz24.voidislandcontrol.logic.Protection;
import com.bartz24.voidislandcontrol.fabric.capture.PlacementCapture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Block placement protection. Mirrors NeoForge's placement event: on the server, the block changes made by
 * using an item on a block are recorded, and if the player may not place at any changed position, the changes
 * are undone and the item changes restored.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "useOn", at = @At("HEAD"))
    private void vic$beforeUseOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        PlacementCapture.begin(context.getLevel());
    }

    @Inject(method = "useOn", at = @At("RETURN"), cancellable = true)
    private void vic$afterUseOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        Level level = context.getLevel();
        if (level.isClientSide()) return;
        Map<BlockPos, BlockState> changed = PlacementCapture.end(level);
        if (changed == null) return;
        InteractionResult ret = cir.getReturnValue();
        if (changed.isEmpty() || ret == null || !ret.consumesAction()) return;
        Player player = context.getPlayer();
        if (!(player instanceof ServerPlayer sp)) return;
        boolean deny = false;
        for (BlockPos pos : changed.keySet()) {
            if (Protection.denyPlace(sp, pos)) { deny = true; break; }
        }
        if (!deny) return;
        List<BlockPos> positions = new ArrayList<>(changed.keySet());
        for (int i = positions.size() - 1; i >= 0; i--) {
            BlockPos pos = positions.get(i);
            level.setBlock(pos, changed.get(pos), 3);
        }
        cir.setReturnValue(InteractionResult.FAIL);
    }
}
