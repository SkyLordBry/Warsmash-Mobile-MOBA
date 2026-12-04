package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

public class FlyerHeightMapTest {
	private static final int SIZE = 64;

	private static float[] flat(final float value) {
		final float[] cells = new float[SIZE * SIZE];
		Arrays.fill(cells, value);
		return cells;
	}

	@Test
	public void halvesTheGridOncePerSmoothLevel() {
		final FlyerHeightMap map = FlyerHeightMap.build(flat(0), SIZE, SIZE, 32, -1024, -1024, 6, 3);
		assertEquals(8, map.getColumns());
		assertEquals(8, map.getRows());
		assertEquals(256f, map.getCellSize());
	}

	@Test
	public void flatGroundStaysFlat() {
		final FlyerHeightMap map = FlyerHeightMap.build(flat(50), SIZE, SIZE, 32, -1024, -1024, 6, 3);
		assertEquals(50f, map.getHeight(0, 0), 0.001f);
		assertEquals(50f, map.getHeight(-1024, 1023), 0.001f);
	}

	@Test
	public void aNarrowRavineIsBridged() {
		final float[] cells = flat(100);
		for (int j = 0; j < SIZE; j++) {
			for (int i = 30; i < 34; i++) {
				cells[(j * SIZE) + i] = -200;
			}
		}
		final FlyerHeightMap map = FlyerHeightMap.build(cells, SIZE, SIZE, 32, -1024, -1024, 6, 3);
		assertEquals(100f, map.getHeight(0, 0), 0.001f);
	}

	@Test
	public void aRiseIsMetSmoothlyAndEarly() {
		final float[] cells = flat(0);
		for (int j = 0; j < SIZE; j++) {
			for (int i = 32; i < SIZE; i++) {
				cells[(j * SIZE) + i] = 256;
			}
		}
		final FlyerHeightMap map = FlyerHeightMap.build(cells, SIZE, SIZE, 32, -1024, -1024, 6, 3);
		final float before = map.getHeight(-300, 0);
		final float edge = map.getHeight(-16, 0);
		final float after = map.getHeight(300, 0);
		assertTrue(before >= 0 && before < edge, "climbs before the rise: " + before + " " + edge);
		assertTrue(edge > 0 && edge <= 256, "already up at the edge: " + edge);
		assertEquals(256f, after, 0.001f);
	}
}
