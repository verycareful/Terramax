// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.RiverSample;

/**
 * How high caves may reach. They break through the ground only in the patches of {@link CaveMouths},
 * and there only where it is gentle and dry. Elsewhere a roof of rock stays over them.
 */
final class CaveCeiling {
	/** Least rock between a cave and the lowest ground near it, where it may not open. */
	private static final double ROOF = 10.0;

	/** Blocks around a place in which water or a drop keeps caves shut. */
	private static final double REACH = 12.0;

	/** Rises per block up to which caves may open freely, and from which on they stay shut. */
	private static final double GENTLE = 0.35;
	private static final double STEEP = 0.7;

	/** Blocks above the highest ground near that the ceiling lies where caves open freely. */
	private static final double CLEARANCE = 8.0;

	private static final int DIRECTIONS = 8;
	private static final int RINGS = 2;

	private CaveCeiling() {
	}

	/** The ceiling at a place, in blocks above the sea. */
	static double at(
			final TerrainHeight terrain, final DrainageMap drainage, final CaveMouths mouths,
			final double seaLevel, final double worldX, final double worldZ) {
		RiverSample river = terrain.riversBeside(worldX, worldZ).at(worldX, worldZ);
		double lowest = terrain.heightAt(worldX, worldZ);
		double highest = lowest;
		boolean wet = isWet(drainage, seaLevel, worldX, worldZ, lowest);

		// The points around may miss a narrow river.
		if (river.edge() < REACH) {
			wet = true;
			lowest = Math.min(lowest, river.level());
		}

		for (int i = 0; i < DIRECTIONS * RINGS; i++) {
			double angle = 2.0 * Math.PI * i / DIRECTIONS;
			double away = REACH * (1 + i / DIRECTIONS) / RINGS;
			double x = worldX + away * Math.cos(angle);
			double z = worldZ + away * Math.sin(angle);
			double height = terrain.heightAt(x, z);
			lowest = Math.min(lowest, height);
			highest = Math.max(highest, height);
			wet = wet || isWet(drainage, seaLevel, x, z, height);
		}

		double shut = lowest - ROOF;

		if (wet) {
			return shut;
		}

		double slope = (highest - lowest) / (2.0 * REACH);
		double gentle = Math.clamp((STEEP - slope) / (STEEP - GENTLE), 0.0, 1.0);
		double open = gentle * mouths.openness(worldX, worldZ);

		return shut + open * (highest + CLEARANCE - shut);
	}

	/** Whether a lake or the sea stands here. */
	private static boolean isWet(
			final DrainageMap drainage, final double seaLevel, final double x, final double z, final double height) {
		return height < drainage.lakeSurfaceAt(x, z) || height < seaLevel && !drainage.isCutOff(x, z);
	}
}
