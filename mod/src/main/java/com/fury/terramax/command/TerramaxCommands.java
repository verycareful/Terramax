// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.command;

import com.fury.terramax.worldgen.BiomeSearch;
import com.fury.terramax.worldgen.TerramaxBiomeSource;

import com.google.common.base.Stopwatch;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Pair;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.Biome;

/**
 * Development commands for Terramax.
 *
 * <p>{@code /terramax locate <biome> [radius] [step]} exists because vanilla's
 * {@code /locate biome} hardcodes {@code MAX_BIOME_SEARCH_RADIUS = 6400} with no
 * way to raise it. That radius is far too small once biome scaling is applied:
 * at 16x, 6400 blocks covers roughly what 400 blocks covers in vanilla, so a
 * correctly placed biome is still effectively unfindable.
 *
 * <p>{@code /terramax probe [column]} generates a fixed set of chunks, or the one around a block
 * column, and compares their ground with the terrain the simulator shows. It reports each as it
 * is done, which takes minutes, while the server keeps ticking.
 *
 * <p>{@code /terramax time <column>} times a square of new chunks around a block column.
 *
 * <p>{@code /terramax castle [n] [radius]} builds the n-th best castle around the player.
 */
public final class TerramaxCommands {
	/** Ten times vanilla's radius. Still returns in reasonable time at the default step. */
	private static final int DEFAULT_RADIUS = 64000;

	/**
	 * Vanilla uses 32. A coarser step covers far more ground for the same number
	 * of samples, at the cost of possibly skipping over very small biomes.
	 */
	private static final int DEFAULT_HORIZONTAL_STEP = 64;

	private static final int VERTICAL_STEP = 64;

	private static final int MAX_RADIUS = 10_000_000;
	private static final int MAX_STEP = 4096;

	/** Blocks around the player that a site for a castle is looked for in. */
	private static final int CASTLE_RADIUS = 400;
	private static final int MAX_CASTLE_RADIUS = 1500;

	private TerramaxCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, environment) ->
				dispatcher.register(Commands.literal("terramax")
						// Same gate vanilla puts on /locate.
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("probe").executes(TerramaxCommands::probe)
								.then(Commands.argument("column", ColumnPosArgument.columnPos())
										.executes(TerramaxCommands::probeColumn)))
						.then(Commands.literal("time")
								.then(Commands.argument("column", ColumnPosArgument.columnPos())
										.executes(TerramaxCommands::time)))
						.then(Commands.literal("castle").executes(ctx -> castle(ctx, 1, CASTLE_RADIUS))
								.then(Commands.argument("n", IntegerArgumentType.integer(1))
										.executes(ctx -> castle(ctx,
												IntegerArgumentType.getInteger(ctx, "n"), CASTLE_RADIUS))
										.then(Commands.argument("radius",
														IntegerArgumentType.integer(1, MAX_CASTLE_RADIUS))
												.executes(ctx -> castle(ctx,
														IntegerArgumentType.getInteger(ctx, "n"),
														IntegerArgumentType.getInteger(ctx, "radius"))))))
						.then(Commands.literal("locate")
								.then(Commands.argument("biome",
												ResourceOrTagArgument.resourceOrTag(buildContext, Registries.BIOME))
										.executes(ctx -> locate(ctx, DEFAULT_RADIUS, DEFAULT_HORIZONTAL_STEP))
										.then(Commands.argument("radius",
														IntegerArgumentType.integer(1, MAX_RADIUS))
												.executes(ctx -> locate(ctx,
														IntegerArgumentType.getInteger(ctx, "radius"),
														DEFAULT_HORIZONTAL_STEP))
												.then(Commands.argument("step",
																IntegerArgumentType.integer(1, MAX_STEP))
														.executes(ctx -> locate(ctx,
																IntegerArgumentType.getInteger(ctx, "radius"),
																IntegerArgumentType.getInteger(ctx, "step")))))))));
	}

	private static int probe(final CommandContext<CommandSourceStack> ctx) {
		return started(ctx, TerrainProbe.start(ctx.getSource()));
	}

	private static int probeColumn(final CommandContext<CommandSourceStack> ctx) {
		ColumnPos column = ColumnPosArgument.getColumnPos(ctx, "column");

		return started(ctx, TerrainProbe.start(ctx.getSource(), column.x(), column.z()));
	}

	private static int castle(final CommandContext<CommandSourceStack> ctx, final int number, final int radius) {
		return started(ctx, CastleTrial.start(ctx.getSource(), number, radius));
	}

	private static int started(final CommandContext<CommandSourceStack> ctx, final boolean started) {
		if (!started) {
			ctx.getSource().sendFailure(Component.literal("This is not a Terramax world"));
			return 0;
		}

		return 1;
	}

	private static int time(final CommandContext<CommandSourceStack> ctx) {
		ChunkTiming.start(ctx.getSource(), ColumnPosArgument.getColumnPos(ctx, "column").toChunkPos());

		return 1;
	}

	private static int locate(final CommandContext<CommandSourceStack> ctx, final int radius, final int step)
			throws CommandSyntaxException {
		CommandSourceStack source = ctx.getSource();
		ResourceOrTagArgument.Result<Biome> target =
				ResourceOrTagArgument.getResourceOrTag(ctx, "biome", Registries.BIOME);

		BlockPos origin = BlockPos.containing(source.getPosition());

		source.sendSystemMessage(Component.literal(
				"Searching for " + target.asPrintable() + " within " + radius + " blocks (step " + step + ")..."));

		Stopwatch stopwatch = Stopwatch.createStarted(Util.TICKER);
		BiomeSearch.Result result = search(source.getLevel(), target, origin, radius, step);
		stopwatch.stop();
		Pair<BlockPos, Holder<Biome>> nearest = result.found();

		if (nearest == null) {
			source.sendFailure(Component.literal(result.complete()
					? "No " + target.asPrintable() + " within " + radius + " blocks. Searched in "
							+ stopwatch.elapsed().toSeconds() + "s."
					: "Gave up after " + stopwatch.elapsed().toSeconds() + "s: no " + target.asPrintable()
							+ " within " + result.reached() + " blocks, and there was no time to look further."));
			return 0;
		}

		BlockPos found = nearest.getFirst();
		int distance = (int) Math.sqrt(found.distSqr(origin));

		source.sendSuccess(() -> Component.literal(
				"Found " + nearest.getSecond().getRegisteredName()
						+ " at " + found.getX() + " ~ " + found.getZ()
						+ " (" + distance + " blocks away, " + stopwatch.elapsed().toSeconds() + "s)"), false);

		return 1;
	}

	private static BiomeSearch.Result search(
			final ServerLevel level, final ResourceOrTagArgument.Result<Biome> target,
			final BlockPos origin, final int radius, final int step) {
		if (level.getChunkSource().getGenerator().getBiomeSource() instanceof TerramaxBiomeSource terramax) {
			return terramax.search(origin, radius, step, target, level.getChunkSource().randomState());
		}

		// Any other world is searched to the end.
		return new BiomeSearch.Result(
				level.findClosestBiome3d(target, origin, radius, step, VERTICAL_STEP), true, radius);
	}
}
