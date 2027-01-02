// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.site;

import com.fury.terramax.core.terrain.TerrainHeight;
import com.fury.terramax.core.world.TerramaxWorld;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Where the walls and towers of a castle stand, drawn by the edge of its site. Heights are in
 * blocks above the sea. How deep each part goes depends on the ground under each of its columns,
 * so it is found when it is built.
 */
public record CastlePlan(List<Wall> walls, List<Tower> towers, Tower keep, Gate gate, Court court) {
	/** Blocks that the wall keeps from the edge, and that a corner may lie off a straight line. */
	private static final double BEHIND_RIM = 2.0;
	private static final double STRAIGHT = 3.0;

	private static final double WALL_THICKNESS = 2.0;
	private static final double WALL_RUN = 6.0;
	private static final double WALL_HEIGHT = 7.0;

	private static final int TOWER_REACH = 3;
	private static final double TOWER_OVER_WALL = 5.0;
	private static final double TOWERS_APART = 12.0;

	private static final int KEEP_REACH = 5;
	private static final double KEEP_HEIGHT = 24.0;

	/** Blocks from the middle of the keep to the edge of the site: its corners, a way past them and the wall. */
	private static final double KEEP_TO_RIM = 14.0;

	private static final double GATE_HALF_WIDTH = 1.5;
	private static final double GATE_HEIGHT = 4.0;

	/** Blocks that the court is cut into the mountain at most. */
	private static final double DEEPEST_CUT = 12.0;

	/** Something that stands on a part of the ground. */
	public sealed interface Part permits Wall, Tower {
		boolean covers(int x, int z);

		int minX();

		int minZ();

		int maxX();

		int maxZ();

		double top();
	}

	/** A short level run of wall between two points of its middle line. */
	public record Wall(double fromX, double fromZ, double toX, double toZ, double top) implements Part {
		@Override
		public boolean covers(final int x, final int z) {
			return distance(x, z, fromX, fromZ, toX, toZ) <= WALL_THICKNESS / 2.0;
		}

		@Override
		public int minX() {
			return (int) Math.floor(Math.min(fromX, toX) - WALL_THICKNESS / 2.0);
		}

		@Override
		public int minZ() {
			return (int) Math.floor(Math.min(fromZ, toZ) - WALL_THICKNESS / 2.0);
		}

		@Override
		public int maxX() {
			return (int) Math.ceil(Math.max(fromX, toX) + WALL_THICKNESS / 2.0);
		}

		@Override
		public int maxZ() {
			return (int) Math.ceil(Math.max(fromZ, toZ) + WALL_THICKNESS / 2.0);
		}
	}

	/** A square tower. @param reach blocks from its middle one to its sides */
	public record Tower(int x, int z, int reach, double top) implements Part {
		@Override
		public boolean covers(final int atX, final int atZ) {
			return fromMiddle(atX, atZ) <= reach;
		}

		/** Blocks from the middle one, counted along the longer axis. */
		public int fromMiddle(final int atX, final int atZ) {
			return Math.max(Math.abs(atX - x), Math.abs(atZ - z));
		}

		@Override
		public int minX() {
			return x - reach;
		}

		@Override
		public int minZ() {
			return z - reach;
		}

		@Override
		public int maxX() {
			return x + reach;
		}

		@Override
		public int maxZ() {
			return z + reach;
		}
	}

	/**
	 * The way through the wall.
	 *
	 * @param alongX which way the wall runs there, as a vector of length 1
	 * @param floor  height of the ground to walk on
	 */
	public record Gate(double x, double z, double alongX, double alongZ, double floor) {
		/** Whether a column of the wall is open between the floor and {@link #ceiling}. */
		public boolean opens(final int atX, final int atZ) {
			double east = atX - x;
			double south = atZ - z;

			return Math.abs(east * alongX + south * alongZ) <= GATE_HALF_WIDTH
					&& Math.abs(east * alongZ - south * alongX) <= WALL_THICKNESS;
		}

		public double ceiling() {
			return floor + GATE_HEIGHT;
		}
	}

	/**
	 * The ground inside the walls. It is cut down towards the level of the gate where it is higher, and never filled.
	 *
	 * @param cornersX where the wall turns, in order around the castle
	 * @param floor    height of the ground at the gate
	 */
	public record Court(List<Double> cornersX, List<Double> cornersZ, double floor) {
		public boolean contains(final int x, final int z) {
			boolean inside = false;

			for (int i = 0, before = cornersX.size() - 1; i < cornersX.size(); before = i++) {
				double south = cornersZ.get(i);
				double southBefore = cornersZ.get(before);

				if (south > z != southBefore > z && x < cornersX.get(i)
						+ (cornersX.get(before) - cornersX.get(i)) * (z - south) / (southBefore - south)) {
					inside = !inside;
				}
			}

			return inside;
		}

		/** Height of the ground once the court is made, for a place inside it or a part beside it. */
		public double groundAt(final double ground) {
			return Math.max(Math.min(ground, floor), ground - DEEPEST_CUT);
		}
	}

	private record Point(double x, double z) {
		double to(final Point other) {
			return Math.hypot(other.x - x, other.z - z);
		}

		Point towards(final Point other, final double share) {
			return new Point(x + (other.x - x) * share, z + (other.z - z) * share);
		}
	}

	/** Draws the plan for a site whose ground is solved. */
	public static CastlePlan on(final TerramaxWorld world, final CastleSite site) {
		TerrainHeight ground = world.terrain();
		List<Point> corners = corners(site);
		List<Wall> walls = new ArrayList<>();

		for (int i = 0; i < corners.size(); i++) {
			addWalls(walls, ground, corners.get(i), corners.get((i + 1) % corners.size()));
		}

		Gate gate = gate(ground, site, corners);
		Court court = new Court(corners.stream().map(Point::x).toList(), corners.stream().map(Point::z).toList(),
				gate.floor());

		return new CastlePlan(List.copyOf(walls), towers(corners, walls), keep(ground, site), gate, court);
	}

	/** Every part, those that hide others first. */
	public List<Part> parts() {
		List<Part> parts = new ArrayList<>();
		parts.add(keep);
		parts.addAll(towers);
		walls.stream().sorted(Comparator.comparingDouble(Wall::top).reversed()).forEach(parts::add);

		return parts;
	}

	private static List<Point> corners(final CastleSite site) {
		List<Point> corners = new ArrayList<>();

		for (int d = 0; d < CastleSite.DIRECTIONS; d++) {
			double out = site.rim()[d] - BEHIND_RIM;
			corners.add(new Point(
					site.x() + out * CastleSite.eastOf(d), site.z() + out * CastleSite.southOf(d)));
		}

		while (corners.size() > 3) {
			int flattest = flattest(corners);

			if (bend(corners, flattest) > STRAIGHT) {
				break;
			}

			corners.remove(flattest);
		}

		return corners;
	}

	private static int flattest(final List<Point> corners) {
		int flattest = 0;

		for (int i = 1; i < corners.size(); i++) {
			if (bend(corners, i) < bend(corners, flattest)) {
				flattest = i;
			}
		}

		return flattest;
	}

	/** How far a corner lies from the straight line between its neighbours. */
	private static double bend(final List<Point> corners, final int i) {
		Point before = corners.get(Math.floorMod(i - 1, corners.size()));
		Point after = corners.get((i + 1) % corners.size());

		return distance(corners.get(i).x, corners.get(i).z, before.x, before.z, after.x, after.z);
	}

	private static void addWalls(
			final List<Wall> walls, final TerrainHeight ground, final Point from, final Point to) {
		int runs = Math.max(1, (int) Math.round(from.to(to) / WALL_RUN));

		for (int i = 0; i < runs; i++) {
			Point start = from.towards(to, (double) i / runs);
			Point end = from.towards(to, (i + 1.0) / runs);
			Wall unraised = new Wall(start.x, start.z, end.x, end.z, 0.0);
			walls.add(new Wall(start.x, start.z, end.x, end.z, highestUnder(ground, unraised) + WALL_HEIGHT));
		}
	}

	private static double highestUnder(final TerrainHeight ground, final Part part) {
		double highest = Double.NEGATIVE_INFINITY;

		for (int x = part.minX(); x <= part.maxX(); x++) {
			for (int z = part.minZ(); z <= part.maxZ(); z++) {
				if (part.covers(x, z)) {
					highest = Math.max(highest, ground.heightAt(x, z));
				}
			}
		}

		return highest;
	}

	private static List<Tower> towers(final List<Point> corners, final List<Wall> walls) {
		List<Tower> towers = new ArrayList<>();

		for (Point corner : corners) {
			int x = (int) Math.round(corner.x);
			int z = (int) Math.round(corner.z);

			if (towers.stream().anyMatch(other -> Math.hypot(other.x() - x, other.z() - z) < TOWERS_APART)) {
				continue;
			}

			double wallTop = walls.stream()
					.filter(wall -> distance(x, z, wall.fromX(), wall.fromZ(), wall.toX(), wall.toZ()) <= TOWER_REACH)
					.mapToDouble(Wall::top).max().orElseThrow();
			towers.add(new Tower(x, z, TOWER_REACH, wallTop + TOWER_OVER_WALL));
		}

		return List.copyOf(towers);
	}

	/** On the highest ground that leaves room to walk around it. */
	private static Tower keep(final TerrainHeight ground, final CastleSite site) {
		int furthest = (int) Arrays.stream(site.rim()).max().orElseThrow();
		int bestX = site.x();
		int bestZ = site.z();

		for (int x = site.x() - furthest; x <= site.x() + furthest; x++) {
			for (int z = site.z() - furthest; z <= site.z() + furthest; z++) {
				if (site.edgeTowards(x, z) - Math.hypot(x - site.x(), z - site.z()) >= KEEP_TO_RIM
						&& ground.heightAt(x, z) > ground.heightAt(bestX, bestZ)) {
					bestX = x;
					bestZ = z;
				}
			}
		}

		return new Tower(bestX, bestZ, KEEP_REACH, ground.heightAt(bestX, bestZ) + KEEP_HEIGHT);
	}

	/** The gate goes where the wall crosses the approach, clear of the towers at the ends of that side. */
	private static Gate gate(final TerrainHeight ground, final CastleSite site, final List<Point> corners) {
		Point middle = new Point(site.x(), site.z());
		double reach = site.rim()[site.approach()];
		Point out = new Point(site.x() + reach * CastleSite.eastOf(site.approach()),
				site.z() + reach * CastleSite.southOf(site.approach()));
		Point from = corners.getLast();
		Point to = corners.getFirst();

		for (int i = 0; i + 1 < corners.size(); i++) {
			if (sideDistance(corners.get(i), corners.get(i + 1), out) < sideDistance(from, to, out)) {
				from = corners.get(i);
				to = corners.get(i + 1);
			}
		}

		double length = from.to(to);
		double clear = Math.min(0.5, (TOWER_REACH + GATE_HALF_WIDTH + 1.0) / length);
		Point at = from.towards(to, Math.clamp(shareAlong(from, to, out), clear, 1.0 - clear));
		double alongX = (to.x - from.x) / length;
		double alongZ = (to.z - from.z) / length;
		double inward = Math.signum((middle.x - at.x) * -alongZ + (middle.z - at.z) * alongX);

		// The floor is level with the ground just outside, so that the way in needs no step.
		double floor = ground.heightAt(
				at.x + inward * alongZ * WALL_THICKNESS, at.z - inward * alongX * WALL_THICKNESS);

		return new Gate(at.x, at.z, alongX, alongZ, floor);
	}

	private static double sideDistance(final Point from, final Point to, final Point point) {
		return distance(point.x, point.z, from.x, from.z, to.x, to.z);
	}

	private static double shareAlong(final Point from, final Point to, final Point point) {
		double length = from.to(to);

		return ((point.x - from.x) * (to.x - from.x) + (point.z - from.z) * (to.z - from.z)) / (length * length);
	}

	/** Blocks from a point to the nearest point of a line between two others. */
	private static double distance(
			final double x, final double z,
			final double fromX, final double fromZ, final double toX, final double toZ) {
		double east = toX - fromX;
		double south = toZ - fromZ;
		double squared = east * east + south * south;
		double share = squared == 0.0 ? 0.0
				: Math.clamp(((x - fromX) * east + (z - fromZ) * south) / squared, 0.0, 1.0);

		return Math.hypot(x - fromX - share * east, z - fromZ - share * south);
	}
}
