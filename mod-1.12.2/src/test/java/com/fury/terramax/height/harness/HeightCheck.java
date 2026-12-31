// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.harness;

import java.io.File;
import java.util.HashMap;
import java.util.concurrent.Callable;

import com.fury.terramax.height.patch.HeightTransformer;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;

/**
 * Runs the checks of tall worlds in the real game, without a server: once patched, and where a world
 * of the usual height must not change, once more without the patches.
 */
public final class HeightCheck {
	private static final String TALL = "com.fury.terramax.height.TallWorldCheck";
	private static final String USUAL = "com.fury.terramax.height.UsualWorldCheck";
	private static final IClassTransformer UNPATCHED = (name, transformedName, code) -> code;

	private HeightCheck() {
	}

	/** @param args a folder for the worlds that the checks save */
	public static void main(String[] args) {
		int status = 0;
		try {
			check(new File(args[0]).getAbsolutePath());
		} catch (Exception | LinkageError | AssertionError e) {
			e.printStackTrace();
			status = 1;
		}
		// The game's thread for writing files never ends by itself.
		System.exit(status);
	}

	private static void check(String folder) throws Exception {
		Launch.blackboard = new HashMap<>();
		Launch.blackboard.put("fml.deobfuscatedEnvironment", true);
		String before = run(USUAL, UNPATCHED, folder);
		String after = run(USUAL, new HeightTransformer(), folder);
		if (!before.equals(after)) {
			throw new AssertionError("a world of the usual height differs: " + before + " unpatched, " + after);
		}
		System.out.println("ok: a world of the usual height stays as it was, " + after);
		System.out.println("ok: " + run(TALL, new HeightTransformer(), folder));
	}

	@SuppressWarnings("unchecked")
	private static String run(String check, IClassTransformer transformer, String folder) throws Exception {
		GameLoader loader = new GameLoader(HeightCheck.class.getClassLoader(), transformer);
		Thread.currentThread().setContextClassLoader(loader);
		Class<?> type = Class.forName(check, true, loader);
		return ((Callable<String>) type.getConstructor(String.class).newInstance(folder)).call();
	}
}
