// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.terrain.HeightField;

/** Ground that has worn, before any water is laid into it. */
public interface WornGround extends HeightField {
	/** Waits until all the ground of a rectangle can be read at once. */
	void await(double west, double north, double east, double south);
}
