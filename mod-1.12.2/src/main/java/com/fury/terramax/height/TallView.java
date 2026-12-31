// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ViewFrustum;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * What a player sees of a tall world. The game keeps something to draw for every section in sight,
 * from the bottom of the world to its top. That is too much for 128 sections, so a tall world is
 * drawn as far up and down as to the sides, and what is drawn moves along with the player.
 */
@SideOnly(Side.CLIENT)
public final class TallView {
	private static final int VANILLA_SECTIONS = Heights.VANILLA / Heights.SECTION;
	private static final int HALF_SECTION = Heights.SECTION / 2;

	private TallView() {
	}

	/** How many sections are drawn on top of each other. */
	public static int sections(World world, int distance) {
		return Math.min(Heights.sections(world), Math.max(VANILLA_SECTIONS, 2 * distance + 1));
	}

	/** Puts the player's section in the middle of what is drawn, as far as the world allows. */
	public static void follow(ViewFrustum view, World world, int sections) {
		Entity player = Minecraft.getMinecraft().getRenderViewEntity();
		if (player != null) {
			((ViewWindow) view).terramax$lowest(lowest(player.posY, Heights.sections(world), sections));
		}
	}

	static int lowest(double y, int inWorld, int drawn) {
		return MathHelper.clamp(MathHelper.floor(y) / Heights.SECTION - drawn / 2, 0, inWorld - drawn);
	}

	/** Each place in the list keeps its sections modulo the drawn number, as the game does to the sides. */
	public static void place(RenderChunk chunk, int x, int y, int z, ViewFrustum view, int sections) {
		int section = sectionAt(y / Heights.SECTION, ((ViewWindow) view).terramax$lowest(), sections);
		chunk.setPosition(x, section * Heights.SECTION, z);
	}

	static int sectionAt(int place, int lowest, int drawn) {
		return lowest + Math.floorMod(place - lowest, drawn);
	}

	/** Where in the list a section stands, or -1 if it isn't drawn. */
	public static int placeOf(int section, ViewFrustum view, int sections) {
		return placeOf(section, ((ViewWindow) view).terramax$lowest(), sections);
	}

	static int placeOf(int section, int lowest, int drawn) {
		return section >= lowest && section < lowest + drawn ? section % drawn : -1;
	}

	/** Inside the highest section, where the game starts to look when the player is above the world. */
	public static int insideTop(World world) {
		return Heights.of(world) - HALF_SECTION;
	}

	/** The height of the world that the player is in. */
	public static int here() {
		return Heights.of(Minecraft.getMinecraft().world);
	}

	public static double exactlyHere() {
		return here();
	}
}
