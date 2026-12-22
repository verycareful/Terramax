package com.fury.terramax.worldgen;

/**
 * Where a density function finds the terrain of the world it is compiled for.
 *
 * <p>Mixed into {@code RandomState}, which owns the terrain, and into the compile context
 * it hands to density functions. Neither offers the world seed to a density function
 * otherwise.
 */
public interface TerrainSource {
	/** The terrain for this world's seed. The same instance every time for one version. */
	TerrainColumns terramax$columns(int generationVersion);
}
