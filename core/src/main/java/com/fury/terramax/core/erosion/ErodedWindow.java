// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.util.SolvedFiles;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** One solved square of ground. Safe to share between threads. */
public final class ErodedWindow {
	private final KeptHeights heights;
	private final KeptDebris debris;
	private final ExposureGrid exposure;
	private final LakeGrid lakes;

	/**
	 * @param debris   null for a window solved without loose ground
	 * @param exposure null for the same windows
	 * @param lakes    lakes nearby, whose rims stay whole
	 */
	ErodedWindow(
			final KeptHeights heights, final KeptDebris debris, final ExposureGrid exposure,
			final LakeGrid lakes) {
		this.heights = heights;
		this.debris = debris;
		this.exposure = exposure;
		this.lakes = lakes;
	}

	/** How windows of this world are kept in files. */
	public static SolvedFiles.Format<ErodedWindow> format(final long seed) {
		return new SolvedFiles.Format<>() {
			@Override
			public String suffix() {
				return "window";
			}

			@Override
			public void write(final ErodedWindow window, final DataOutputStream out) throws IOException {
				window.writeTo(out);
			}

			@Override
			public ErodedWindow read(final DataInputStream in) throws IOException {
				return readFrom(in, seed);
			}
		};
	}

	/** Ground height, before rivers cut their beds. The position must lie in the usable square. */
	public double heightAt(final double x, final double z) {
		return SummitEasing.ease(heights.heightAt(x, z));
	}

	/** Lowest the ground may lie here without letting a lake out. */
	double lakeFloorAt(final double x, final double z) {
		return lakes.lowestAt(x, z);
	}

	/** The loose ground here, or none where the window was solved without it. */
	public LooseGround looseAt(final double x, final double z) {
		return debris == null ? LooseGround.NONE : debris.at(x, z);
	}

	Exposure exposureAt(final double x, final double z) {
		return exposure == null ? Exposure.UNKNOWN : exposure.at(x, z);
	}

	/** Writes a window solved in full. {@link #readFrom} gives back the same ground to the last bit. */
	void writeTo(final DataOutputStream out) throws IOException {
		heights.writeTo(out);
		debris.writeTo(out);
		exposure.writeTo(out);
		lakes.writeTo(out);
	}

	static ErodedWindow readFrom(final DataInputStream in, final long seed) throws IOException {
		return new ErodedWindow(
				KeptHeights.readFrom(in, seed), KeptDebris.readFrom(in, seed),
				ExposureGrid.readFrom(in), LakeGrid.readFrom(in));
	}
}
