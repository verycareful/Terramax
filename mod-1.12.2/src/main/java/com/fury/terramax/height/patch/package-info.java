// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

/**
 * Changes the game's own classes as they load, so that a height comes from the world and not from a
 * fixed 256. {@link com.fury.terramax.height.patch.HeightPatches} lists every change. Nothing in
 * this package may touch a game class, because loading one here would load it unpatched.
 */
package com.fury.terramax.height.patch;
