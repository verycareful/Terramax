// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.sim.probe;

import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.terrain.UpliftHeight;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.sim.MapView;
import com.fury.terramax.sim.TerrainModel;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * How low and how high the ground goes, over several worlds.
 *
 * <p>The dimension's floor and ceiling are fixed when a world is made, so what they must
 * hold has to be measured rather than guessed.
 *
 * <p>Sweeps the uplift surface, which needs no erosion. A grid steps over the very top of a
 * peak, so the most extreme columns of each world are then climbed to the nearest summit or
 * trench floor. The sea floor is not eroded, so the lowest uplift is the lowest ground.
 * Erosion does move and raise summits, so the finished ground is searched around the
 * highest one, which takes minutes a world.
 *
 * <p>It samples: an extreme between grid columns whose neighbourhood was not among those
 * climbed is missed, and so is a finished summit that stands higher over a lower uplift.
 */
public final class ExtremesProbe implements Probe {
	private static final int DEFAULT_WORLDS = 8;

	private static final int DEFAULT_GRID = 1_000;

	/** Extreme columns climbed from, at each end of each world. */
	private static final int CLIMBS = 24;

	/** How far around the highest uplift to look for the highest finished ground. */
	private static final int SUMMIT_REACH = 512;

	private static final int SUMMIT_STEP = 4;

	private static final String ALL = "all";

	@Override
	public String name() {
		return "extremes";
	}

	@Override
	public String description() {
		return "lowest and highest ground by range type; takes worlds and grid, default "
				+ DEFAULT_WORLDS + " " + DEFAULT_GRID;
	}

	/** One swept column. */
	private record Column(double x, double z, double height) {
	}

	@Override
	public ProbeResult run(final TerrainModel model, final ProbeContext context) {
		int worlds = context.has(0) ? context.intArg(0) : DEFAULT_WORLDS;
		int grid = context.has(1) ? context.intArg(1) : DEFAULT_GRID;
		MapView view = context.view();
		double step = view.spanBlocks() / grid;

		Sweep total = new Sweep();
		ProbeResult.Builder out = ProbeResult.titled(String.format(
				"EXTREMES, %d worlds from seed %d, %,d columns each, %,.0f blocks apart",
				worlds, model.seed(), (long) grid * grid, step));

		out.row("  climbed from the %d most extreme columns at each end", CLIMBS);
		out.row("  %6s %10s   %-24s %10s %10s   %s",
				"seed", "lowest", "at", "highest", "finished", "at");

		for (int i = 0; i < worlds; i++) {
			TerramaxWorld world = TerramaxWorld.create(model.seed() + i, model.settings());
			Sweep sweep = sweep(world.uplift(), view, grid, step);
			Column low = climb(world, sweep.lowest, step, -1);
			Column high = climb(world, sweep.highest, step, 1);

			out.row("  %6d %10.1f   %-24s %10.1f %10.1f   %s", world.seed(),
					low.height(), at(low), high.height(), finishedSummit(world, high), at(high));
			total.merge(sweep);
		}

		out.blank();
		out.row("  swept columns, before climbing: uplift, then the tectonic layer alone");
		out.row("  %-22s %7s %8s %8s %8s %8s %8s   %8s %8s",
				"class", "share", "min", "p0.01", "median", "p99.99", "max", "tec min", "tec max");
		total.classes.forEach((name, heights) -> out.row(
				"  %-22s %6.1f%% %8.1f %8.0f %8.0f %8.0f %8.1f   %8.1f %8.1f",
				name, 100.0 * heights.count / total.classes.get(ALL).count,
				heights.min, heights.quantile(0.0001), heights.quantile(0.5),
				heights.quantile(0.9999), heights.max,
				heights.tectonicMin, heights.tectonicMax));

		return out.blank().build();
	}

	private static String at(final Column column) {
		return String.format("%.0f, %.0f", column.x(), column.z());
	}

	private static Sweep sweep(
			final UpliftHeight uplift, final MapView view, final int grid, final double step) {
		double originX = view.centreX() - view.spanBlocks() * 0.5;
		double originZ = view.centreZ() - view.spanBlocks() * 0.5;

		return IntStream.range(0, grid).parallel().mapToObj(iz -> {
			Sweep row = new Sweep();
			double z = originZ + iz * step;

			for (int ix = 0; ix < grid; ix++) {
				double x = originX + ix * step;
				row.add(x, z, uplift.sample(x, z));
			}

			return row;
		}).collect(Sweep::new, Sweep::merge, Sweep::merge);
	}

	/**
	 * Walks from each start to the local extreme, halving the stride when stuck.
	 *
	 * @param sign 1 to climb, -1 to descend
	 */
	private static Column climb(
			final TerramaxWorld world, final List<Column> starts, final double stride,
			final int sign) {
		return starts.parallelStream()
				.map(start -> climbFrom(world.uplift(), start, stride, sign))
				.max(Comparator.comparingDouble(column -> sign * column.height()))
				.orElseThrow();
	}

	/** Highest eroded ground around a summit of the uplift. */
	private static double finishedSummit(final TerramaxWorld world, final Column summit) {
		int steps = 2 * SUMMIT_REACH / SUMMIT_STEP;

		return IntStream.rangeClosed(0, steps).parallel().mapToDouble(iz ->
				IntStream.rangeClosed(0, steps).mapToDouble(ix -> world.terrain().heightAt(
						summit.x() - SUMMIT_REACH + ix * SUMMIT_STEP,
						summit.z() - SUMMIT_REACH + iz * SUMMIT_STEP)).max().orElseThrow())
				.max().orElseThrow();
	}

	private static Column climbFrom(
			final HeightField field, final Column start, final double stride, final int sign) {
		Column here = start;

		for (double step = stride * 0.5; step >= 1.0;) {
			Column next = here;

			for (int dz = -1; dz <= 1; dz++) {
				for (int dx = -1; dx <= 1; dx++) {
					double x = here.x() + dx * step;
					double z = here.z() + dz * step;
					double height = field.heightAt(x, z);

					if (sign * height > sign * next.height()) {
						next = new Column(x, z, height);
					}
				}
			}

			if (next == here) {
				step *= 0.5;
			}

			here = next;
		}

		return here;
	}

	/** Heights by margin class, with the most extreme columns kept for climbing. */
	private static final class Sweep {
		private final Map<String, Heights> classes = new TreeMap<>();
		private List<Column> lowest = List.of();
		private List<Column> highest = List.of();
		private final List<Column> row = new java.util.ArrayList<>();

		void add(final double x, final double z, final UpliftHeight.Sample sample) {
			double tectonic = sample.tectonic().height();

			heights(ALL).add(sample.height(), tectonic);
			heights(Probes.marginClass(sample.tectonic())).add(sample.height(), tectonic);
			row.add(new Column(x, z, sample.height()));
		}

		private Heights heights(final String name) {
			return classes.computeIfAbsent(name, key -> new Heights());
		}

		void merge(final Sweep other) {
			other.classes.forEach((name, heights) -> heights(name).merge(heights));

			Comparator<Column> byHeight = Comparator.comparingDouble(Column::height);

			lowest = keep(byHeight, lowest, other.lowest, other.row);
			highest = keep(byHeight.reversed(), highest, other.highest, other.row);
		}

		private static List<Column> keep(
				final Comparator<Column> order,
				final List<Column> kept, final List<Column> theirs, final List<Column> row) {
			return java.util.stream.Stream.of(kept, theirs, row)
					.flatMap(List::stream).sorted(order).limit(CLIMBS).toList();
		}
	}

	/** A histogram at one-block bins, so quantiles need no stored samples. */
	private static final class Heights {
		private static final int LOWEST_BIN = -4_096;
		private static final int BINS = 8_192;

		private final long[] bins = new long[BINS];
		private long count;
		private double min = Double.POSITIVE_INFINITY;
		private double max = Double.NEGATIVE_INFINITY;
		private double tectonicMin = Double.POSITIVE_INFINITY;
		private double tectonicMax = Double.NEGATIVE_INFINITY;

		void add(final double height, final double tectonic) {
			bins[Math.clamp((int) Math.floor(height) - LOWEST_BIN, 0, BINS - 1)]++;
			count++;
			min = Math.min(min, height);
			max = Math.max(max, height);
			tectonicMin = Math.min(tectonicMin, tectonic);
			tectonicMax = Math.max(tectonicMax, tectonic);
		}

		void merge(final Heights other) {
			for (int i = 0; i < BINS; i++) {
				bins[i] += other.bins[i];
			}

			count += other.count;
			min = Math.min(min, other.min);
			max = Math.max(max, other.max);
			tectonicMin = Math.min(tectonicMin, other.tectonicMin);
			tectonicMax = Math.max(tectonicMax, other.tectonicMax);
		}

		double quantile(final double fraction) {
			long wanted = (long) (fraction * (count - 1));
			long seen = 0;

			for (int i = 0; i < BINS; i++) {
				seen += bins[i];

				if (seen > wanted) {
					return i + LOWEST_BIN;
				}
			}

			return max;
		}
	}
}
