package com.etheller.warsmash.corpus;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** The summary of the reports a run wrote: counts per reader and the failures grouped by their cause. */
final class Summary {
	private Summary() {
	}

	private static final class Group {
		String signature;
		String status;
		int count;
		final Set<String> maps = new LinkedHashSet<>();
		final List<String[]> examples = new ArrayList<>();
		String frames = "";
	}

	static void write(final Path out) throws IOException {
		final StringBuilder text = new StringBuilder();
		final List<List<String>> maps = rows(out.resolve("maps.csv"));
		final List<List<String>> findings = rows(out.resolve("findings.csv"));
		int ok = 0;
		int warn = 0;
		int fail = 0;
		long millis = 0;
		long peak = 0;
		long bytes = 0;
		long refs = 0;
		long missing = 0;
		final TreeMap<String, long[]> readers = new TreeMap<>();
		for (final List<String> row : maps) {
			switch (row.get(2)) {
			case "OK":
				ok++;
				break;
			case "WARN":
				warn++;
				break;
			default:
				fail++;
				break;
			}
			millis += Long.parseLong(row.get(3));
			peak = Math.max(peak, Long.parseLong(row.get(4)));
			bytes += Long.parseLong(row.get(1));
			refs += Long.parseLong(row.get(7));
			missing += Long.parseLong(row.get(8));
			if (row.size() > 10) {
				for (final String part : row.get(10).split(";")) {
					final String[] fields = part.split(":");
					if (fields.length == 5) {
						final long[] sum = readers.computeIfAbsent(fields[0], k -> new long[5]);
						for (int i = 0; i < 4; i++) {
							sum[i] += Long.parseLong(fields[i + 1]);
						}
						if (Long.parseLong(fields[3]) > 0) {
							sum[4]++;
						}
					}
				}
			}
		}
		text.append("MAPS ").append(maps.size()).append("  OK ").append(ok).append("  WARN ").append(warn)
				.append("  FAIL ").append(fail).append('\n');
		text.append("archive bytes ").append(bytes >> 20).append(" MB, reader time ").append(millis / 1000)
				.append(" s, highest peak heap ").append(peak).append(" MB, named files looked up ").append(refs)
				.append(", names that found nothing ").append(missing).append("\n\n");
		text.append(String.format("%-18s %9s %7s %7s %7s %10s%n", "READER", "OK", "WARN", "FAIL", "OTHER", "MAPS-FAILED"));
		for (final var entry : readers.entrySet()) {
			final long[] c = entry.getValue();
			text.append(String.format("%-18s %9d %7d %7d %7d %10d%n", entry.getKey(), c[0], c[1], c[2], c[3], c[4]));
		}
		final Map<String, Group> groups = new LinkedHashMap<>();
		for (final List<String> row : findings) {
			final String status = row.get(3);
			final Finding finding = new Finding(row.get(1), row.get(2), Finding.Status.valueOf(status), row.get(4),
					row.get(5), row.get(6), Long.parseLong(row.get(7)));
			if (status.equals("OK")) {
				continue;
			}
			final String key = status.equals("TIMEOUT") ? "FAIL" : status;
			final Group group = groups.computeIfAbsent(key + " | " + finding.signature(), k -> new Group());
			group.signature = finding.signature();
			group.status = key;
			group.count++;
			group.maps.add(row.get(0));
			group.frames = group.frames.isEmpty() ? finding.frames : group.frames;
			if (group.examples.size() < 3 && !group.examples.stream().anyMatch(e -> e[0].equals(row.get(0)))) {
				group.examples.add(new String[] { row.get(0), finding.file, finding.message });
			}
		}
		final List<Group> sorted = new ArrayList<>(groups.values());
		sorted.sort((a, b) -> Integer.compare(b.count, a.count));
		for (final String status : new String[] { "FAIL", "WARN", "SKIP", "INFO" }) {
			text.append("\n== ").append(status).append(" groups, most files first ==\n");
			int shown = 0;
			for (final Group group : sorted) {
				if (!group.status.equals(status)) {
					continue;
				}
				if (++shown > (status.equals("FAIL") ? 25 : 12)) {
					break;
				}
				text.append(String.format("%5d files in %4d maps  %s%n", group.count, group.maps.size(),
						group.signature));
				text.append("        at ").append(group.frames).append('\n');
				for (final String[] example : group.examples) {
					text.append("        e.g. ").append(name(example[0])).append(" :: ").append(example[1])
							.append("  [").append(example[2], 0, Math.min(example[2].length(), 100)).append("]\n");
				}
			}
		}
		final List<List<String>> slow = new ArrayList<>(maps);
		slow.sort((a, b) -> Long.compare(Long.parseLong(b.get(3)), Long.parseLong(a.get(3))));
		text.append("\n== slowest maps ==\n");
		for (int i = 0; (i < 10) && (i < slow.size()); i++) {
			text.append(String.format("%8d ms %6s MB  %s%n", Long.parseLong(slow.get(i).get(3)), slow.get(i).get(4),
					name(slow.get(i).get(0))));
		}
		slow.sort((a, b) -> Long.compare(Long.parseLong(b.get(4)), Long.parseLong(a.get(4))));
		text.append("\n== highest peak heap ==\n");
		for (int i = 0; (i < 10) && (i < slow.size()); i++) {
			text.append(String.format("%8s MB %8d ms  %s (%d MB archive)%n", slow.get(i).get(4),
					Long.parseLong(slow.get(i).get(3)), name(slow.get(i).get(0)),
					Long.parseLong(slow.get(i).get(1)) >> 20));
		}
		final Path fuzz = out.resolve("fuzz.csv");
		if (Files.exists(fuzz)) {
			text.append('\n').append(Fuzzer.summary(rows(fuzz)));
		}
		Files.write(out.resolve("summary.txt"), text.toString().getBytes(StandardCharsets.UTF_8));
		System.out.println(text);
	}

	private static String name(final String path) {
		return path.substring(Math.max(path.lastIndexOf('\\'), path.lastIndexOf('/')) + 1);
	}

	static List<List<String>> rows(final Path file) throws IOException {
		final List<List<String>> rows = new ArrayList<>();
		if (!Files.exists(file)) {
			return rows;
		}
		for (final String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
			if (!line.isBlank()) {
				rows.add(Csv.parse(line));
			}
		}
		return rows;
	}
}
