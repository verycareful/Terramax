package com.fury.terramax.worldgen;

import com.fury.terramax.biome.TerramaxBiomes;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * Places Terramax's biomes: the steppe, everywhere.
 *
 * <p>Its type also marks a world as Terramax's, which is what the mixins look for before
 * changing anything.
 */
public final class TerramaxBiomeSource extends BiomeSource {
	public static final MapCodec<TerramaxBiomeSource> CODEC = RecordCodecBuilder.mapCodec(
			instance -> instance.group(RegistryOps.retrieveElement(TerramaxBiomes.STEPPE))
					.apply(instance, instance.stable(TerramaxBiomeSource::new)));

	private final Holder<Biome> steppe;

	public TerramaxBiomeSource(final Holder<Biome> steppe) {
		this.steppe = steppe;
	}

	@Override
	protected MapCodec<TerramaxBiomeSource> codec() {
		return CODEC;
	}

	@Override
	protected Stream<Holder<Biome>> collectPossibleBiomes() {
		return Stream.of(steppe);
	}

	@Override
	public BiomeResolver createResolver(final Climate.Sampler sampler) {
		return (quartX, quartY, quartZ) -> steppe;
	}
}
