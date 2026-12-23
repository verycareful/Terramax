package com.fury.terramax.core.erosion;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** One solved square of ground. Safe to share between threads. */
public final class ErodedWindow {
	private final KeptHeights heights;
	private final KeptDebris debris;
	private final ExposureGrid exposure;
	private final DrownedMouths mouths;

	/**
	 * @param debris   null for a window solved without loose ground
	 * @param exposure null for the same windows
	 */
	ErodedWindow(
			final KeptHeights heights, final KeptDebris debris, final ExposureGrid exposure,
			final DrownedMouths mouths) {
		this.heights = heights;
		this.debris = debris;
		this.exposure = exposure;
		this.mouths = mouths;
	}

	/** Ground height. The position must lie in the usable square. */
	public double heightAt(final double x, final double z) {
		return mouths.lower(SummitEasing.ease(heights.heightAt(x, z)), x, z);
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
		mouths.writeTo(out);
	}

	static ErodedWindow readFrom(final DataInputStream in, final long seed) throws IOException {
		return new ErodedWindow(
				KeptHeights.readFrom(in, seed), KeptDebris.readFrom(in, seed),
				ExposureGrid.readFrom(in), DrownedMouths.readFrom(in));
	}
}
