package com.etheller.warsmash.corpus;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeoutException;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;

import mpq.MPQArchive;

/**
 * Damages the files of small maps (cut short, bytes changed, lengths made wrong) and reads them again. A reader is
 * to refuse a file it cannot read with an exception that tells so: not to hang, to run out of memory, to overflow
 * its stack or to fail somewhere that has nothing to do with the file.
 */
final class Fuzzer {
	enum Outcome {
		/** the damage did not matter to the reader */
		PARSED,
		/** an exception that says what is wrong */
		CLEAR,
		/** a NullPointerException, an index out of range, a bad cast: the file was not checked */
		UNCLEAR,
		HANG, OOM, STACK
	}

	static final int VARIANTS = 10;
	private static final long MAX_FILE = 4L << 20;
	private static final long MAX_ARCHIVE = 24L << 20;

	private Fuzzer() {
	}

	/** @return a description of the damage, which the report shows */
	static String mutate(final byte[] data, final int variant, final Random random, final byte[][] result,
			final boolean archive) {
		byte[] bytes = data.clone();
		String what;
		final int length = bytes.length;
		switch (variant % VARIANTS) {
		case 0: {
			final int cut = length == 0 ? 0 : random.nextInt(length);
			bytes = Arrays.copyOf(bytes, cut);
			what = "truncate to " + cut;
			break;
		}
		case 1: {
			final int cut = Math.min(length, random.nextInt(4));
			bytes = Arrays.copyOf(bytes, cut);
			what = "truncate to " + cut;
			break;
		}
		case 2: {
			final int flips = 1 + random.nextInt(16);
			for (int i = 0; (i < flips) && (length > 0); i++) {
				bytes[position(random, length, archive)] = (byte) random.nextInt(256);
			}
			what = "change " + flips + " bytes";
			break;
		}
		case 3:
			what = putInt(bytes, random, 0x7FFFFFFF, archive);
			break;
		case 4:
			what = putInt(bytes, random, 0xFFFFFFFF, archive);
			break;
		case 5:
			what = putInt(bytes, random, 0, archive);
			break;
		case 6: {
			final byte[] more = new byte[64];
			random.nextBytes(more);
			final byte[] joined = Arrays.copyOf(bytes, length + more.length);
			System.arraycopy(more, 0, joined, length, more.length);
			bytes = joined;
			what = "append 64 bytes";
			break;
		}
		case 7:
			what = putInt(bytes, random, 0x10000000, archive);
			break;
		case 8: {
			if (length > 0) {
				final int from = position(random, length, archive);
				final int to = Math.min(length, from + 1 + random.nextInt(64));
				Arrays.fill(bytes, from, to, (byte) 0);
				what = "zero " + from + ".." + to;
			}
			else {
				what = "empty";
			}
			break;
		}
		default: {
			if (length > 16) {
				final int from = position(random, length, archive);
				final int span = Math.min(length - from, 1 + random.nextInt(32));
				final int to = random.nextInt(length - span + 1);
				System.arraycopy(data, from, bytes, to, span);
				what = "copy " + span + " bytes from " + from + " to " + to;
			}
			else {
				what = "unchanged";
			}
			break;
		}
		}
		result[0] = bytes;
		return what;
	}

	/** Where a change lands: anywhere, and for an archive more often at its header and at the tables near its end. */
	private static int position(final Random random, final int length, final boolean archive) {
		if (archive && (length > 4096)) {
			switch (random.nextInt(4)) {
			case 0:
				return random.nextInt(64);
			case 1:
				return length - 1 - random.nextInt(Math.min(length, 8192));
			default:
				break;
			}
		}
		return random.nextInt(length);
	}

	private static String putInt(final byte[] bytes, final Random random, final int value, final boolean archive) {
		if (bytes.length < 4) {
			return "unchanged";
		}
		final int at = position(random, bytes.length - 3, archive) & ~3;
		for (int i = 0; i < 4; i++) {
			bytes[at + i] = (byte) (value >>> (8 * i));
		}
		return String.format("int at %d = 0x%08X", at, value);
	}

	static Outcome classify(final Throwable error) {
		if (error == null) {
			return Outcome.PARSED;
		}
		if (error instanceof TimeoutException) {
			return Outcome.HANG;
		}
		Throwable root = error;
		for (int depth = 0; (root.getCause() != null) && (root.getCause() != root) && (depth < 12); depth++) {
			if ((root instanceof OutOfMemoryError) || (root instanceof StackOverflowError)) {
				break;
			}
			root = root.getCause();
		}
		if (root instanceof OutOfMemoryError) {
			return Outcome.OOM;
		}
		if (root instanceof StackOverflowError) {
			return Outcome.STACK;
		}
		if ((root instanceof NullPointerException) || (root instanceof IndexOutOfBoundsException)
				|| (root instanceof ClassCastException) || (root instanceof NegativeArraySizeException)
				|| (root instanceof ArithmeticException) || (root instanceof java.nio.BufferUnderflowException)
				|| (root instanceof java.nio.BufferOverflowException)
				|| ((root instanceof Error) && !(root instanceof AssertionError))) {
			return Outcome.UNCLEAR;
		}
		return Outcome.CLEAR;
	}

	/** Reads a whole archive from memory: its tables, its listfile and every file in it. */
	static void readArchive(final byte[] bytes) throws Exception {
		final SeekableInMemoryByteChannel channel = new SeekableInMemoryByteChannel(bytes);
		final MpqDataSource source = new MpqDataSource(new MPQArchive(channel), channel);
		try {
			final Collection<String> listed = source.getListfile();
			if (listed != null) {
				int count = 0;
				for (final String name : listed) {
					if ((++count > 300) || !source.has(name)) {
						continue;
					}
					try (InputStream stream = source.getResourceAsStream(name)) {
						final byte[] buffer = new byte[1 << 16];
						while (stream.read(buffer) != -1) {
							// only the reading is wanted
						}
					}
				}
			}
		}
		finally {
			source.close();
		}
	}

	private static byte[] readAll(final DataSource source, final String path) throws IOException {
		try (InputStream stream = source.getResourceAsStream(path)) {
			final ByteArrayOutputStream out = new ByteArrayOutputStream();
			stream.transferTo(out);
			return out.toByteArray();
		}
	}

	static void run(final Env env, final List<File> maps, final Path out, final int mutants, final long seed,
			final long timeout) throws Exception {
		final Path csv = out.resolve("fuzz.csv");
		try (BufferedWriter writer = Files.newBufferedWriter(csv, StandardCharsets.UTF_8)) {
			for (final File map : maps) {
				System.out.println("fuzz " + map.getName());
				fuzzMap(env, map, writer, mutants, seed, timeout);
			}
			System.out.println("fuzz samples");
			fuzzSamples(env, writer, mutants, seed, timeout);
		}
	}

	/** Files that few maps carry: models, textures and tables, from the game data and written by the tests. */
	static void fuzzSamples(final Env env, final BufferedWriter writer, final int mutants, final long seed,
			final long timeout) throws Exception {
		final Map<String, byte[]> samples = new LinkedHashMap<>();
		samples.put("synthetic\\box.mdx", FixtureMaps.mdx());
		samples.put("synthetic\\pixel.tga", FixtureMaps.tga());
		samples.put("synthetic\\table.slk", FixtureMaps.text(FixtureMaps.SLK));
		samples.put("synthetic\\war3map.wts", FixtureMaps.text("STRING 1\n{\nHello\n}\n"));
		samples.put("synthetic\\war3mapMisc.txt", FixtureMaps.text("[Misc]\nFoo=1\nBar=2,3\n"));
		for (final String path : new String[] { "Units\\Human\\Footman\\Footman.mdx",
				"Abilities\\Spells\\Orc\\LightningBolt\\LightningBoltMissile.mdx",
				"Buildings\\Human\\Barracks\\Barracks.mdx", "Textures\\GenericGlow1.blp",
				"Textures\\Shockwave10.blp", "ReplaceableTextures\\TeamColor\\TeamColor00.blp",
				"ReplaceableTextures\\CommandButtons\\BTNFootman.blp",
				"ReplaceableTextures\\CommandButtons\\BTNFootman.dds", "Units\\HumanUnitFunc.txt",
				"Units\\UnitUI.slk" }) {
			try {
				if (env.base.has(path)) {
					final byte[] data = readAll(env.base, path);
					if (data.length <= MAX_FILE) {
						samples.put(path, data);
					}
				}
			}
			catch (final IOException | RuntimeException e) {
				// a sample that cannot be read is no sample
			}
		}
		final Random random = new Random(seed);
		for (final Map.Entry<String, byte[]> sample : samples.entrySet()) {
			final String name = sample.getKey();
			final Readers.Kind kind = Readers.kindOf(name);
			if (kind == Readers.Kind.NONE) {
				continue;
			}
			final String reader = Readers.readerId(kind, name);
			for (int i = 0; i < mutants; i++) {
				final byte[][] result = new byte[1][];
				final String what = mutate(sample.getValue(), i, random, result, false);
				attempt(env, writer, "(samples)", name, reader, what, timeout, () -> {
					Readers.read(kind, name, result[0], new Readers.Context());
					return null;
				});
			}
		}
	}

	/** One map: its archive, then each file that has a reader. */
	static void fuzzMap(final Env env, final File map, final BufferedWriter writer, final int mutants, final long seed,
			final long timeout) throws Exception {
		final Random random = new Random(seed ^ map.getName().hashCode());
		if (map.isFile() && (map.length() <= MAX_ARCHIVE)) {
			final byte[] archive = Files.readAllBytes(map.toPath());
			for (int i = 0; i < mutants * 2; i++) {
				final byte[][] result = new byte[1][];
				final String what = mutate(archive, i, random, result, true);
				attempt(env, writer, map.getName(), "(archive)", "mpq.archive", what, timeout,
						() -> {
							readArchive(result[0]);
							return null;
						});
			}
		}
		final War3Map open;
		try {
			open = new War3Map(env.base, map);
		}
		catch (final RuntimeException e) {
			return;
		}
		try {
			final DataSource contents = open.getMapContentsDataSource();
			final Collection<String> listed = contents.getListfile();
			final Set<String> names = new LinkedHashSet<>();
			if (listed != null) {
				for (final String name : listed) {
					names.add(name.trim());
				}
			}
			for (final String name : new String[] { "war3map.w3i", "war3map.w3e", "war3map.wpm", "war3map.doo",
					"war3mapUnits.doo", "war3map.w3r", "war3map.wts", "war3map.j", "Scripts\\war3map.j",
					"war3map.lua", "Scripts\\war3map.lua", "war3map.w3u", "war3map.w3t", "war3map.w3a", "war3map.w3b",
					"war3map.w3d", "war3map.w3q", "war3map.w3h" }) {
				if (contents.has(name)) {
					names.add(name);
				}
			}
			final Readers.Context original = new Readers.Context();
			if (contents.has("war3map.w3i")) {
				try {
					Readers.read(Readers.Kind.W3I, "war3map.w3i", readAll(contents, "war3map.w3i"), original);
				}
				catch (final Exception e) {
					// a map whose information does not read is not one to damage further
					return;
				}
			}
			final Map<Readers.Kind, Integer> perKind = new TreeMap<>();
			for (final String name : names) {
				final Readers.Kind kind = Readers.kindOf(name);
				if ((kind == Readers.Kind.NONE) || !contents.has(name)) {
					continue;
				}
				final int taken = perKind.merge(kind, 1, Integer::sum);
				// a handful of models and textures stand for all of them
				if ((taken > 3) && ((kind == Readers.Kind.MDX) || (kind == Readers.Kind.MDL)
						|| (kind == Readers.Kind.BLP) || (kind == Readers.Kind.TGA) || (kind == Readers.Kind.DDS)
						|| (kind == Readers.Kind.SLK) || (kind == Readers.Kind.TXT))) {
					continue;
				}
				final byte[] data;
				try {
					data = readAll(contents, name);
				}
				catch (final IOException | RuntimeException e) {
					continue;
				}
				if (data.length > MAX_FILE) {
					continue;
				}
				for (int i = 0; i < mutants; i++) {
					final byte[][] result = new byte[1][];
					final String what = mutate(data, i, random, result, false);
					final Readers.Context context = new Readers.Context();
					context.w3i = original.w3i;
					context.mapWidth = original.mapWidth;
					context.mapHeight = original.mapHeight;
					attempt(env, writer, map.getName(), name, Readers.readerId(kind, name), what, timeout, () -> {
						Readers.read(kind, name, result[0], context);
						return null;
					});
				}
			}
		}
		finally {
			open.close();
		}
	}

	private static void attempt(final Env env, final BufferedWriter writer, final String map, final String file,
			final String reader, final String what, final long timeout, final java.util.concurrent.Callable<Void> body)
			throws IOException {
		final long start = System.nanoTime();
		Throwable error = null;
		try {
			env.guard.call(body, timeout);
		}
		catch (final Throwable e) {
			error = e;
		}
		final Outcome outcome = classify(error);
		if ((outcome == Outcome.OOM) || (outcome == Outcome.STACK)) {
			System.gc();
		}
		final long millis = (System.nanoTime() - start) / 1_000_000;
		final Finding finding = error == null ? null : Finding.failure(reader, file, error, millis);
		writer.write(Csv.line(map, file, reader, what, outcome, finding == null ? "" : finding.exception,
				finding == null ? "" : finding.message, finding == null ? "" : finding.frames, millis));
		writer.newLine();
		writer.flush();
	}

	static String summary(final List<List<String>> rows) {
		final StringBuilder text = new StringBuilder("== fuzz: damaged files read again ==\n");
		final Map<String, int[]> perReader = new TreeMap<>();
		final Map<String, List<List<String>>> groups = new LinkedHashMap<>();
		final Outcome[] outcomes = Outcome.values();
		for (final List<String> row : rows) {
			final Outcome outcome = Outcome.valueOf(row.get(4));
			perReader.computeIfAbsent(row.get(2), k -> new int[outcomes.length])[outcome.ordinal()]++;
			if ((outcome != Outcome.PARSED) && (outcome != Outcome.CLEAR)) {
				final String signature = outcome + " | " + row.get(2) + " | " + row.get(5) + " | "
						+ row.get(6).replaceAll("(?<![A-Za-z])[0-9]+", "#") + " | " + row.get(7);
				groups.computeIfAbsent(signature, k -> new ArrayList<>()).add(row);
			}
		}
		text.append(String.format("%-14s", "READER"));
		for (final Outcome outcome : outcomes) {
			text.append(String.format(" %8s", outcome));
		}
		text.append('\n');
		final int[] total = new int[outcomes.length];
		for (final var entry : perReader.entrySet()) {
			text.append(String.format("%-14s", entry.getKey()));
			for (int i = 0; i < outcomes.length; i++) {
				text.append(String.format(" %8d", entry.getValue()[i]));
				total[i] += entry.getValue()[i];
			}
			text.append('\n');
		}
		text.append(String.format("%-14s", "ALL"));
		for (final int count : total) {
			text.append(String.format(" %8d", count));
		}
		text.append("\n\n== fuzz findings (not a clear refusal), most first ==\n");
		final List<Map.Entry<String, List<List<String>>>> sorted = new ArrayList<>(groups.entrySet());
		sorted.sort((a, b) -> Integer.compare(b.getValue().size(), a.getValue().size()));
		int shown = 0;
		for (final var entry : sorted) {
			if (++shown > 30) {
				break;
			}
			text.append(String.format("%5d  %s%n", entry.getValue().size(), entry.getKey()));
			final List<List<String>> examples = entry.getValue();
			for (int i = 0; (i < 2) && (i < examples.size()); i++) {
				text.append("        e.g. ").append(examples.get(i).get(0)).append(" :: ").append(examples.get(i).get(1))
						.append(" [").append(examples.get(i).get(3)).append("] ").append(examples.get(i).get(8))
						.append(" ms\n");
			}
		}
		final String lower = text.toString().toLowerCase(Locale.ROOT);
		return lower.isEmpty() ? "" : text.toString();
	}
}
