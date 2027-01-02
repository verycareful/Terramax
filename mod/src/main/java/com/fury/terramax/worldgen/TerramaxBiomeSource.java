// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;
import com.fury.terramax.biome.TerramaxBiomes;
import com.fury.terramax.core.biome.BiomeTable;
import com.fury.terramax.core.world.StartChoice;
import com.fury.terramax.core.world.WorldSettings;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import org.jspecify.annotations.Nullable;

/**
 * Places the biomes that {@code core} chooses, the same from the bottom of a column to its top.
 *
 * <p>Its type also marks a world as Terramax's, which is what the mixins look for before
 * changing anything.
 */
public final class TerramaxBiomeSource extends BiomeSource {
	public static final MapCodec<TerramaxBiomeSource> CODEC = RecordCodecBuilder.mapCodec(
			instance -> instance.group(
					Codec.intRange(1, WorldSettings.CURRENT_GENERATION_VERSION)
							.optionalFieldOf("generation_version", 1)
							.forGetter(source -> source.generationVersion),
					StartCodec.CODEC.optionalFieldOf("start", StartChoice.DEFAULT)
							.forGetter(source -> source.start),
					RegistryOps.retrieveGetter(Registries.BIOME),
					RegistryOps.retrieveGetter(Registries.PLACED_FEATURE))
					.apply(instance, instance.stable(TerramaxBiomeSource::new)));

	/** From the corner of a biome cell, which its coordinates name, to its middle. */
	private static final int CELL_CENTRE = QuartPos.SIZE / 2;

	private final int generationVersion;
	private final StartChoice start;
	private final Map<String, Holder<Biome>> biomes;
	private final BiomeFeatures features;

	private TerramaxBiomeSource(
			final int generationVersion, final StartChoice start, final HolderGetter<Biome> biomes,
			final HolderGetter<PlacedFeature> placedFeatures) {
		this.generationVersion = generationVersion;
		this.start = start;
		this.biomes = BiomeTable.standard().biomes().stream()
				.collect(Collectors.toUnmodifiableMap(
						Function.identity(), name -> biomes.getOrThrow(keyOf(name))));
		this.features = new BiomeFeatures(placedFeatures);
	}

	private TerramaxBiomeSource(final TerramaxBiomeSource other, final StartChoice start) {
		this.generationVersion = other.generationVersion;
		this.start = start;
		this.biomes = other.biomes;
		this.features = other.features;
	}

	/** The source as a new world gets it. */
	public static TerramaxBiomeSource current(
			final HolderGetter<Biome> biomes, final HolderGetter<PlacedFeature> placedFeatures) {
		return new TerramaxBiomeSource(
				WorldSettings.CURRENT_GENERATION_VERSION, StartChoice.DEFAULT, biomes, placedFeatures);
	}

	/** The same source for a world whose player starts somewhere else. */
	public TerramaxBiomeSource startingAt(final StartChoice choice) {
		return new TerramaxBiomeSource(this, choice);
	}

	/** Where the world's player wanted to start. Changes no land. */
	public StartChoice start() {
		return start;
	}

	/** Terramax's own biome of this name if it has one, else vanilla's. */
	private static ResourceKey<Biome> keyOf(final String name) {
		return ResourceKey.create(Registries.BIOME, TerramaxBiomes.NAMES.contains(name)
				? Terramax.id(name) : Identifier.withDefaultNamespace(name));
	}

	/** The terrain that the biomes of a world follow. */
	TerrainColumns columnsOf(final RandomState randomState) {
		return ((TerrainSource) (Object) randomState).terramax$columns(generationVersion);
	}

	/** Every biome of the world, under the name that {@code core} gives it. */
	Map<String, Holder<Biome>> biomesByName() {
		return biomes;
	}

	/** What a biome generates in a Terramax world. */
	public BiomeGenerationSettings generationSettingsOf(final Holder<Biome> biome) {
		return features.of(biome.value().getGenerationSettings());
	}

	@Override
	protected MapCodec<TerramaxBiomeSource> codec() {
		return CODEC;
	}

	@Override
	protected Stream<Holder<Biome>> collectPossibleBiomes() {
		return biomes.values().stream();
	}

	@Override
	public BiomeResolver createResolver(final Climate.Sampler sampler) {
		TerrainColumns columns = ((TerrainSource) (Object) sampler).terramax$columns(generationVersion);

		return (quartX, quartY, quartZ) -> biomes.get(columns.biomeAt(
				QuartPos.toBlock(quartX) + CELL_CENTRE, QuartPos.toBlock(quartZ) + CELL_CENTRE).biome());
	}

	/** Asks about each column once, since its biome is the same at every height. */
	@Override
	public @Nullable Pair<BlockPos, Holder<Biome>> findClosestBiome3d(
			final BlockPos origin, final int searchRadius, final int sampleResolutionHorizontal,
			final int sampleResolutionVertical, final Predicate<Holder<Biome>> allowed,
			final RandomState randomState, final LevelReader level) {
		return search(origin, searchRadius, sampleResolutionHorizontal, allowed, randomState).found();
	}

	/** The same search, which also tells whether it was given up before its end. */
	public BiomeSearch.Result search(
			final BlockPos origin, final int radius, final int step,
			final Predicate<Holder<Biome>> allowed, final RandomState randomState) {
		return new BiomeSearch(columnsOf(randomState), biomes, allowed)
				.nearest(origin, radius, step);
	}
}
