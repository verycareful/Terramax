// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.Terramax;
import com.fury.terramax.block.WorkedStone;

import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricRecipeProvider;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;

import net.minecraft.advancements.Advancement;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeBuilder;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;

/**
 * Works each rock into its forms, at the crafting table with vanilla's shapes and at the stonecutter,
 * and lets the rocks make what vanilla makes only from its own stone. Those recipes stand beside
 * vanilla's, which stay as they are.
 */
public class StoneRecipeProvider extends FabricRecipeProvider {
	/** Ticks and experience for smelting a block of stone, as vanilla has it. */
	private static final int COOKING_TIME = 200;
	private static final float EXPERIENCE = 0.1F;

	private static final int SLABS_FROM_BLOCK = 2;

	public StoneRecipeProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected RecipeProvider createRecipeProvider(
			final HolderLookup.Provider registries, final BootstrapContext<Recipe<?>> recipes,
			final BootstrapContext<Advancement> advancements) {
		return new Recipes(recipes, advancements);
	}

	@Override
	public String getName() {
		return "Terramax Stone Recipes";
	}

	private static final class Recipes extends RecipeProvider {
		private Recipes(
				final BootstrapContext<Recipe<?>> recipes, final BootstrapContext<Advancement> advancements) {
			super(recipes, advancements);
		}

		@Override
		public void buildRecipes() {
			WorkedStone.ALL.forEach(this::work);
			insteadOfCobblestone();
			insteadOfCobblestoneInStone();
			insteadOfStone();
			insteadOfSmoothStone();
		}

		private void work(final WorkedStone.Worked stone) {
			Block rock = stone.rock();
			Block polished = stone.polished().block();
			Block bricks = stone.bricks().block();

			stone.cuts().forEach(this::shapes);
			smelt(rock, stone.smooth().block());
			save(polishedBuilder(RecipeCategory.BUILDING_BLOCKS, polished, Ingredient.of(rock)), rock);
			save(bricksBuilder(RecipeCategory.BUILDING_BLOCKS, bricks, Ingredient.of(polished)), polished);
			chiseled(RecipeCategory.BUILDING_BLOCKS, stone.chiseled().getFirst(), stone.bricks().slab());

			cutInto(rock, stone.smooth().all());
			cutInto(rock, stone.polished().all());

			for (Block from : new Block[] {rock, polished}) {
				cutInto(from, stone.bricks().all());
			}

			for (Block from : new Block[] {rock, polished, bricks}) {
				cutInto(from, stone.chiseled().stream());
			}

			// Any carving can be exchanged for another, since the crafting table gives only the first.
			stone.chiseled().forEach(from ->
					cutInto(from, stone.chiseled().stream().filter(carving -> carving != from)));

			stone.cobbled().ifPresent(cobbled -> {
				smelt(cobbled.block(), rock);
				cutInto(rock, cobbled.all());
			});
		}

		/** The stairs, slab and wall of a block, at the crafting table and the stonecutter. */
		private void shapes(final WorkedStone.Cut cut) {
			save(stairBuilder(cut.stairs(), Ingredient.of(cut.block())), cut.block());
			slab(RecipeCategory.BUILDING_BLOCKS, cut.slab(), cut.block());
			cut.wall().ifPresent(wall -> wall(RecipeCategory.DECORATIONS, wall, cut.block()));
			cutInto(cut.block(), cut.shapes());
		}

		private void cutInto(final Block from, final Stream<Block> results) {
			results.forEach(result -> stonecutterResultFromBase(
					RecipeCategory.BUILDING_BLOCKS, result, from, isSlab(result) ? SLABS_FROM_BLOCK : 1));
		}

		private static boolean isSlab(final Block block) {
			return WorkedStone.ALL.stream().flatMap(WorkedStone.Worked::cuts).anyMatch(cut -> cut.slab() == block);
		}

		private void smelt(final Block from, final Block result) {
			save(SimpleCookingRecipeBuilder.smelting(Ingredient.of(from), RecipeCategory.BUILDING_BLOCKS,
					CookingBookCategory.BLOCKS, result, EXPERIENCE, COOKING_TIME), from);
		}

		private void save(final RecipeBuilder recipe, final Block from) {
			recipe.unlockedBy(getHasName(from), has(from)).save(output);
		}

		private void insteadOfCobblestone() {
			TagKey<Item> rock = RockTags.ROCKS_AND_COBBLE;

			saveBeside(shaped(RecipeCategory.REDSTONE, Items.PISTON)
					.define('#', rock).define('R', Items.REDSTONE)
					.define('T', ItemTags.PLANKS).define('X', Items.IRON_INGOT)
					.pattern("TTT").pattern("#X#").pattern("#R#"), rock, Items.PISTON);
			saveBeside(shaped(RecipeCategory.REDSTONE, Items.DISPENSER)
					.define('#', rock).define('R', Items.REDSTONE).define('X', Items.BOW)
					.pattern("###").pattern("#X#").pattern("#R#"), rock, Items.DISPENSER);
			saveBeside(shaped(RecipeCategory.REDSTONE, Items.DROPPER)
					.define('#', rock).define('R', Items.REDSTONE)
					.pattern("###").pattern("# #").pattern("#R#"), rock, Items.DROPPER);
			saveBeside(shaped(RecipeCategory.REDSTONE, Items.OBSERVER)
					.define('#', rock).define('Q', Items.QUARTZ).define('R', Items.REDSTONE)
					.pattern("###").pattern("RRQ").pattern("###"), rock, Items.OBSERVER);
			saveBeside(shaped(RecipeCategory.REDSTONE, Items.LEVER)
					.define('#', rock).define('X', Items.STICK)
					.pattern("X").pattern("#"), rock, Items.LEVER);
		}

		/** Only cobble will do, as in vanilla. Its granite is made from diorite, so it needs nothing here. */
		private void insteadOfCobblestoneInStone() {
			TagKey<Item> cobble = ConventionalItemTags.NORMAL_COBBLESTONES;

			saveBeside(shaped(RecipeCategory.BUILDING_BLOCKS, Items.DIORITE, 2)
					.define('C', cobble).define('Q', Items.QUARTZ)
					.pattern("CQ").pattern("QC"), cobble, Items.DIORITE);
			saveBeside(shapeless(RecipeCategory.BUILDING_BLOCKS, Items.ANDESITE, 2)
					.requires(Items.DIORITE).requires(cobble), cobble, Items.ANDESITE);
		}

		private void insteadOfStone() {
			TagKey<Item> rock = RockTags.ROCKS;

			saveBeside(shaped(RecipeCategory.REDSTONE, Items.REPEATER)
					.define('#', Items.REDSTONE_TORCH).define('I', rock).define('X', Items.REDSTONE)
					.pattern("#X#").pattern("III"), rock, Items.REPEATER);
			saveBeside(shaped(RecipeCategory.REDSTONE, Items.COMPARATOR)
					.define('#', Items.REDSTONE_TORCH).define('I', rock).define('X', Items.QUARTZ)
					.pattern(" # ").pattern("#X#").pattern("III"), rock, Items.COMPARATOR);
			saveBeside(shaped(RecipeCategory.DECORATIONS, Items.STONECUTTER)
					.define('#', rock).define('I', Items.IRON_INGOT)
					.pattern(" I ").pattern("###"), rock, Items.STONECUTTER);
			saveBeside(shapeless(RecipeCategory.REDSTONE, Items.STONE_BUTTON)
					.requires(rock), rock, Items.STONE_BUTTON);
			saveBeside(shaped(RecipeCategory.REDSTONE, Items.STONE_PRESSURE_PLATE)
					.define('#', rock).pattern("##"), rock, Items.STONE_PRESSURE_PLATE);
		}

		private void insteadOfSmoothStone() {
			TagKey<Item> rock = RockTags.SMOOTH_ROCKS;

			saveBeside(shaped(RecipeCategory.DECORATIONS, Items.BLAST_FURNACE)
					.define('#', rock).define('I', Items.IRON_INGOT).define('X', Items.FURNACE)
					.pattern("III").pattern("IXI").pattern("###"), rock, Items.BLAST_FURNACE);
		}

		/** Saves a recipe for one of vanilla's items under a name of our own, so that vanilla's stays. */
		private void saveBeside(final RecipeBuilder recipe, final TagKey<Item> rock, final ItemLike result) {
			recipe.unlockedBy("has_" + rock.location().getPath(), has(rock)).save(output,
					ResourceKey.create(Registries.RECIPE, Terramax.id(getItemName(result) + "_from_rock")));
		}
	}
}
