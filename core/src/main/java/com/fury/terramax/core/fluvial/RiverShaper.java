package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.FractalNoise2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Turns rivers on the lattice into rivers with a path, bends and water. */
final class RiverShaper {
	private static final long SALT_RAGGED = 0x510E527FADE682D1L;

	/** Blocks between the bumps of a bank. */
	private static final double RAGGED_WAVELENGTH = 18.0;

	private final long seed;
	private final HeightField uplift;
	private final LakeMap lakes;
	private final RiverLevels levels;
	private final FractalNoise2D ragged;

	RiverShaper(final long seed, final HeightField uplift, final LakeMap lakes) {
		this.seed = seed;
		this.uplift = uplift;
		this.lakes = lakes;
		this.levels = new RiverLevels(seed, uplift, lakes);
		this.ragged = FractalNoise2D.standard(seed ^ SALT_RAGGED, 2, RAGGED_WAVELENGTH);
	}

	/** Noise that breaks up banks and the edges of falls. */
	FractalNoise2D ragged() {
		return ragged;
	}

	/** Shapes a whole tree. */
	void shape(final RiverTree tree) {
		NearGround ground = new NearGround(uplift);
		levels.fill(layAndBend(tree, new RiverPaths(seed, ground, lakes), ground));
	}

	/**
	 * Larger rivers first: each needs the finished path of the one it runs into.
	 *
	 * @return the rivers, each after the one it runs into
	 */
	private List<RiverStem> layAndBend(
			final RiverTree tree, final RiverPaths paths, final NearGround ground) {
		List<RiverStem> finished = new ArrayList<>();

		for (List<RiverStem> rank : ranks(tree.stems())) {
			rank.parallelStream().forEach(stem -> {
				paths.lay(stem);
				new RiverBends(seed, stem, ground).run();
			});
			RiverCrossings.endWhereMeeting(rank, finished);
		}

		return finished;
	}

	/** Rivers by how many others their water passes through on its way to the end. */
	private static List<List<RiverStem>> ranks(final List<RiverStem> stems) {
		Map<RiverStem, Integer> rankOf = new IdentityHashMap<>();
		Map<Integer, List<RiverStem>> ranks = new TreeMap<>();

		for (RiverStem stem : stems) {
			int rank = stem.into == null ? 0 : rankOf.get(stem.into) + 1;
			rankOf.put(stem, rank);
			ranks.computeIfAbsent(rank, r -> new ArrayList<>()).add(stem);
		}

		return List.copyOf(ranks.values());
	}
}
