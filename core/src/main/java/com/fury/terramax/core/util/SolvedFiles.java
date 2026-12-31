// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.util;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * What was solved for squares of the world, in a folder, one file each.
 *
 * <p>Files lie in a folder named after everything that decides them: seed, settings
 * and the code itself. Each file starts with a digest of that name, the square's number and
 * its content, so a file that is damaged, cut short or in the wrong place is never believed.
 *
 * @param <T> what is solved for a square
 */
public final class SolvedFiles<T> implements SolvedStore<T>, AutoCloseable {
	private static final String UNFINISHED = ".tmp";

	/** What this class names its files and folders. Nothing else is ever deleted. */
	private static final Pattern FILE_NAME = Pattern.compile("-?\\d+\\.-?\\d+\\.[a-z]+(\\.tmp)?");
	private static final Pattern FOLDER_NAME = Pattern.compile("[0-9a-f]{32}");

	/** Bytes of the ground's digest that name its folder. */
	private static final int NAME_BYTES = 16;

	private final Path folder;
	private final byte[] ground;
	private final Format<T> format;
	private final BiConsumer<String, IOException> trouble;
	private boolean closed;

	/** How one kind of result is written. {@link #read} must give back the same to the last bit. */
	public interface Format<T> {
		/** Ends the names of its files. Lower case letters alone. */
		String suffix();

		void write(T solved, DataOutputStream out) throws IOException;

		T read(DataInputStream in) throws IOException;
	}

	private SolvedFiles(
			final Path folder, final byte[] ground, final Format<T> format,
			final BiConsumer<String, IOException> trouble) {
		this.folder = folder;
		this.ground = ground;
		this.format = format;
		this.trouble = trouble;
	}

	/**
	 * Opens the files of one world, and deletes those its ground no longer matches.
	 *
	 * @param parent  holds nothing but what this class puts there
	 * @param ground  names everything besides the seed that decides the ground
	 * @param trouble told of files that cannot be used or written. Never fatal: their squares
	 *                are solved again
	 */
	public static <T> SolvedFiles<T> open(
			final Path parent, final long seed, final String ground, final Format<T> format,
			final BiConsumer<String, IOException> trouble) throws IOException {
		byte[] digest = sha256()
				.digest((seed + "\n" + ground).getBytes(StandardCharsets.UTF_8));
		String name = HexFormat.of().formatHex(digest, 0, NAME_BYTES);
		Files.createDirectories(parent.resolve(name));

		for (Path other : listed(parent, FOLDER_NAME)) {
			boolean current = other.getFileName().toString().equals(name);

			for (Path file : listed(other, FILE_NAME)) {
				if (!current || file.toString().endsWith(UNFINISHED)) {
					Files.deleteIfExists(file);
				}
			}

			if (!current && isEmpty(other)) {
				Files.delete(other);
			}
		}

		return new SolvedFiles<>(parent.resolve(name), digest, format, trouble);
	}

	private static List<Path> listed(final Path folder, final Pattern names) throws IOException {
		List<Path> found = new ArrayList<>();

		try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder,
				entry -> names.matcher(entry.getFileName().toString()).matches())) {
			entries.forEach(found::add);
		}

		return found;
	}

	private static boolean isEmpty(final Path folder) throws IOException {
		try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
			return !entries.iterator().hasNext();
		}
	}

	@Override
	public Optional<T> load(final long indexX, final long indexZ) {
		Path file = file(indexX, indexZ);

		try {
			ByteBuffer content = ByteBuffer.wrap(Files.readAllBytes(file));
			byte[] expected = new byte[sha256().getDigestLength()];

			if (content.remaining() < expected.length) {
				throw new IOException("Cut short");
			}

			content.get(expected);

			if (!Arrays.equals(expected, digest(indexX, indexZ, content.duplicate()))) {
				throw new IOException("Content does not match its digest");
			}

			try (DataInputStream in = new DataInputStream(new BufferedInputStream(new InflaterInputStream(
					new ByteArrayInputStream(content.array(), content.position(), content.remaining()))))) {
				return Optional.of(format.read(in));
			}
		} catch (NoSuchFileException missing) {
			return Optional.empty();
		} catch (IOException failure) {
			trouble.accept("Cannot use " + file + ", solving it again", failure);

			return Optional.empty();
		}
	}

	@Override
	public boolean has(final long indexX, final long indexZ) {
		return Files.exists(file(indexX, indexZ));
	}

	@Override
	public void save(final long indexX, final long indexZ, final T solved) {
		Path file = file(indexX, indexZ);

		try {
			byte[] packed = packed(solved);
			byte[] digest = digest(indexX, indexZ, ByteBuffer.wrap(packed));
			replace(file, ByteBuffer.allocate(digest.length + packed.length)
					.put(digest).put(packed).array());
		} catch (IOException failure) {
			trouble.accept("Cannot write " + file, failure);
		}
	}

	private byte[] packed(final T solved) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();

		try (DataOutputStream out = new DataOutputStream(
				new BufferedOutputStream(new DeflaterOutputStream(bytes)))) {
			format.write(solved, out);
		}

		return bytes.toByteArray();
	}

	/**
	 * Writes beside the file and renames, so that no half-written one ever has its name. Its
	 * folder is not made again if it has gone, since the whole world may have been deleted.
	 */
	private synchronized void replace(final Path file, final byte[] content) throws IOException {
		if (closed) {
			return;
		}

		Path unfinished = file.resolveSibling(file.getFileName() + UNFINISHED);

		try {
			Files.write(unfinished, content);
			Files.move(unfinished, file,
					StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException failure) {
			Files.deleteIfExists(unfinished);
			throw failure;
		}
	}

	/** Waits for a file being written. Nothing is written afterwards. */
	@Override
	public synchronized void close() {
		closed = true;
	}

	private Path file(final long indexX, final long indexZ) {
		return folder.resolve(indexX + "." + indexZ + "." + format.suffix());
	}

	private byte[] digest(final long indexX, final long indexZ, final ByteBuffer content) {
		MessageDigest digest = sha256();
		digest.update(ground);
		digest.update(ByteBuffer.allocate(2 * Long.BYTES).putLong(indexX).putLong(indexZ).flip());
		digest.update(content);

		return digest.digest();
	}

	private static MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException("Every Java has SHA-256", impossible);
		}
	}
}
