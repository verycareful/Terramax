package com.fury.terramax.command;

import com.fury.terramax.Terramax;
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
import java.util.concurrent.CompletableFuture;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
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
 *
 * <p>Both worlds solve their own erosion, which takes a minute or more a place. A thread of
 * the probe's own does the waiting: a dedicated server shuts itself down when one tick takes
 * longer than a minute.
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

	/** One generated chunk's columns: the highest solid block, and whether the right thing is above it. */
	private record Ground(ChunkPos pos, int[] topSolid, boolean[] fluidRight) {
	}

	/** One chunk's columns: ground minus terrain in blocks, and columns with a wrong fluid. */
	private record Measured(double[] differences, int wrongFluids, double lowest, double highest) {
	}

	/** Starts a probe of the fixed places. False if the level is not a Terramax world. */
	static boolean start(final CommandSourceStack source) {
		return start(source, PLACES);
	}

	/** Starts a probe of the chunk around one block column. False if the level is not a Terramax world. */
	static boolean start(final CommandSourceStack source, final int blockX, final int blockZ) {
		return start(source, List.of(new Place("chosen place", blockX, blockZ)));
	}

	private static boolean start(final CommandSourceStack source, final List<Place> places) {
		ServerLevel level = source.getLevel();

		if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)) {
			return false;
		}

		OptionalInt version = TerrainFunction.generationVersionOf(
				generator.generatorSettings().value().noiseRouter().finalDensity());

		if (version.isEmpty()) {
			return false;
		}

		Thread thread = new Thread(() -> {
			try {
				run(source, places, version.getAsInt());
			} catch (RuntimeException failure) {
				Terramax.LOGGER.error("Terrain probe failed", failure);
				source.getServer().execute(() ->
						source.sendFailure(Component.literal("Terrain probe failed: " + failure)));
			}
		}, "terramax-probe");
		thread.setDaemon(true);
		thread.start();

		return true;
	}

	/** Reports each place as soon as it is measured. */
	private static void run(
			final CommandSourceStack source, final List<Place> places, final int version) {
		ServerLevel level = source.getLevel();
		long worldSeed = level.getSeed();
		TerrainHeight expected = TerramaxWorld.create(
				worldSeed, WorldSettings.forGenerationVersion(version)).terrain();
		TerrainSource terrain = (TerrainSource) (Object) level.getChunkSource().randomState();
		report(source, "World seed %d, core seed %d, generation version %d",
				worldSeed, terrain.terramax$columns(version).world().seed(), version);

		List<double[]> all = new ArrayList<>();
		int wrongFluids = 0;

		for (Place place : places) {
			Measured measured = measure(generated(level, place).join(), expected);
			all.add(measured.differences());
			wrongFluids += measured.wrongFluids();
			report(source, "%-22s %10d %8d  ground y %7.1f to %7.1f  %s  wrong fluid %d",
					place.name(), place.blockX(), place.blockZ(),
					measured.lowest(), measured.highest(),
					summary(measured.differences()), measured.wrongFluids());
		}

		double[] every = all.stream().flatMapToDouble(Arrays::stream).toArray();
		report(source, "All %d columns: %s  wrong fluid %d", every.length, summary(every), wrongFluids);
	}

	private static void report(final CommandSourceStack source, final String format, final Object... values) {
		Component line = Component.literal(String.format(Locale.ROOT, format, values));
		source.getServer().execute(() -> source.sendSuccess(() -> line, false));
	}

	/** Generates the chunk at a place and reads it on the server thread, which never waits for it. */
	private static CompletableFuture<Ground> generated(final ServerLevel level, final Place place) {
		ChunkPos pos = new ChunkPos(
				SectionPos.blockToSectionCoord(place.blockX()), SectionPos.blockToSectionCoord(place.blockZ()));

		return CompletableFuture
				.supplyAsync(() -> level.getChunkSource()
						.addTicketAndLoadWithRadius(TicketType.SPAWN_SEARCH, pos, 0), level.getServer())
				.thenCompose(loading -> loading)
				.thenApplyAsync(ignored -> read(level.getChunk(pos.x(), pos.z())), level.getServer());
	}

	private static Ground read(final ChunkAccess chunk) {
		ChunkPos pos = chunk.getPos();
		int[] topSolid = new int[SectionPos.SECTION_SIZE * SectionPos.SECTION_SIZE];
		boolean[] fluidRight = new boolean[topSolid.length];

		for (int i = 0; i < topSolid.length; i++) {
			int blockX = blockX(pos, i);
			int blockZ = blockZ(pos, i);
			topSolid[i] = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, blockX, blockZ);
			int above = topSolid[i] + 1;
			fluidRight[i] = fluidIsRight(chunk.getBlockState(new BlockPos(blockX, above, blockZ)), above);
		}

		return new Ground(pos, topSolid, fluidRight);
	}

	private static Measured measure(final Ground ground, final TerrainHeight expected) {
		double[] differences = new double[ground.topSolid().length];
		double lowest = Double.POSITIVE_INFINITY;
		double highest = Double.NEGATIVE_INFINITY;
		int wrongFluids = 0;

		for (int i = 0; i < differences.length; i++) {
			double terrain = expected.heightAt(blockX(ground.pos(), i), blockZ(ground.pos(), i))
					+ DimensionBounds.SEA_LEVEL;

			// The ground is the top face of its highest block.
			differences[i] = ground.topSolid()[i] + 1 - terrain;
			lowest = Math.min(lowest, terrain);
			highest = Math.max(highest, terrain);

			if (!ground.fluidRight()[i]) {
				wrongFluids++;
			}
		}

		return new Measured(differences, wrongFluids, lowest, highest);
	}

	private static int blockX(final ChunkPos pos, final int column) {
		return pos.getBlockX(column % SectionPos.SECTION_SIZE);
	}

	private static int blockZ(final ChunkPos pos, final int column) {
		return pos.getBlockZ(column / SectionPos.SECTION_SIZE);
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
