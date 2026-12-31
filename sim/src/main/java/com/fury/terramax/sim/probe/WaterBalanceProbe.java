// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.sim.probe;

import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.sim.TerrainModel;
import com.fury.terramax.sim.WorldBounds;

/**
 * The units precipitation and evaporation actually come in, and how much rain runs off.
 *
 * <p>Saturation is 1.0 at the 15 degree reference and exponential
 * from there, while precipitation runs in hundredths. They are not comparable and
 * the factor between them has to be measured, not assumed.
 *
 * <p>Calibrated against a real number: over Earth's land, roughly 35 percent of
 * precipitation becomes runoff and the rest returns to the air. That is the figure
 * the potential-evaporation scale is chosen to reproduce.
 */
public final class WaterBalanceProbe implements Probe {
	private static final int GRID = 60;
	private static final double SPAN = 400_000.0;

	@Override
	public String name() {
		return "water-balance";
	}

	@Override
	public String description() {
		return "rain, evaporation and the share of rain that runs off";
	}

	@Override
	public ProbeResult run(final TerrainModel model, final ProbeContext context) {
		TerrainModel.Snapshot world = model.snapshot();
		MoistureField moisture = world.moisture().gating();
		HeightField terrain = world.coarse();
		ProbeResult.Builder out = ProbeResult.titled("");

		double step = SPAN / GRID;

		double totalRain = 0.0;
		double totalDeficit = 0.0;
		double maxRain = 0.0;
		double maxDeficit = 0.0;
		int land = 0;

		for (int iz = 0; iz < GRID; iz++) {
			for (int ix = 0; ix < GRID; ix++) {
				double worldX = -SPAN * 0.5 + (ix + 0.5) * step;
				double worldZ = -SPAN * 0.5 + (iz + 0.5) * step;

				if (terrain.heightAt(worldX, worldZ) <= WorldBounds.SEA_LEVEL) {
					continue;
				}

				land++;

				var air = moisture.at(worldX, worldZ);
				double deficit = air.saturation() * (1.0 - air.humidity());

				totalRain += air.precipitation();
				totalDeficit += deficit;
				maxRain = Math.max(maxRain, air.precipitation());
				maxDeficit = Math.max(maxDeficit, deficit);
			}
		}

		if (land == 0) {
			return out.row("no land here").build();
		}

		double meanRain = totalRain / land;
		double meanDeficit = totalDeficit / land;

		out.row("WATER BALANCE, over %,d land samples", land);
		out.row("    precipitation      mean %.5f, max %.5f", meanRain, maxRain);
		out.row("    vapour deficit     mean %.5f, max %.5f", meanDeficit, maxDeficit);
		out.row("    ratio deficit/rain %.1fx", meanDeficit / meanRain);

		// Turc-Pike: E = P / sqrt(1 + (P/PET)^2). Water-limited where PET dominates,
		// energy-limited where rain does, with no discontinuity between the two.
		for (double scale : new double[] {0.005, 0.01, 0.02, 0.04, 0.08}) {
			double runoff = 0.0;
			double rain = 0.0;
			int producing = 0;

			for (int iz = 0; iz < GRID; iz++) {
				for (int ix = 0; ix < GRID; ix++) {
					double worldX = -SPAN * 0.5 + (ix + 0.5) * step;
					double worldZ = -SPAN * 0.5 + (iz + 0.5) * step;

					if (terrain.heightAt(worldX, worldZ) <= WorldBounds.SEA_LEVEL) {
						continue;
					}

					var air = moisture.at(worldX, worldZ);
					double potential = scale * air.saturation() * (1.0 - air.humidity());
					double p = air.precipitation();
					double evaporated = potential <= 0.0 ? 0.0
							: p / Math.sqrt(1.0 + (p / potential) * (p / potential));

					rain += p;
					runoff += p - evaporated;

					if (p - evaporated > p * 0.05) {
						producing++;
					}
				}
			}

			out.row("    PET scale %.3f  ->  runoff %.1f%% of rain, "
					+ "%.0f%% of land producing   [Earth: 35%%]",
					scale, 100.0 * runoff / rain, 100.0 * producing / land);
		}

		return out.build();
	}
}
