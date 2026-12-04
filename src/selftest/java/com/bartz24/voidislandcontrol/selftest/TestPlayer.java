package com.bartz24.voidislandcontrol.selftest;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.level.portal.TeleportTransition;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Fake player whose same-dimension teleports move it (NeoForge's fake net handler ignores teleports). */
public class TestPlayer extends FakePlayer {
    public TestPlayer(ServerLevel level, GameProfile profile) {
        super(level, profile);
    }

    @Override
    public ServerPlayer teleport(TeleportTransition transition) {
        if (transition.newLevel() == this.level()) {
            this.teleportSetPosition(PositionMoveRotation.of(transition), transition.relatives());
            transition.postTeleportTransition().onTransition(this);
            return this;
        }
        return super.teleport(transition);
    }
}
