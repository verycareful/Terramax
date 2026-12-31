// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/** What lies on top of the rock. */
public enum Cover {
	/** Nothing: the rock itself shows. */
	NONE,
	/** Soil held by grass. */
	GRASS,
	/** Soil too dry or too cold for grass to close over. */
	BARE_SOIL,
	SAND,
	GRAVEL,
	/** Pebbles and coarse sand left where wind has carried the fine sand off. */
	DESERT_GRAVEL,
	MUD,
	CLAY
}
