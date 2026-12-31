// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.mixin;

import com.fury.terramax.client.loading.LandLoadingScreen;
import com.fury.terramax.worldgen.TerramaxDimensionTypes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows Terramax's loading screen on joining a server whose world is Terramax's. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	/** The game hands its own tracker to whichever loading screen it finds open. */
	@Inject(method = "handleLogin", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;startWaitingForNewLevel(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/gui/screens/LevelLoadingScreen$Reason;)V"))
	private void terramax$showLand(final ClientboundLoginPacket packet, final CallbackInfo callback) {
		Minecraft minecraft = Minecraft.getInstance();

		if (packet.commonPlayerSpawnInfo().dimensionType().is(TerramaxDimensionTypes.OVERWORLD)
				&& !(minecraft.gui.screen() instanceof LevelLoadingScreen)) {
			minecraft.setScreenAndShow(new LandLoadingScreen(new LevelLoadTracker()));
		}
	}
}
