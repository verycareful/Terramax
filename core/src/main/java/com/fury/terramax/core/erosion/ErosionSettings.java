package com.fury.terramax.core.erosion;

/**
 * Tuning for simulated erosion.
 *
 * <p>Lengths are in blocks. Times are in the solver's own unit: ground rises by its
 * uplift, times a gain, in one unit.
 *
 * @param window       how the world is cut into separately solved squares
 * @param rough        larger squares solved by the coarse stage alone, for searches
 * @param coarse       the first solve, which decides where the large valleys run
 * @param fine         every later solve, each on a grid of half the cell before it
 * @param rivers       how the drainage network holds the ground
 * @param rock         variation of the ground itself
 * @param debris       how loose ground forms and settles once the rock has its shape
 * @param lowlandGain  uplift multiplier on low ground, where a range's own gain would
 *                     turn gentle country into hills
 */
public record ErosionSettings(
		Window window, Window rough, Stage coarse, Stage fine, Rivers rivers, Rock rock,
		Debris debris, double lowlandGain) {

	/**
	 * @param spacing    distance between window centres. A window is usable this far to
	 *                   each side, so neighbours overlap and fade into each other
	 * @param fineMargin ground solved finely beyond the usable part, so the held edge does
	 *                   not show in it
	 * @param wideMargin ground solved coarsely beyond the fine part, so that neighbouring
	 *                   windows see nearly the same catchments
	 * @param cacheLimit solved windows kept. One takes about 5 MB at a 4-block cell
	 */
	public record Window(double spacing, double fineMargin, double wideMargin, int cacheLimit) {
	}

	/**
	 * @param cell  grid spacing; for the fine stage, the spacing of its last grid
	 * @param steps time steps on each grid
	 * @param dt    length of a step
	 */
	public record Stage(double cell, int steps, double dt) {
	}

	/**
	 * @param minDischarge flow from which a river holds the ground at its bed. Smaller
	 *                     streams start on the raw uplift, so holding them would leave
	 *                     peaks standing under their springs
	 * @param halfWidth    half the width of the bed
	 * @param mouthReach   width of the drowned valley side along a river cut below the sea
	 */
	public record Rivers(double minDischarge, double halfWidth, double mouthReach) {
	}

	/**
	 * @param wavelength      size of patches of hard and soft rock
	 * @param hardFrom        rock noise at which hard rock begins
	 * @param hardTo          rock noise at which it is fully hard
	 * @param hardSlope       steepest slope hard rock holds
	 * @param hardCut         stream power on hard rock, as a share of the ordinary
	 * @param grainWavelength size of the small-scale variation in slope
	 * @param roughWavelength size of the variation in uplift
	 * @param roughness       strength of the variation in uplift
	 */
	public record Rock(
			double wavelength, double hardFrom, double hardTo, double hardSlope, double hardCut,
			double grainWavelength, double roughWavelength, double roughness) {
	}

	/**
	 * @param steps       times rock breaks up and the loose part moves
	 * @param spreads     passes in each step that spread heaps into cones
	 * @param breaking    blocks of bare rock that break up in all, before climate has its say
	 * @param rootedSlope steepest slope that soil full of roots rests at
	 */
	public record Debris(int steps, int spreads, double breaking, double rootedSlope) {
	}

	public ErosionSettings {
		if (fine.cell() <= 0.0 || coarse.cell() < fine.cell()) {
			throw new IllegalArgumentException("need 0 < fine cell <= coarse cell, got "
					+ fine.cell() + " and " + coarse.cell());
		}
	}

	public static ErosionSettings defaults() {
		return new ErosionSettings(
				new Window(2_048.0, 2_048.0, 12_288.0, 48),
				new Window(8_192.0, 0.0, 4_096.0, 16),
				new Stage(64.0, 80, 0.05),
				new Stage(4.0, 16, 0.02),
				new Rivers(0.0002, 6.0, 150.0),
				new Rock(900.0, 0.18, 0.38, 3.0, 0.6, 220.0, 700.0, 0.35),
				new Debris(5, 3, 8.0, 1.725),
				1.4);
	}
}
