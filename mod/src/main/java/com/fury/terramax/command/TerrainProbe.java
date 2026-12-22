package com.fury.terramax.command;

import com.fury.terramax.core.terrain.TerrainHeight;
import com.fury.terramax.core.world.DimensionBounds;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.core.world.WorldSettings;
import com.fury.terramax.worldgen.TerrainFunction;
import com.fury.terramax.worldgen.TerrainSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/**
 * Compares the ground in generated chunks with the terrain {@code core} describes.
 *
 * <p>The expected heights come from a world built here from the level's seed, not from the one
 * the generator uses, so a generator given the wrong seed or version shows as a difference.
 */
final class TerrainProbe {
	/**
	 * Where to look. The names describe seed 1, the simulator's default; with another seed the
	 * places are as comparable but not as varied.
	 */
	private static final List<Place> PLACES = List.of(
			new Place("collision foreland", 28_500, 57_000),
			new Place("collision wall", 34_500, 57_000),
			new Place("collision back slope", 36_000, 57_000),
			new Place("behind the collision", 46_500, 57_000),
			new Place("collision plateau", 54_000, 57_000),
			new Place("highest summit", 28_643, 41_306),
			new Place("trench", -38_894, 22_010),
			new Place("trench wall", -40_100, 21_407),
			new Place("plain", 28_643, 17_185),
			new Place("coast", 17_185, -60_000),
			new Place("origin", 0, 0),
			new Place("a million blocks out", 1_000_000, 0),
			new Place("near the world border", 29_000_000, 0));

	private static final double WORST_PERCENTILE = 0.99;

	private TerrainProbe() {
	}

	private record Place(String name, int blockX, int blockZ) {
	}

	/** One chunk's columns: ground minus terrain in blocks, and columns with a wrong fluid. */
	private record Measured(double[] differences, int wrongFluids, double lowest, double highest) {
	}

	/** The report, one line per entry, or empty if the level is not a Terramax world. */
	static List<String> run(final ServerLevel level) {
		if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)) {
			return List.of();
		}

		OptionalInt version = TerrainFunction.generationVersionOf(
				generator.generatorSettings().value().noiseRouter().finalDensity());

		if (version.isEmpty()) {
			return List.of();
		}

		long worldSeed = level.getSeed();
		TerrainHeight expected = TerramaxWorld.create(
				worldSeed, WorldSettings.forGenerationVersion(version.getAsInt())).terrain();
		TerrainSource source = (TerrainSource) (Object) level.getChunkSource().randomState();

		List<String> report = new ArrayList<>();
		report.add(String.format(Locale.ROOT, "World seed %d, core seed %d, generation version %d",
				worldSeed, source.terramax$columns(version.getAsInt()).world().seed(), version.getAsInt()));

		List<double[]> all = new ArrayList<>();
		int wrongFluids = 0;

		for (Place place : PLACES) {
			Measured measured = measure(level, expected, place);
			all.add(measured.differences());
			wrongFluids += measured.wrongFluids();
			report.add(String.format(Locale.ROOT,
					"%-22s %10d %8d  ground y %7.1f to %7.1f  %s  wrong fluid %d",
					place.name(), place.blockX(), place.blockZ(),
					measured.lowest(), measured.highest(),
					summary(measured.differences()), measured.wrongFluids()));
		}

		double[] every = all.stream().flatMapToDouble(Arrays::stream).toArray();
		report.add(String.format(Locale.ROOT, "All %d columns: %s  wrong fluid %d",
				every.length, summary(every), wrongFluids));

		return report;
	}

	private static Measured measure(
			final ServerLevel level, final TerrainHeight expected, final Place place) {
		ChunkPos pos = new ChunkPos(
				SectionPos.blockToSectionCoord(place.blockX()), SectionPos.blockToSectionCoord(place.blockZ()));
		ChunkAccess chunk = level.getChunk(pos.x(), pos.z());
		double[] differences = new double[SectionPos.SECTION_SIZE * SectionPos.SECTION_SIZE];
		double lowest = Double.POSITIVE_INFINITY;
		double highest = Double.NEGATIVE_INFINITY;
		int wrongFluids = 0;

		for (int i = 0; i < differences.length; i++) {
			int blockX = pos.getBlockX(i % SectionPos.SECTION_SIZE);
			int blockZ = pos.getBlockZ(i / SectionPos.SECTION_SIZE);
			int topSolid = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, blockX, blockZ);
			double terrain = expected.heightAt(blockX, blockZ) + DimensionBounds.SEA_LEVEL;

			// The ground is the top face of its highest block.
			differences[i] = topSolid + 1 - terrain;
			lowest = Math.min(lowest, terrain);
			highest = Math.max(highest, terrain);

			if (!fluidIsRight(chunk.getBlockState(new BlockPos(blockX, topSolid + 1, blockZ)), topSolid + 1)) {
				wrongFluids++;
			}
		}

		return new Measured(differences, wrongFluids, lowest, highest);
	}

	/** Water on ground below the sea, and nothing but air or plants on ground above it. */
	private static boolean fluidIsRight(final BlockState aboveGround, final int blockY) {
		return blockY < DimensionBounds.SEA_LEVEL
				? aboveGround.getFluidState().is(FluidTags.WATER)
				: aboveGround.getFluidState().isEmpty();
	}

	private static String summary(final double[] differences) {
		double[] sizes = Arrays.stream(differences).map(Math::abs).sorted().toArray();

		return String.format(Locale.ROOT, "off by median %.2f, p99 %.2f, worst %.2f",
				sizes[sizes.length / 2],
				sizes[(int) (WORST_PERCENTILE * (sizes.length - 1))],
				sizes[sizes.length - 1]);
	}
}
