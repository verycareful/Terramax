// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import com.fury.terramax.Terramax;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.util.Map;
import java.util.stream.Collectors;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** The colour each biome has on the loading screen's map. */
final class BiomeColours {
	private static final Identifier FILE = Terramax.id("loading/biome_colours.json");

	/** For a biome the file leaves out. */
	private static final int UNKNOWN = 0x70745C;

	private static final int HEXADECIMAL = 16;

	private final Map<String, Integer> colours;

	private BiomeColours(final Map<String, Integer> colours) {
		this.colours = colours;
	}

	static BiomeColours read() {
		try (Reader file = Minecraft.getInstance().getResourceManager().openAsReader(FILE)) {
			return new BiomeColours(JsonParser.parseReader(file).getAsJsonObject().entrySet().stream()
					.collect(Collectors.toMap(Map.Entry::getKey, entry ->
							Integer.parseInt(entry.getValue().getAsString().substring(1), HEXADECIMAL))));
		} catch (IOException | JsonParseException | IllegalStateException | NumberFormatException failure) {
			Terramax.LOGGER.warn("The loading screen's map has no biome colours", failure);

			return new BiomeColours(Map.of());
		}
	}

	int of(final String biome) {
		return colours.getOrDefault(biome, UNKNOWN);
	}
}
