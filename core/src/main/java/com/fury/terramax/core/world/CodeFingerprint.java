// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Tells one build of this module from another.
 *
 * <p>The build writes a digest of all compiled classes next to them. Any change to the code
 * changes it, whether or not the ground changes with it.
 */
final class CodeFingerprint {
	private static final String RESOURCE = "/terramax-core.fingerprint";

	private CodeFingerprint() {
	}

	static String read() throws IOException {
		try (InputStream in = CodeFingerprint.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IOException("This build has no fingerprint of its code");
			}

			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
