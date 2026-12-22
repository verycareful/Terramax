package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.terrain.MarginWeights;
import com.fury.terramax.core.terrain.RangeType;
import com.fury.terramax.core.terrain.UpliftHeight;

/** Decides how the ground wears at a place, from what raised it, its age and its rain. */
final class StyleField {
	/** Relief at which a landform's own style has fully replaced the plains'. */
	private static final double FULL_STYLE_RELIEF = 90.0;

	/** Plume relief at which a volcano has fully replaced the margins' style. */
	private static final double FULL_PLUME_RELIEF = 200.0;

	/** Added to the margin weights, so a margin with almost no say gets almost no share. */
	private static final double WEIGHT_SOFTENING = 0.02;

	/** Rain at or below which the ground wears as desert. */
	private static final double DRY_RAIN = 0.005;

	/** Rain above {@link #DRY_RAIN} at which the ground wears as rain-soaked. */
	private static final double WET_RAIN_RANGE = 0.02;

	private static final double AGE_CONTRAST = 1.4;

	/** How far an unworn landform can age, as a share of a worn one. */
	private static final double UNWORN_AGE_SHARE = 0.3;

	/** Catchment width added in a desert, where only large floods cut. */
	private static final double DESERT_HEAD_WIDTH = 50.0;

	private static final double DESERT_CLIFFS = 0.4;
	private static final double DESERT_CLIFF_CONTRAST = 1.8;

	/** Moves the cliff pattern off the rock pattern it shares a noise with. */
	private static final double CLIFF_OFFSET = 50_000.0;

	private static final double AGED_CREEP = 0.6;

	private static final double SEA_HEIGHT = 0.0;

	private final UpliftHeight uplift;
	private final MoistureField rain;
	private final TemperatureField temperature;
	private final ErosionNoise noise;

	StyleField(
			final UpliftHeight uplift, final MoistureField rain, final TemperatureField temperature,
			final ErosionNoise noise) {
		this.uplift = uplift;
		this.rain = rain;
		this.temperature = temperature;
		this.noise = noise;
	}

	/**
	 * The mix at one place.
	 *
	 * <p>A margin's say is its share of all margin weight, not the weight itself: relief is
	 * a weighted mean, so a lone margin at a small weight still raises the whole range.
	 */
	GroundStyle at(final double x, final double z) {
		MarginWeights margins = new MarginWeights();
		var tectonic = uplift.sample(x, z, margins).tectonic();

		double plume = smoothstep(tectonic.hotspot() / FULL_PLUME_RELIEF);
		double raised = smoothstep(Math.abs(tectonic.relief()) / FULL_STYLE_RELIEF);
		double total = WEIGHT_SOFTENING;

		for (RangeType type : RangeType.values()) {
			total += margins.of(type);
		}

		RangeStyle mixed = RangeStyle.NONE;
		double rest = 1.0;

		for (RangeType type : RangeType.values()) {
			RangeStyle style = RangeStyle.of(type);

			if (style == null) {
				continue;
			}

			double share = raised * (type == RangeType.HOTSPOT
					? plume : margins.of(type) / total * (1.0 - plume));
			rest -= share;
			mixed = mixed.plus(share, style);
		}

		mixed = mixed.plus(Math.max(0.0, rest), RangeStyle.PLAIN);

		double falling = rain.at(x, z).precipitation();

		return new GroundStyle(weathered(mixed, raised, falling, x, z),
				tectonic.relief() - tectonic.hotspot(), falling, temperature.at(x, z, SEA_HEIGHT));
	}

	/** Old ground is lower, gentler and rounder; dry ground is steeper, with fewer streams. */
	private RangeStyle weathered(
			final RangeStyle s, final double raised, final double falling,
			final double x, final double z) {
		double old = smoothstep(0.5 + AGE_CONTRAST * noise.age().sample(x, z))
				* lerp(UNWORN_AGE_SHARE, 1.0, s.wear());
		double wet = smoothstep((falling - DRY_RAIN) / WET_RAIN_RANGE);
		double desertCliffs = DESERT_CLIFFS * (1.0 - wet) * raised * smoothstep(
				0.5 + DESERT_CLIFF_CONTRAST * noise.rock().sample(x + CLIFF_OFFSET, z));

		return new RangeStyle(
				s.gain() * (lerp(1.1, 0.65, old) * lerp(0.85, 1.15, wet)),
				s.streamPower() * lerp(0.7, 1.3, wet),
				s.softSlope() * lerp(1.08, 0.65, old),
				s.firmSlope() * lerp(1.08, 0.65, old),
				s.hardRock() * (1.0 - old),
				s.grain() * lerp(1.0, 0.5, old),
				Math.min(1.0, s.creep() + AGED_CREEP * old),
				s.headWidth() + DESERT_HEAD_WIDTH * (1.0 - wet),
				s.wear(),
				Math.max(s.cliffs(), desertCliffs),
				s.bands());
	}
}
