package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** The packed list gives back every path as it was added, by position and in order. */
class PackedPathsTest {
	@Test
	void givesBackEveryPath() {
		final Random random = new Random(7);
		final String[] parts = { "war3.w3mod", "_hd.w3mod", "units", "human", "Footman", "café", "İstanbul",
				"", "a", "doodads", "terrain" };
		final List<String> paths = new ArrayList<>();
		paths.add("");
		for (int i = 0; i < 1000; i++) {
			final StringBuilder path = new StringBuilder();
			for (int k = random.nextInt(6); k >= 0; k--) {
				path.append(parts[random.nextInt(parts.length)]).append('\\');
			}
			path.append(random.nextInt(300)).append(".mdx");
			paths.add(path.toString());
			if (random.nextInt(5) == 0) {
				paths.add(path.toString());
			}
			if (random.nextInt(7) == 0) {
				paths.add(path.substring(0, path.length() / 2));
			}
		}
		paths.add(new String(new char[300]).replace('\0', 'x'));
		for (int size : new int[] { 0, 1, 15, 16, 17, 33, paths.size() }) {
			final List<String> expected = paths.subList(0, size);
			final PackedPaths packed = PackedPaths.of(expected);
			assertEquals(size, packed.size());
			for (int i = 0; i < size; i++) {
				assertEquals(expected.get(i), packed.get(i));
			}
			final Iterator<String> iterator = packed.iterator();
			for (int i = 0; i < size; i++) {
				assertEquals(expected.get(i), iterator.next());
			}
			assertEquals(false, iterator.hasNext());
			assertEquals(expected, new ArrayList<>(packed));
			assertThrows(IndexOutOfBoundsException.class, () -> packed.get(size));
		}
	}
}
