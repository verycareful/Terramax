package com.fury.terramax.worldgen;

import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.core.world.WorldSettings;

/**
 * A world's terrain, remembering the columns each thread asked about last.
 *
 * <p>Generating a chunk asks for the same 256 columns through several density functions,
 * and a column costs far more than looking one up.
 */
public final class TerrainColumns {
	/** Slots along each axis. A chunk's width, so a chunk's columns never evict each other. */
	private static final int SLOTS_PER_AXIS = 16;

	private static final int SLOT_MASK = SLOTS_PER_AXIS - 1;

	private final TerramaxWorld world;
	private final int generationVersion;
	private final ThreadLocal<Slots> slots = ThreadLocal.withInitial(Slots::new);

	public TerrainColumns(final long seed, final int generationVersion) {
		this.world = TerramaxWorld.create(seed, WorldSettings.forGenerationVersion(generationVersion));
		this.generationVersion = generationVersion;
	}

	public TerramaxWorld world() {
		return world;
	}

	public int generationVersion() {
		return generationVersion;
	}

	public TerrainColumn at(final int blockX, final int blockZ) {
		Slots recent = slots.get();
		int slot = (blockX & SLOT_MASK) + (blockZ & SLOT_MASK) * SLOTS_PER_AXIS;
		TerrainColumn column = recent.columns[slot];

		if (column == null || recent.x[slot] != blockX || recent.z[slot] != blockZ) {
			column = world.terrain().columnAt(blockX, blockZ);
			recent.x[slot] = blockX;
			recent.z[slot] = blockZ;
			recent.columns[slot] = column;
		}

		return column;
	}

	private static final class Slots {
		private final int[] x = new int[SLOTS_PER_AXIS * SLOTS_PER_AXIS];
		private final int[] z = new int[SLOTS_PER_AXIS * SLOTS_PER_AXIS];
		private final TerrainColumn[] columns = new TerrainColumn[SLOTS_PER_AXIS * SLOTS_PER_AXIS];
	}
}
