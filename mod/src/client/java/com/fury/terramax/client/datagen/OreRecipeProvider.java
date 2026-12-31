// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricRecipeProvider;

import net.minecraft.advancements.Advancement;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ItemLike;

/** Smelts and blasts the ores into what vanilla's give, for the same experience. */
public class OreRecipeProvider extends FabricRecipeProvider {
	/** Ticks, for both ways, as vanilla has it. */
	private static final int COOKING_TIME = 200;

	public OreRecipeProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected RecipeProvider createRecipeProvider(
			final HolderLookup.Provider registries, final BootstrapContext<Recipe<?>> recipes,
			final BootstrapContext<Advancement> advancements) {
		return new RecipeProvider(recipes, advancements) {
			@Override
			public void buildRecipes() {
				cook(Ore.COAL, Items.COAL, 0.1F, "coal");
				cook(Ore.IRON, Items.IRON_INGOT, 0.7F, "iron_ingot");
				cook(Ore.COPPER, Items.COPPER_INGOT, 0.7F, "copper_ingot");
				cook(Ore.GOLD, Items.GOLD_INGOT, 1.0F, "gold_ingot");
				cook(Ore.REDSTONE, Items.REDSTONE, 0.7F, "redstone");
				cook(Ore.LAPIS, Items.LAPIS_LAZULI, 0.2F, "lapis_lazuli");
				cook(Ore.DIAMOND, Items.DIAMOND, 1.0F, "diamond");
				cook(Ore.EMERALD, Items.EMERALD, 1.0F, "emerald");
				cook(Ore.QUARTZ, Items.QUARTZ, 0.2F, "quartz");
			}

			private void cook(final Ore ore, final Item result, final float experience, final String group) {
				List<ItemLike> ores = List.copyOf(OreBlocks.of(ore));
				boolean redstone = ore == Ore.REDSTONE;
				RecipeCategory category = redstone ? RecipeCategory.REDSTONE : RecipeCategory.MISC;
				CookingBookCategory page = redstone ? CookingBookCategory.BLOCKS : CookingBookCategory.MISC;
				oreSmelting(ores, category, page, result, experience, COOKING_TIME, group);
				oreBlasting(ores, category, page, result, experience, COOKING_TIME, group);
			}
		};
	}

	@Override
	public String getName() {
		return "Terramax Ore Recipes";
	}
}
