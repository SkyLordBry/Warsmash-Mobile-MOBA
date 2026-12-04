package com.etheller.warsmash.viewer5.handlers.w3x.environment;

/**
 * The surface flying units keep their flying height above, built once when the map loads (MiscData [FlyerMap]): the
 * highest of ground, water surface and destructable fly-over heights on the pathing cells, each cell raised to the
 * highest within MaximizeRadius cells, then averaged down SmoothLevels times. Fliers so cross ravines and tree lines
 * on a smooth path instead of following every dip of the ground.
 */
public final class FlyerHeightMap {
	private final float[] heights;
	private final int width;
	private final int height;
	private final float cellSize;
	private final float originX;
	private final float originY;

	private FlyerHeightMap(final float[] heights, final int width, final int height, final float cellSize,
			final float originX, final float originY) {
		this.heights = heights;
		this.width = width;
		this.height = height;
		this.cellSize = cellSize;
		this.originX = originX;
		this.originY = originY;
	}

	/**
	 * @param cells      the highest surface of each pathing cell, row by row from the map's lower left corner
	 * @param cellSize   world size of one of those cells
	 * @param originX    world X of the lower left corner of the first cell
	 * @param originY    world Y of the lower left corner of the first cell
	 * @param radius     cells around each cell whose highest surface it takes
	 * @param smoothings times the grid is halved by averaging 2x2 cells
	 */
	public static FlyerHeightMap build(final float[] cells, int width, int height, float cellSize,
			final float originX, final float originY, final int radius, final int smoothings) {
		float[] grid = maximize(cells, width, height, Math.max(0, radius));
		for (int level = 0; (level < smoothings) && (width >= 2) && (height >= 2); level++) {
			final int halfWidth = width / 2;
			final int halfHeight = height / 2;
			final float[] half = new float[halfWidth * halfHeight];
			for (int j = 0; j < halfHeight; j++) {
				final int row0 = (2 * j) * width;
				final int row1 = row0 + width;
				for (int i = 0; i < halfWidth; i++) {
					half[(j * halfWidth) + i] = (grid[row0 + (2 * i)] + grid[row0 + (2 * i) + 1] + grid[row1 + (2 * i)]
							+ grid[row1 + (2 * i) + 1]) * 0.25f;
				}
			}
			grid = half;
			width = halfWidth;
			height = halfHeight;
			cellSize *= 2;
		}
		return new FlyerHeightMap(grid, width, height, cellSize, originX, originY);
	}

	/** The square neighbourhood maximum is separable: first along rows, then along columns. */
	private static float[] maximize(final float[] cells, final int width, final int height, final int radius) {
		final float[] rows = new float[width * height];
		for (int j = 0; j < height; j++) {
			final int row = j * width;
			for (int i = 0; i < width; i++) {
				float max = cells[row + i];
				final int to = Math.min(width - 1, i + radius);
				for (int k = Math.max(0, i - radius); k <= to; k++) {
					max = Math.max(max, cells[row + k]);
				}
				rows[row + i] = max;
			}
		}
		final float[] result = new float[width * height];
		for (int j = 0; j < height; j++) {
			final int from = Math.max(0, j - radius);
			final int to = Math.min(height - 1, j + radius);
			for (int i = 0; i < width; i++) {
				float max = rows[(j * width) + i];
				for (int k = from; k <= to; k++) {
					max = Math.max(max, rows[(k * width) + i]);
				}
				result[(j * width) + i] = max;
			}
		}
		return result;
	}

	/** Bilinear between the cell centres; outside the outer centres the edge value holds. */
	public float getHeight(final float x, final float y) {
		final float u = clamp(((x - this.originX) / this.cellSize) - 0.5f, this.width - 1);
		final float v = clamp(((y - this.originY) / this.cellSize) - 0.5f, this.height - 1);
		final int i = Math.min((int) u, Math.max(0, this.width - 2));
		final int j = Math.min((int) v, Math.max(0, this.height - 2));
		final int i1 = Math.min(i + 1, this.width - 1);
		final int j1 = Math.min(j + 1, this.height - 1);
		final float fu = u - i;
		final float fv = v - j;
		final float bottom = this.heights[(j * this.width) + i]
				+ ((this.heights[(j * this.width) + i1] - this.heights[(j * this.width) + i]) * fu);
		final float top = this.heights[(j1 * this.width) + i]
				+ ((this.heights[(j1 * this.width) + i1] - this.heights[(j1 * this.width) + i]) * fu);
		return bottom + ((top - bottom) * fv);
	}

	private static float clamp(final float value, final int max) {
		return Math.max(0, Math.min(max, value));
	}

	public int getColumns() {
		return this.width;
	}

	public int getRows() {
		return this.height;
	}

	public float getCellSize() {
		return this.cellSize;
	}
}
