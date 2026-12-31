// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.sim.probe;

import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.RiverArea;
import com.fury.terramax.sim.MapView;
import com.fury.terramax.sim.TerrainModel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Whether the areas rivers are solved in agree with each other, and how far each had to look.
 *
 * <p>Neighbouring areas both hold a strip along their border. A river described differently on
 * the two sides would show in the world as a step along a straight line, so nothing but 0
 * differences will do. The margins say what an area costs.
 */
public final class RiverAreasProbe implements Probe {
	private static final double BLOCKS_PER_KM = 1_000.0;

	/** Pairs of neighbours whose finished rivers are compared. Each takes seconds. */
	private static final int RIVER_PAIRS = 6;

	@Override
	public String name() {
		return "river-areas";
	}

	@Override
	public String description() {
		return "whether neighbouring river areas agree, and how far each had to look";
	}

	@Override
	public ProbeResult run(final TerrainModel model, final ProbeContext context) {
		DrainageMap drainage = model.snapshot().drainage();
		MapView view = context.view();
		double side = drainage.settings().areaBlocks();
		int across = Math.max(2, (int) Math.ceil(view.spanBlocks() / side));
		double firstX = view.centreX() - (across - 1) * side * 0.5;
		double firstZ = view.centreZ() - (across - 1) * side * 0.5;

		RiverArea[] areas = IntStream.range(0, across * across).parallel()
				.mapToObj(a -> drainage.areaAt(firstX + a % across * side, firstZ + a / across * side))
				.toArray(RiverArea[]::new);

		List<RiverArea[]> pairs = new ArrayList<>();
		int shared = 0;
		int different = 0;
		int unsettled = 0;
		int rising = 0;
		Map<Double, Integer> margins = new TreeMap<>();

		for (int a = 0; a < areas.length; a++) {
			margins.merge(areas[a].marginBlocks() / BLOCKS_PER_KM, 1, Integer::sum);
			unsettled += areas[a].settled() ? 0 : 1;
			rising += areas[a].risingCells();

			for (int next : new int[] {a % across < across - 1 ? a + 1 : a, a + across}) {
				if (next != a && next < areas.length) {
					RiverArea.Comparison seen = areas[a].compare(areas[next]);
					shared += seen.shared();
					different += seen.different();
					pairs.add(new RiverArea[] {areas[a], areas[next]});
				}
			}
		}

		int step = Math.max(1, pairs.size() / RIVER_PAIRS);
		int points = 0;
		int apart = 0;
		int compared = 0;

		for (int p = 0; p < pairs.size() && compared < RIVER_PAIRS; p += step) {
			RiverArea.Comparison seen = drainage.compareRivers(pairs.get(p)[0], pairs.get(p)[1]);
			points += seen.shared();
			apart += seen.different();
			compared++;
		}

		return ProbeResult.titled("")
				.row("RIVER AREAS, %d of %,.0f km", areas.length, side / BLOCKS_PER_KM)
				.row("  neighbours disagree    %,d of %,d shared cells and channels%s",
						different, shared, different == 0 ? "" : "   *** SEAM")
				.row("  finished rivers differ %,d of %,d shared points, %d of %d pairs compared%s",
						apart, points, compared, pairs.size(), apart == 0 ? "" : "   *** SEAM")
				.row("  water rising           %,d cells%s", rising, rising == 0 ? "" : "   *** DEFECT")
				.row("  looked past their edge %s", margins.entrySet().stream()
						.map(m -> String.format("%,.0f km: %d", m.getKey(), m.getValue()))
						.collect(Collectors.joining(", ")))
				.row("  rivers cut off         %d areas%s", unsettled,
						unsettled == 0 ? "" : "   *** THEIR NEIGHBOURS MAY DISAGREE")
				.build();
	}
}
