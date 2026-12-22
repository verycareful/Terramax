package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerrainColumns;
import com.fury.terramax.worldgen.TerrainSource;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.level.levelgen.RandomState;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Gives a world's random state the terrain that its seed describes.
 *
 * <p>Built on first request, so a world with no Terramax density function never has any.
 */
@Mixin(RandomState.class)
abstract class RandomStateMixin implements TerrainSource {
	@Shadow
	@Final
	private long seed;

	@Unique
	private final Map<Integer, TerrainColumns> terramax$columnsByVersion = new ConcurrentHashMap<>();

	@Override
	public TerrainColumns terramax$columns(final int generationVersion) {
		return terramax$columnsByVersion.computeIfAbsent(
				generationVersion, version -> new TerrainColumns(seed, version));
	}
}
