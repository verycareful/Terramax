// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.biome;

import com.fury.terramax.core.climate.RainBand;
import com.fury.terramax.core.climate.TemperatureBand;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** The biome of every {@link Place} in every climate, read from {@code biomes.txt}. */
public final class BiomeTable {
	/** Stands in the table for the biome of the land around. */
	static final String SURFACE = "surface";

	private static final String FILE = "biomes.txt";
	private static final String NO_VARIANT = "-";
	private static final String ANY_RAIN = "any";
	private static final int COLUMNS = 5;

	private static final BiomeTable STANDARD = read();

	private final Row[][][] rows =
			new Row[Place.values().length][TemperatureBand.values().length][RainBand.values().length];

	/**
	 * @param biome   the usual biome
	 * @param variant what lies there in rare patches, the same as the biome where nothing does
	 */
	record Row(String biome, String variant) {
	}

	private BiomeTable(final List<String> lines) {
		for (String line : lines) {
			if (!line.isBlank() && !line.startsWith("#")) {
				add(line);
			}
		}

		for (Place place : Place.values()) {
			for (TemperatureBand temperature : TemperatureBand.values()) {
				for (RainBand rain : RainBand.values()) {
					if (at(place, temperature, rain) == null) {
						throw new IllegalStateException(
								FILE + " has no biome for " + place + ", " + temperature + ", " + rain);
					}
				}
			}
		}
	}

	public static BiomeTable standard() {
		return STANDARD;
	}

	/** Every biome that can lie anywhere. */
	public Set<String> biomes() {
		Set<String> names = new TreeSet<>();

		for (Row[][] place : rows) {
			for (Row[] temperature : place) {
				for (Row row : temperature) {
					names.add(row.biome());
					names.add(row.variant());
				}
			}
		}

		names.remove(SURFACE);

		return names;
	}

	Row at(final Place place, final TemperatureBand temperature, final RainBand rain) {
		return rows[place.ordinal()][temperature.ordinal()][rain.ordinal()];
	}

	private void add(final String line) {
		String[] words = line.split(" ");

		if (words.length != COLUMNS) {
			throw new IllegalStateException("Not a row of " + FILE + ": " + line);
		}

		Row row = new Row(words[3], words[4].equals(NO_VARIANT) ? words[3] : words[4]);
		Row[] climates = rows[Place.named(words[0]).ordinal()]
				[TemperatureBand.valueOf(words[1].toUpperCase(Locale.ROOT)).ordinal()];

		for (RainBand rain : RainBand.values()) {
			if (words[2].equals(ANY_RAIN) || words[2].equals(rain.name().toLowerCase(Locale.ROOT))) {
				climates[rain.ordinal()] = row;
			}
		}
	}

	private static BiomeTable read() {
		try (InputStream file = BiomeTable.class.getResourceAsStream(FILE)) {
			if (file == null) {
				throw new IllegalStateException(FILE + " is missing");
			}

			return new BiomeTable(new String(file.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
