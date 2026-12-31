// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

/**
 * Worlds taller than 256 blocks. Knows nothing of the terrain: a world type asks for a height by
 * implementing {@link com.fury.terramax.height.TallWorldType}, and every other world keeps the
 * game's own 256.
 */
package com.fury.terramax.height;
