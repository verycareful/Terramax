// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.sim;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.util.OptionalDouble;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * The bottom strip: where the cursor is and what is under it.
 *
 * <p>Answers the question the old viewer could not: "what am I looking at". Position,
 * height, crust, region type and the current scale, live under the pointer.
 */
public final class StatusBar extends JPanel {
	private static final Color BACKGROUND = new Color(34, 38, 46);
	private static final Color TEXT = new Color(196, 204, 218);

	private final JLabel cursor = new JLabel();
	private final JLabel render = new JLabel();

	public StatusBar() {
		setLayout(new BorderLayout());
		setBackground(BACKGROUND);
		setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));

		Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 11);

		cursor.setFont(mono);
		cursor.setForeground(TEXT);

		render.setFont(mono);
		render.setForeground(TEXT);
		render.setHorizontalAlignment(JLabel.RIGHT);

		add(cursor, BorderLayout.WEST);
		add(render, BorderLayout.EAST);

		showHint();
	}

	/**
	 * Shown when the cursor is off the map, so the strip is never blank.
	 *
	 * <p>Lists the gestures, because there are no mode buttons left to advertise them.
	 * Shift-drag in particular is undiscoverable otherwise, which was the stated reason
	 * the modal buttons existed. The answer is to say so here rather than to spend three
	 * toolbar buttons and a persistent mode on it.
	 */
	public void showHint() {
		cursor.setText("drag to pan    wheel to zoom    double click to centre    "
				+ "shift-drag for a cross section");
	}

	/**
	 * Reports what sits under the cursor.
	 *
	 * <p>Evaluates the terrain once per mouse move, on the window's own thread. The height
	 * is the finished one where erosion is already solved. Elsewhere it is the ground
	 * before erosion, marked with a tilde.
	 */
	public void showPoint(final TerrainModel.Snapshot world, final double worldX, final double worldZ) {
		var plate = world.plates().sample(worldX, worldZ);
		var region = world.regions().sample(worldX, worldZ, plate.crust().crustType()).region();
		// Never waits for erosion, which would freeze the window for seconds.
		OptionalDouble finished = world.terrain().heightIfSolved(worldX, worldZ);
		double height = finished.orElseGet(() -> world.coarse().heightAt(worldX, worldZ));

		// The canonical lattice, not the render's coarsened one, so the readout is
		// the number the game would produce rather than the number the picture shows.
		var surface = world.moisture().surfaceClimate();
		var air = surface.moisture().at(worldX, worldZ);

		double celsius = surface.at(worldX, worldZ, height);
		double anomaly = surface.airAnomaly(worldX, worldZ);

		cursor.setText(String.format(
				"x %,.0f   z %,.0f   y %s%,.0f   %.1f C%s   lat %.2f   rain %.2f   rh %.0f%%"
						+ "   %s   %s   plate %d,%d",
				worldX, worldZ, finished.isPresent() ? "" : "~", height, celsius,
				Math.abs(anomaly) < 0.5 ? "" : String.format(" (%+.1f foehn)", anomaly),
				world.temperature().latitude(worldZ),
				air.precipitation(), air.humidity() * 100,
				plate.crust().crustType().name().toLowerCase(),
				region.type().name().toLowerCase().replace('_', ' '),
				plate.plate().cellX(), plate.plate().cellZ()));
	}

	/**
	 * Reports what was just drawn, and how finished it is.
	 *
	 * <p>Says the level explicitly rather than only tagging coarse frames as drafts. A
	 * ladder means most frames on screen are intermediate, and "3 of 5" tells you the
	 * picture is still coming where "draft" only tells you it is not the final one.
	 *
	 * <p>Also says <b>which surface</b> is on screen. The renderer drops erosion once a
	 * pixel is wider than its grid, and drops the river carve entirely once a pixel is
	 * wider than the valley a river cuts. Both are correct and both are invisible, and
	 * a substitution nobody can see is how a render ends up lying about what it shows.
	 * It matters more here than it looks: the ladder can cross a threshold partway up,
	 * so a picture can gain valleys as it sharpens rather than merely getting crisper.
	 */
	public void showRender(
			final TerrainModel.Snapshot world, final MapView view,
			final long elapsedMs, final int level, final int levels) {
		render.setText(String.format("%,.0f blocks   %,.2f blocks/px   level %d of %d   %d ms   %s",
				view.spanBlocks(), view.blocksPerPixel(), level, levels, elapsedMs,
				world.surfaceName(view.blocksPerPixel())));
	}

	private static final long serialVersionUID = 1L;
}
