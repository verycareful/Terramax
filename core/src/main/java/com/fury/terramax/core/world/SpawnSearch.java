// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

import com.fury.terramax.core.erosion.ErosionSettings;
import com.fury.terramax.core.terrain.TerrainColumn;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Finds where a new player should start: the land and climate they want, nearest the origin.
 *
 * <p>Unless they want something else, that is dry land beside mountains. Most random points lie
 * deep in a plate interior, with gentle ground to every horizon, so an unbiased spawn hides what
 * the world is for.
 */
public final class SpawnSearch {
	/** Blocks between candidates, along a ring and between rings. */
	private static final double STEP_BLOCKS = 256.0;

	/**
	 * How far to look before giving up, from where the wanted climate begins.
	 *
	 * <p>Many times the crust spacing, so reaching it means that the climate has no such land
	 * rather than that the search was unlucky.
	 */
	private static final double MAX_RADIUS_BLOCKS = 200_000.0;

	/** Blocks the ground must stand above the sea, so the spawn is not a beach at the waterline. */
	private static final double MIN_ABOVE_SEA = 2.0;

	/** Blocks around the start whose ground is needed before the game begins. */
	private static final double START_BLOCKS = 128.0;

	private final TerramaxWorld world;
	private final StartGround ground;

	private SpawnSearch(final TerramaxWorld world) {
		this.world = world;
		this.ground = new StartGround(world);
	}

	/**
	 * @param distance blocks from the origin
	 * @param wanted   what was asked for
	 * @param found    what the place is, which differs where nothing like the wish was found
	 */
	public record Spawn(
			double worldX, double worldZ, double distance, TerrainColumn column,
			StartChoice wanted, StartChoice found) {
		public boolean hasClimate() {
			return wanted.climate() == found.climate();
		}

		public boolean hasLand(final long seed) {
			return wanted.land().in(seed) == found.land();
		}
	}

	/**
	 * The nearest place that fits the choice, else one that fits its climate, else the usual start.
	 * Empty if the world has none of them within the limit.
	 */
	public static Optional<Spawn> find(final TerramaxWorld world, final StartChoice choice) {
		world.watch().searching(true);

		try {
			return new SpawnSearch(world).firstOf(choice);
		} finally {
			world.watch().searching(false);
		}
	}

	private Optional<Spawn> firstOf(final StartChoice choice) {
		List<StartChoice> attempts = choice.attempts(world.seed());

		for (StartChoice attempt : attempts) {
			Optional<Spawn> found = nearest(attempt, choice);

			if (found.isPresent()) {
				return found;
			}
		}

		return Optional.empty();
	}

	private Optional<Spawn> nearest(final StartChoice attempt, final StartChoice wanted) {
		OptionalDouble start = nearestLatitude(attempt.climate());

		if (start.isEmpty()) {
			return Optional.empty();
		}

		double middleZ = start.getAsDouble();
		int rings = (int) (MAX_RADIUS_BLOCKS / STEP_BLOCKS);

		for (int ring = 0; ring <= rings; ring++) {
			double radius = ring * STEP_BLOCKS;
			int points = Math.max(1, (int) Math.ceil(2.0 * Math.PI * radius / STEP_BLOCKS));

			for (int i = 0; i < points; i++) {
				double angle = 2.0 * Math.PI * i / points;
				double x = Math.rint(radius * Math.cos(angle));
				double z = middleZ + Math.rint(radius * Math.sin(angle));

				if (!hasClimate(attempt.climate(), x, z) || !ground.is(attempt.land(), x, z)) {
					continue;
				}

				Optional<TerrainColumn> column = solvedGround(attempt.land(), x, z);

				if (column.isPresent()) {
					return Optional.of(new Spawn(x, z, Math.hypot(x, z), column.get(), wanted, attempt));
				}
			}
		}

		return Optional.empty();
	}

	/** The ground of a place that looks right before erosion, or empty if it does not hold up after it. */
	private Optional<TerrainColumn> solvedGround(final StartLand land, final double x, final double z) {
		world.watch().lookAt(x, z);
		world.watch().expect(riverAreasAround(x, z), world.terrain().windowsAround(x, z, START_BLOCKS));

		// The rough ground settles most candidates. The finished ground, which is far
		// slower to solve, is asked only about a place that already looks right.
		if (!fits(land, world.roughTerrain().columnAt(x, z)) || !ground.isStill(land, x, z)) {
			return Optional.empty();
		}

		return Optional.of(world.terrain().columnAt(x, z)).filter(column -> fits(land, column));
	}

	private boolean fits(final StartLand land, final TerrainColumn column) {
		return isDryLand(column) && ground.isLowEnough(land, column.surface());
	}

	/** The Z nearest to the origin with this climate at sea level, or empty if the world has none. */
	private OptionalDouble nearestLatitude(final StartClimate climate) {
		double farthest = 2.0 * world.settings().climate().bandHeightBlocks();

		for (double far = 0.0; far <= farthest; far += STEP_BLOCKS) {
			if (hasClimate(climate, 0.0, far)) {
				return OptionalDouble.of(far);
			}

			if (hasClimate(climate, 0.0, -far)) {
				return OptionalDouble.of(-far);
			}
		}

		return OptionalDouble.empty();
	}

	private boolean hasClimate(final StartClimate climate, final double x, final double z) {
		return climate == StartClimate.ANY
				|| climate.includes(world.temperature().at(x, z, world.tectonic().seaLevel()));
	}

	/** River areas that judging a candidate by its rough ground takes. */
	private int riverAreasAround(final double x, final double z) {
		ErosionSettings.Window rough = world.settings().erosion().rough();
		double spacing = rough.spacing();
		double reach = spacing + rough.fineMargin() + rough.wideMargin();
		double west = Math.floor(x / spacing) * spacing;
		double north = Math.floor(z / spacing) * spacing;

		return world.drainage().areasWithin(
				west - reach, north - reach, west + spacing + reach, north + spacing + reach);
	}

	private boolean isDryLand(final TerrainColumn column) {
		return column.isDry()
				&& column.surface() >= world.tectonic().seaLevel() + MIN_ABOVE_SEA;
	}
}
