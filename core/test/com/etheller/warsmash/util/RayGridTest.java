package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;

/** The terrain click test that walks the cells under a ray finds what testing every triangle finds. */
class RayGridTest {
	private static final float[][] QUAD_VERTICES = { { 1, 1 }, { 0, 1 }, { 0, 0 }, { 1, 0 } };
	private static final int[][] QUAD_INDICES = { { 1, 3, 0 }, { 2, 3, 1 } };

	@Test
	void walkingTheCellsFindsTheNearestHit() {
		final Random random = new Random(7);
		final int columns = 40;
		final int rows = 30;
		final float originX = -2560;
		final float originY = -1920;
		final float[] corners = new float[(columns + 1) * (rows + 1)];
		for (int i = 0; i < corners.length; i++) {
			corners[i] = random.nextFloat() * 6;
		}
		final float[] vertices = new float[columns * rows * 4 * 3];
		final int[] indices = new int[columns * rows * 6];
		for (int y = 0; y < rows; y++) {
			for (int x = 0; x < columns; x++) {
				final int cell = (y * columns) + x;
				for (int v = 0; v < 4; v++) {
					final int cx = (int) QUAD_VERTICES[v][0] + x;
					final int cy = (int) QUAD_VERTICES[v][1] + y;
					vertices[(cell * 12) + (v * 3)] = (cx * 128f) + originX;
					vertices[(cell * 12) + (v * 3) + 1] = (cy * 128f) + originY;
					vertices[(cell * 12) + (v * 3) + 2] = corners[(cy * (columns + 1)) + cx] * 128f;
				}
				for (int t = 0; t < 2; t++) {
					for (int v = 0; v < 3; v++) {
						indices[(cell * 6) + (t * 3) + v] = QUAD_INDICES[t][v] + (cell * 4);
					}
				}
			}
		}
		int hits = 0;
		for (int i = 0; i < 2000; i++) {
			// Rays from a camera above the ground, at angles from steep to grazing, some starting off the map.
			final Vector3 origin = new Vector3(originX - 1000 + (random.nextFloat() * ((columns * 128) + 2000)),
					originY - 1000 + (random.nextFloat() * ((rows * 128) + 2000)), 900 + (random.nextFloat() * 2000));
			final Vector3 direction = new Vector3((random.nextFloat() * 2) - 1, (random.nextFloat() * 2) - 1,
					-0.1f - random.nextFloat()).nor();
			if (i % 50 == 0) {
				direction.set(0, 0, -1);
			}
			final Ray ray = new Ray(origin, direction);
			final Vector3 all = new Vector3(Float.NaN, 0, 0);
			final Vector3 grid = new Vector3(Float.NaN, 0, 0);
			final boolean hitAll = RenderMathUtils.intersectRayTriangles(ray, vertices, indices, 3, all);
			final boolean hitGrid = RenderMathUtils.intersectRayGrid(ray, vertices, indices, columns, rows, originX,
					originY, 128f, grid);
			assertEquals(hitAll, hitGrid, "ray " + i);
			if (hitAll) {
				hits++;
				assertEquals(all.x, grid.x, 0.01f, "ray " + i);
				assertEquals(all.y, grid.y, 0.01f, "ray " + i);
				assertEquals(all.z, grid.z, 0.01f, "ray " + i);
			}
		}
		assertEquals(true, hits > 500, "many rays hit the ground: " + hits);
	}
}
