package com.fury.terramax.core.fluvial;

import java.util.List;

/**
 * All rivers that end in one place.
 *
 * <p>Everything about their shape follows from the tree and the lakes of the world alone, so
 * that it comes out the same in every area that holds the tree.
 *
 * @param stems the rivers, each after the one it runs into. Once shaped, those that begin anew at a
 *              lake on their way come last
 */
record RiverTree(List<RiverStem> stems) {
}
