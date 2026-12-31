// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.harness;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Loads the game's classes afresh, through a transformer or without one, so that one check can run
 * the patched game beside the unpatched one.
 */
final class GameLoader extends ClassLoader {
	private static final int BUFFER = 8192;
	private static final String[] AFRESH = {"net.minecraft.", "net.minecraftforge.", "com.fury.terramax."};
	private static final String[] SHARED = {"net.minecraft.launchwrapper.", "com.fury.terramax.height.patch.",
			"com.fury.terramax.height.harness."};

	private final IClassTransformer transformer;

	GameLoader(ClassLoader parent, IClassTransformer transformer) {
		super(parent);
		this.transformer = transformer;
	}

	@Override
	protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
		if (!startsWithAny(name, AFRESH) || startsWithAny(name, SHARED)) {
			return super.loadClass(name, resolve);
		}
		synchronized (getClassLoadingLock(name)) {
			Class<?> loaded = findLoadedClass(name);
			return loaded != null ? loaded : define(name);
		}
	}

	private Class<?> define(String name) throws ClassNotFoundException {
		try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
			if (in == null) {
				throw new ClassNotFoundException(name);
			}
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buffer = new byte[BUFFER];
			for (int count = in.read(buffer); count >= 0; count = in.read(buffer)) {
				out.write(buffer, 0, count);
			}
			byte[] code = transformer.transform(name, name, out.toByteArray());
			return defineClass(name, code, 0, code.length);
		} catch (IOException e) {
			throw new ClassNotFoundException(name, e);
		}
	}

	private static boolean startsWithAny(String name, String[] prefixes) {
		for (String prefix : prefixes) {
			if (name.startsWith(prefix)) {
				return true;
			}
		}
		return false;
	}
}
