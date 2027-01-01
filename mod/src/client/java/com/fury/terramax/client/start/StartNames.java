// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.start;

import com.fury.terramax.core.world.SpawnSearch;
import com.fury.terramax.core.world.StartChoice;
import com.fury.terramax.core.world.StartClimate;
import com.fury.terramax.core.world.StartLand;

import java.util.Locale;
import java.util.Optional;

import net.minecraft.network.chat.Component;

/** What the choices of where to start are called, and what is said of the start that was found. */
public final class StartNames {
	private static final String KEY = "terramax.start.";
	private static final double BLOCKS_PER_KILOMETRE = 1_000.0;

	private StartNames() {
	}

	static Component of(final StartClimate climate) {
		return Component.translatable(keyOf(climate));
	}

	static Component of(final StartLand land) {
		return Component.translatable(keyOf(land));
	}

	static Component about(final StartClimate climate) {
		return Component.translatable(keyOf(climate) + ".about");
	}

	static Component about(final StartLand land) {
		return Component.translatable(keyOf(land) + ".about");
	}

	private static String keyOf(final StartClimate climate) {
		return KEY + "climate." + climate.name().toLowerCase(Locale.ROOT);
	}

	private static String keyOf(final StartLand land) {
		return KEY + "land." + land.name().toLowerCase(Locale.ROOT);
	}

	/** How far out the start is and whether it is what was asked for. Empty for the usual start. */
	public static Optional<Component> newsOf(final SpawnSearch.Spawn start, final long seed) {
		if (start.wanted().equals(StartChoice.DEFAULT)) {
			return Optional.empty();
		}

		String key = start.hasClimate() ? start.hasLand(seed) ? "found" : "other_land" : "usual";

		return Optional.of(Component.translatable(KEY + key,
				String.format(Locale.ROOT, "%,.0f", start.distance() / BLOCKS_PER_KILOMETRE)));
	}
}
