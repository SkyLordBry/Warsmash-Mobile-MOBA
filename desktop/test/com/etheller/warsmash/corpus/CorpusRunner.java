package com.etheller.warsmash.corpus;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.etheller.warsmash.datasources.DataSource;

/**
 * Pushes every map it is given through the readers of the engine without starting a game, and writes down which
 * file failed in which reader and where. Desktop only; nothing of it is in the Android build.
 *
 * <pre>
 * --maps PATH      a map, a folder map or a folder to look through (repeatable)
 * --ini FILE       the warsmash ini whose data sources are the game data (default: none, maps alone)
 * --out DIR        where the reports go
 * --filter TEXT    only maps whose path has this text (repeatable: any of them)
 * --limit N        only the first N maps
 * --resume         leave out the maps the report of an earlier run already has
 * --no-game-assets do not read the files of the game that objects and models name
 * --timeout MS     time limit of one reader on one file (default 120000)
 * --max-mb MB      files over this size are extracted but not given to a reader (default 96)
 * --fuzz N         after the maps, damage the N smallest maps that read cleanly and read them again
 * --mutants K      damaged copies per file in the fuzz (default 12)
 * --seed S         seed of the damage (default 1126)
 * --fuzz-timeout MS time limit of one damaged file (default 10000)
 * --summary-only   write the summary of the reports in DIR and stop
 * </pre>
 */
public final class CorpusRunner {
	private CorpusRunner() {
	}

	static final class Options {
		final List<String> maps = new ArrayList<>();
		final List<String> filters = new ArrayList<>();
		String ini;
		String out = "corpus-out";
		int limit = Integer.MAX_VALUE;
		boolean resume;
		boolean gameAssets = true;
		long timeout = 120_000;
		long maxMb = 96;
		int fuzz;
		int mutants = 12;
		long seed = 1126;
		long fuzzTimeout = 10_000;
		boolean summaryOnly;
		int maxObjects = 4000;
	}

	public static void main(final String[] args) throws Exception {
		final Options options = parse(args);
		final Path out = Paths.get(options.out);
		Files.createDirectories(out);
		if (options.summaryOnly) {
			Summary.write(out);
			return;
		}
		final DataSource base = options.ini != null ? Env.openIni(new File(options.ini)) : new EmptyData();
		final Env env = new Env(base, options.timeout, options.timeout * 5, options.maxMb << 20, options.maxObjects,
				options.gameAssets);
		final int status = run(options, env, out);
		Summary.write(out);
		System.out.flush();
		// Threads of readers that never returned are daemons, but the data sources may hold files open.
		System.exit(status);
	}

	static int run(final Options options, final Env env, final Path out) throws Exception {
		final long runStart = System.nanoTime();
		final List<File> maps = discover(options);
		final Set<String> done = new HashSet<>();
		final Path mapsCsv = out.resolve("maps.csv");
		final Path findingsCsv = out.resolve("findings.csv");
		if (options.resume && Files.exists(mapsCsv)) {
			for (final String line : Files.readAllLines(mapsCsv, StandardCharsets.UTF_8)) {
				done.add(Csv.parse(line).get(0));
			}
		}
		else {
			Files.deleteIfExists(mapsCsv);
			Files.deleteIfExists(findingsCsv);
		}
		System.out.println("corpus: " + maps.size() + " maps, " + done.size() + " already done");
		try (BufferedWriter mapsOut = Files.newBufferedWriter(mapsCsv, StandardCharsets.UTF_8,
				java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
				BufferedWriter findingsOut = Files.newBufferedWriter(findingsCsv, StandardCharsets.UTF_8,
						java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)) {
			if (!options.resume) {
				for (final Finding finding : env.setupFindings) {
					writeFinding(findingsOut, "(setup)", finding);
				}
				findingsOut.flush();
			}
			int index = 0;
			for (final File map : maps) {
				index++;
				if (done.contains(map.getPath())) {
					continue;
				}
				final MapProbe.Report report = new MapProbe(env).probe(map);
				writeReport(mapsOut, findingsOut, report);
				System.out.println(index + "/" + maps.size() + " " + report.status() + " " + report.millis + " ms "
						+ report.peakHeapMb + " MB " + map.getName());
				if ((index % 25) == 0) {
					System.gc();
				}
			}
		}
		final long mapsEnd = System.nanoTime();
		if (options.fuzz > 0) {
			Fuzzer.run(env, smallest(out, options.fuzz), out, options.mutants, options.seed, options.fuzzTimeout);
		}
		final long end = System.nanoTime();
		final String report = "maps " + maps.size() + "\nmaps wall seconds " + (mapsEnd - runStart) / 1_000_000_000L
				+ "\nfuzz wall seconds " + (end - mapsEnd) / 1_000_000_000L + "\nJVM max heap MB "
				+ (Runtime.getRuntime().maxMemory() >> 20) + "\nabandoned reader threads " + env.guard.abandoned()
				+ "\n";
		Files.write(out.resolve("run.txt"), report.getBytes(StandardCharsets.UTF_8));
		return 0;
	}

	private static void writeFinding(final BufferedWriter out, final String map, final Finding finding)
			throws IOException {
		out.write(Csv.line(map, finding.reader, finding.file, finding.status, finding.exception, finding.message,
				finding.frames, finding.millis));
		out.newLine();
	}

	private static void writeReport(final BufferedWriter mapsOut, final BufferedWriter findingsOut,
			final MapProbe.Report report) throws IOException {
		final TreeMap<String, int[]> perReader = new TreeMap<>();
		int failures = 0;
		for (final Finding finding : report.findings) {
			final int[] counts = perReader.computeIfAbsent(finding.reader, k -> new int[4]);
			switch (finding.status) {
			case OK:
				counts[0]++;
				break;
			case WARN:
				counts[1]++;
				break;
			case FAIL:
			case TIMEOUT:
				counts[2]++;
				failures++;
				break;
			default:
				counts[3]++;
				break;
			}
			if (finding.status != Finding.Status.OK) {
				writeFinding(findingsOut, report.path, finding);
			}
		}
		final StringBuilder readers = new StringBuilder();
		for (final var entry : perReader.entrySet()) {
			if (readers.length() > 0) {
				readers.append(';');
			}
			final int[] c = entry.getValue();
			readers.append(entry.getKey()).append(':').append(c[0]).append(':').append(c[1]).append(':').append(c[2])
					.append(':').append(c[3]);
		}
		mapsOut.write(Csv.line(report.path, report.size, report.status(), report.millis, report.peakHeapMb,
				report.files, report.fileBytes, report.refsChecked, report.refsMissing, failures, readers));
		mapsOut.newLine();
		findingsOut.flush();
		mapsOut.flush();
	}

	/** Maps that read without a failure and are small enough for many rereads, spread over their sizes. */
	private static List<File> smallest(final Path out, final int count) throws IOException {
		final List<String[]> rows = new ArrayList<>();
		for (final String line : Files.readAllLines(out.resolve("maps.csv"), StandardCharsets.UTF_8)) {
			final List<String> fields = Csv.parse(line);
			final long size = Long.parseLong(fields.get(1));
			if (fields.get(2).equals("OK") && (size > 0) && (size <= (12L << 20))) {
				rows.add(new String[] { fields.get(0), fields.get(1) });
			}
		}
		rows.sort((a, b) -> Long.compare(Long.parseLong(a[1]), Long.parseLong(b[1])));
		final List<File> files = new ArrayList<>();
		for (int i = 0; (i < count) && !rows.isEmpty(); i++) {
			files.add(new File(rows.get((int) ((long) i * rows.size() / count))[0]));
		}
		return files;
	}

	static List<File> discover(final Options options) throws IOException {
		final List<File> maps = new ArrayList<>();
		for (final String root : options.maps) {
			final Path start = Paths.get(root);
			if (!Files.exists(start)) {
				System.err.println("corpus: " + root + " does not exist");
				continue;
			}
			try (Stream<Path> walk = Files.walk(start)) {
				walk.forEach(path -> {
					final String name = path.getFileName() == null ? "" : path.getFileName().toString().toLowerCase(Locale.ROOT);
					if (name.endsWith(".w3x") || name.endsWith(".w3m") || name.endsWith(".w3n")) {
						maps.add(path.toFile());
					}
				});
			}
		}
		// the files inside a folder map are not maps of their own
		final List<File> kept = new ArrayList<>();
		final List<File> folders = new ArrayList<>();
		for (final File map : maps) {
			if (map.isDirectory()) {
				folders.add(map);
			}
		}
		for (final File map : maps) {
			boolean inside = false;
			for (final File folder : folders) {
				if (!folder.equals(map) && map.getPath().startsWith(folder.getPath() + File.separator)) {
					inside = true;
					break;
				}
			}
			if (!inside && (options.filters.isEmpty() || matches(map, options.filters))) {
				kept.add(map);
			}
		}
		Collections.sort(kept);
		return kept.size() > options.limit ? new ArrayList<>(kept.subList(0, options.limit)) : kept;
	}

	private static boolean matches(final File map, final List<String> filters) {
		final String path = map.getPath().toLowerCase(Locale.ROOT);
		for (final String filter : filters) {
			if (path.contains(filter.toLowerCase(Locale.ROOT))) {
				return true;
			}
		}
		return false;
	}

	static Options parse(final String[] args) {
		final Options options = new Options();
		for (int i = 0; i < args.length; i++) {
			final String arg = args[i];
			switch (arg) {
			case "--maps":
				options.maps.add(args[++i]);
				break;
			case "--ini":
				options.ini = args[++i];
				break;
			case "--out":
				options.out = args[++i];
				break;
			case "--filter":
				options.filters.add(args[++i]);
				break;
			case "--limit":
				options.limit = Integer.parseInt(args[++i]);
				break;
			case "--resume":
				options.resume = true;
				break;
			case "--no-game-assets":
				options.gameAssets = false;
				break;
			case "--timeout":
				options.timeout = Long.parseLong(args[++i]);
				break;
			case "--max-mb":
				options.maxMb = Long.parseLong(args[++i]);
				break;
			case "--fuzz":
				options.fuzz = Integer.parseInt(args[++i]);
				break;
			case "--mutants":
				options.mutants = Integer.parseInt(args[++i]);
				break;
			case "--seed":
				options.seed = Long.parseLong(args[++i]);
				break;
			case "--fuzz-timeout":
				options.fuzzTimeout = Long.parseLong(args[++i]);
				break;
			case "--summary-only":
				options.summaryOnly = true;
				break;
			case "--max-objects":
				options.maxObjects = Integer.parseInt(args[++i]);
				break;
			default:
				throw new IllegalArgumentException("unknown option " + arg);
			}
		}
		return options;
	}

	/** The game data of a run without an ini: nothing, so the maps are read alone. */
	static final class EmptyData implements DataSource {
		@Override
		public java.io.InputStream getResourceAsStream(final String filepath) throws IOException {
			throw new IOException("no game data: " + filepath);
		}

		@Override
		public File getFile(final String filepath) throws IOException {
			throw new IOException("no game data: " + filepath);
		}

		@Override
		public File getDirectory(final String filepath) throws IOException {
			throw new IOException("no game data: " + filepath);
		}

		@Override
		public java.nio.ByteBuffer read(final String path) throws IOException {
			throw new IOException("no game data: " + path);
		}

		@Override
		public boolean has(final String filepath) {
			return false;
		}

		@Override
		public java.util.Collection<String> getListfile() {
			return Collections.emptyList();
		}

		@Override
		public void close() {
		}
	}

	static void log(final PrintStream out, final String text) {
		out.println(text);
	}
}
