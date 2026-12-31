// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.world.WorldSettings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import java.util.OptionalInt;

import net.minecraft.util.Interval;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * One value of a terrain column as a density function, in blocks above the sea.
 *
 * @param generationVersion the version the world was created with, saved with the world
 */
public record TerrainFunction(Field field, int generationVersion) implements DensityFunction {
	/** What the function reads. Each is a density function type of its own. */
	public enum Field {
		/** Height of the finished ground. */
		SURFACE("surface", Interval.of(DimensionType.MIN_Y, DimensionType.MAX_Y)) {
			@Override
			double read(final TerrainColumns columns, final int blockX, final int blockZ) {
				return columns.at(blockX, blockZ).surface();
			}
		},

		/** Level of the sea or lake over the ground, negative infinity where it is dry. */
		WATER_LEVEL("water_level", Interval.INFINITE) {
			@Override
			double read(final TerrainColumns columns, final int blockX, final int blockZ) {
				return columns.at(blockX, blockZ).waterLevel();
			}
		},

		/** How high caves may reach. Not remembered, and dearer than a column: ask for few. */
		CAVE_CEILING("cave_ceiling", Interval.of(DimensionType.MIN_Y, DimensionType.MAX_Y)) {
			@Override
			double read(final TerrainColumns columns, final int blockX, final int blockZ) {
				return columns.world().terrain().caveCeilingAt(blockX, blockZ);
			}
		};

		private final String id;

		/** Must hold every value: the compiler drops branches it proves unreachable from it. */
		private final Interval range;

		private final MapCodec<TerrainFunction> codec;

		Field(final String id, final Interval range) {
			this.id = id;
			this.range = range;
			this.codec = Codec.intRange(1, WorldSettings.CURRENT_GENERATION_VERSION)
					.fieldOf("generation_version")
					.xmap(version -> new TerrainFunction(this, version), TerrainFunction::generationVersion);
		}

		abstract double read(TerrainColumns columns, int blockX, int blockZ);

		public String id() {
			return id;
		}

		public MapCodec<TerrainFunction> codec() {
			return codec;
		}
	}

	/** The function as a new world gets it. */
	public static TerrainFunction current(final Field field) {
		return new TerrainFunction(field, WorldSettings.CURRENT_GENERATION_VERSION);
	}

	/** The version of the Terramax terrain a function is built on, or empty if it has none. */
	public static OptionalInt generationVersionOf(final DensityFunction function) {
		VersionFinder finder = new VersionFinder();
		finder.rewrite(function);

		return finder.found;
	}

	@Override
	public DensitySampler compileSampler(final CompileContext context) {
		if (!(context instanceof TerrainSource source)) {
			throw new IllegalStateException("terramax:" + field.id()
					+ " needs the world seed, which " + context.getClass().getName() + " does not carry");
		}

		return new Sampler(source.terramax$columns(generationVersion), field);
	}

	@Override
	public DensityFunction rewriteChildren(final DfRewriteRule rule) {
		return this;
	}

	@Override
	public Interval range() {
		return field.range;
	}

	@Override
	public int domainAxes() {
		return AXIS_X | AXIS_Z;
	}

	@Override
	public MapCodec<TerrainFunction> codec() {
		return field.codec();
	}

	/** Visits a function's whole tree. A rewrite rule is the only way the game offers. */
	private static final class VersionFinder implements DfRewriteRule {
		private OptionalInt found = OptionalInt.empty();

		@Override
		public DensityFunction rewrite(final DensityFunction function) {
			if (function instanceof TerrainFunction terrain) {
				found = OptionalInt.of(terrain.generationVersion());
			}

			return function.rewriteChildren(this);
		}
	}

	private record Sampler(TerrainColumns columns, Field field) implements DensitySampler {
		@Override
		public void sampleVolume(
				final SamplerContext context, final DensityBuffer output, final DensityVolume volume) {
			for (int z = 0; z < volume.sizeZ(); z++) {
				for (int x = 0; x < volume.sizeX(); x++) {
					output.setRange(volume.indexUnchecked(x, 0, z), volume.sizeY(),
							read(volume.blockX(x), volume.blockZ(z)));
				}
			}
		}

		@Override
		public float sampleValue(
				final SamplerContext context, final int blockX, final int blockY, final int blockZ) {
			return read(blockX, blockZ);
		}

		private float read(final int blockX, final int blockZ) {
			return (float) field.read(columns, blockX, blockZ);
		}
	}
}
