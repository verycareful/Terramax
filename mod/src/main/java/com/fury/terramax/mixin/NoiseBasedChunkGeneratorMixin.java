package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerramaxBiomeSource;
import com.fury.terramax.worldgen.TerramaxFluids;

import com.google.common.base.Suppliers;

import java.util.function.Supplier;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fills a Terramax world's open space by its own rule. No data file can set the lava level. */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class NoiseBasedChunkGeneratorMixin {
	@Shadow
	@Final
	@Mutable
	private Supplier<Aquifer.FluidPicker> globalFluidPicker;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void terramax$useTerramaxFluids(
			final BiomeSource biomeSource, final Holder<NoiseGeneratorSettings> settings,
			final CallbackInfo callback) {
		if (biomeSource instanceof TerramaxBiomeSource) {
			// The settings may not be bound yet while the world is still loading.
			globalFluidPicker = Suppliers.memoize(() -> TerramaxFluids.picker(settings.value()));
		}
	}
}
