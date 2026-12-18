package com.bartz24.voidislandcontrol.fabric.mixin;

import com.bartz24.voidislandcontrol.logic.Protection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item pickup protection (NeoForge's ItemEntityPickupEvent.Pre). */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void vic$beforePickup(Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer sp && Protection.denyPickup(sp, (ItemEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
