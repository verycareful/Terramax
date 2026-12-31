// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import com.fury.terramax.pause.LandReadyPayload;
import com.fury.terramax.pause.LandWaitPayload;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Util;

import org.jspecify.annotations.Nullable;

/** Whether the server keeps this player safe at the moment, and the screen that says so. Used by the game's thread. */
public final class LandPause {
	/** A shorter wait shows nothing. */
	private static final long UNNOTICED_MILLIS = 500L;

	/** What the server said last, or null while the player is free. */
	private static @Nullable LandWaitPayload state;
	private static long since;
	private static boolean shown;

	private LandPause() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(LandWaitPayload.TYPE, (payload, context) -> await(payload));
		ClientPlayNetworking.registerGlobalReceiver(LandReadyPayload.TYPE, (payload, context) -> end(context.client()));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> state = null));
		ClientTickEvents.END_CLIENT_TICK.register(LandPause::show);
	}

	public static boolean isHeld() {
		return state != null;
	}

	private static void await(final LandWaitPayload payload) {
		if (state == null) {
			since = Util.getMillis();
			shown = false;
		}

		state = payload;
	}

	private static void end(final Minecraft client) {
		state = null;

		if (client.gui.screen() instanceof LandPauseScreen) {
			client.gui.setScreen(null);
		}
	}

	private static void show(final Minecraft client) {
		Screen screen = client.gui.screen();

		if (state == null) {
			return;
		}

		if (screen instanceof LandPauseScreen open) {
			open.update(state);
		} else if (Util.getMillis() - since >= UNNOTICED_MILLIS
				// The menu stays open for a player who wants to leave, and so does whatever they opened from it.
				&& (screen == null || !shown && !(screen instanceof PauseScreen))) {
			shown = true;
			client.gui.setScreen(new LandPauseScreen(state, since));
		}
	}
}
