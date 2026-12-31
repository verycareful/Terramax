// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.commons.RemappingClassAdapter;

/** The game as players have it, with the names that Forge gives its classes while it runs. */
final class ShippedGame implements Closeable {
	private static final int BUFFER = 8192;

	private final JarFile jar;
	/** From the names in the jar, with slashes. A member's key is its class, a slash and its name. */
	private final Map<String, String> classes = new HashMap<>();
	private final Map<String, String> fields = new HashMap<>();
	private final Map<String, String> methods = new HashMap<>();
	private final Map<String, String> inJar = new HashMap<>();
	private final Map<String, ClassReader> parents = new HashMap<>();

	private final Remapper names = new Remapper() {
		@Override
		public String map(String name) {
			return classes.getOrDefault(name, name);
		}

		@Override
		public String mapFieldName(String owner, String name, String descriptor) {
			return inherited(fields, owner, "/" + name, name);
		}

		@Override
		public String mapMethodName(String owner, String name, String descriptor) {
			return inherited(methods, owner, "/" + name + descriptor, name);
		}
	};

	ShippedGame(File game, File mappings) throws IOException {
		jar = new JarFile(game);
		for (String line : Files.readAllLines(mappings.toPath())) {
			String[] part = line.split(" ");
			if (part[0].equals("CL:")) {
				classes.put(part[1], part[2]);
				inJar.put(part[2], part[1]);
			} else if (part[0].equals("FD:")) {
				fields.put(part[1], lastName(part[2]));
			} else if (part[0].equals("MD:")) {
				methods.put(part[1] + part[2], lastName(part[3]));
			}
		}
	}

	/** @param name what the class is called while the game runs, with slashes */
	byte[] read(String name) {
		ClassWriter writer = new ClassWriter(0);
		open(inJar.getOrDefault(name, name)).accept(new RemappingClassAdapter(writer, names), ClassReader.EXPAND_FRAMES);
		return writer.toByteArray();
	}

	private String inherited(Map<String, String> members, String owner, String member, String unnamed) {
		for (String at = owner; at != null && jar.getEntry(at + ".class") != null; at = superName(at)) {
			String found = members.get(at + member);
			if (found != null) {
				return found;
			}
		}
		return unnamed;
	}

	private String superName(String name) {
		return parents.computeIfAbsent(name, this::open).getSuperName();
	}

	private ClassReader open(String name) {
		ZipEntry entry = jar.getEntry(name + ".class");
		if (entry == null) {
			throw new AssertionError(name + " is not in " + jar.getName());
		}
		try (InputStream in = jar.getInputStream(entry)) {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buffer = new byte[BUFFER];
			for (int count = in.read(buffer); count >= 0; count = in.read(buffer)) {
				out.write(buffer, 0, count);
			}
			return new ClassReader(out.toByteArray());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static String lastName(String path) {
		return path.substring(path.lastIndexOf('/') + 1);
	}

	@Override
	public void close() throws IOException {
		jar.close();
	}
}
