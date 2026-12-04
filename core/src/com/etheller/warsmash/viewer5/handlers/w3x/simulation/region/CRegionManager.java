package com.etheller.warsmash.viewer5.handlers.w3x.simulation.region;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.Quadtree;
import com.etheller.warsmash.util.QuadtreeIntersector;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

public class CRegionManager {
	private static final Rectangle tempRect = new Rectangle();
	private final Quadtree<CRegion> regionTree;
	private final RegionChecker regionChecker = new RegionChecker();
	/** Rows are made when a region first takes a cell in them: a big map has millions of cells and few regions. */
	private final List<CRegion>[][] cellRegions;
	private final PathingGrid pathingGrid;
	private transient int enterTriggerDepth;
	private transient CUnit silentEnterUnit;
	private final transient java.util.List<com.etheller.interpreter.ast.scope.trigger.Trigger> firingEnterTriggers = new ArrayList<>();

	public CRegionManager(final Rectangle entireMapBounds, final PathingGrid pathingGrid) {
		this.regionTree = new Quadtree<>(entireMapBounds, true);
		this.cellRegions = new List[pathingGrid.getHeight()][];
		this.pathingGrid = pathingGrid;
	}

	private List<CRegion> cellRegionsAt(final int y, final int x) {
		final List<CRegion>[] row = this.cellRegions[y];
		return (row == null) ? null : row[x];
	}

	private List<CRegion> cellRegionsForAdd(final int y, final int x) {
		List<CRegion>[] row = this.cellRegions[y];
		if (row == null) {
			this.cellRegions[y] = row = new List[this.pathingGrid.getWidth()];
		}
		List<CRegion> list = row[x];
		if (list == null) {
			row[x] = list = new ArrayList<>();
		}
		return list;
	}

	public void addRectForRegion(final CRegion region, final Rectangle rect) {
		this.regionTree.add(region, rect);
	}

	public void removeRectForRegion(final CRegion region, final Rectangle rect) {
		this.regionTree.remove(region, rect);
	}

	/**
	 * Calls back on the enum function for every region that touches the given area.
	 * Sometimes, for performance, this algorithm is designed to call the enum
	 * function twice for the same region, because our expected use case is to store
	 * the regions in a set that guarantees uniqueness anyway (see CUnit and/or
	 * other uses of this method).
	 */
	public void checkRegions(final Rectangle area, final CRegionEnumFunction enumFunction) {
		this.regionTree.intersect(area, this.regionChecker.reset(enumFunction));
		if (this.regionChecker.includesComplex) {
			final int minX = cellX(area.x);
			final int minY = cellY(area.y);
			final int maxX = cellX(area.x + area.width);
			final int maxY = cellY(area.y + area.height);
			for (int x = minX; x <= maxX; x++) {
				for (int y = minY; y <= maxY; y++) {
					final List<CRegion> cellRegionsAtPoint = cellRegionsAt(y, x);
					if (cellRegionsAtPoint != null) {
						for (final CRegion region : cellRegionsAtPoint) {
							if (enumFunction.call(region)) {
								return;
							}
						}
					}
				}
			}
		}
	}

	private static final class RegionChecker implements QuadtreeIntersector<CRegion> {
		private CRegionEnumFunction delegate;
		private boolean includesComplex = false;

		public RegionChecker reset(final CRegionEnumFunction delegate) {
			this.delegate = delegate;
			return this;
		}

		@Override
		public boolean onIntersect(final CRegion intersectingObject) {
			if (intersectingObject.isComplexRegion()) {
				this.includesComplex = true;
				// handle this type of region differently
				return false;
			}
			return this.delegate.call(intersectingObject);
		}

	}

	/** A region may end exactly on the map edge, one cell past the last. */
	private int cellX(final float x) {
		return Math.max(0, Math.min(this.pathingGrid.getWidth() - 1, this.pathingGrid.getCellX(x)));
	}

	private int cellY(final float y) {
		return Math.max(0, Math.min(this.pathingGrid.getHeight() - 1, this.pathingGrid.getCellY(y)));
	}

	public void addComplexRegionCells(final CRegion region, final Rectangle currentBounds) {
		final int minX = cellX(currentBounds.x);
		final int minY = cellY(currentBounds.y);
		final int maxX = cellX(currentBounds.x + currentBounds.width);
		final int maxY = cellY(currentBounds.y + currentBounds.height);
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				addOnce(cellRegionsForAdd(y, x), region);
			}
		}
	}

	/** A cell holds a region once, so that taking the cell out of the region takes it out of the cell. */
	private static void addOnce(final List<CRegion> cell, final CRegion region) {
		if (!cell.contains(region)) {
			cell.add(region);
		}
	}

	public void removeComplexRegionCells(final CRegion region, final Rectangle currentBounds) {
		final int minX = cellX(currentBounds.x);
		final int minY = cellY(currentBounds.y);
		final int maxX = cellX(currentBounds.x + currentBounds.width);
		final int maxY = cellY(currentBounds.y + currentBounds.height);
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				final List<CRegion> list = cellRegionsAt(y, x);
				if (list != null) {
					list.remove(region);
				}
			}
		}
	}

	public void computeNewMinimumComplexRegionBounds(final CRegion region, final Rectangle complexRegionBounds) {
		final int minX = cellX(complexRegionBounds.x);
		final int minY = cellY(complexRegionBounds.y);
		final int maxX = cellX(complexRegionBounds.x + complexRegionBounds.width);
		final int maxY = cellY(complexRegionBounds.y + complexRegionBounds.height);
		float newMinX = this.pathingGrid.getWorldX(this.pathingGrid.getWidth() - 1);
		float newMaxX = this.pathingGrid.getWorldX(0);
		float newMinY = this.pathingGrid.getWorldY(this.pathingGrid.getHeight() - 1);
		float newMaxY = this.pathingGrid.getWorldY(0);
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				final List<CRegion> list = cellRegionsAt(y, x);
				if (list != null) {
					if (list.contains(region)) {
						final float worldX = this.pathingGrid.getWorldX(x);
						final float worldY = this.pathingGrid.getWorldY(y);
						final float wMinX = worldX - 16f;
						final float wMinY = worldY - 16f;
						final float wMaxX = worldX + 15f;
						final float wMaxY = worldY + 15f;
						if (wMinX < newMinX) {
							newMinX = wMinX;
						}
						if (wMinY < newMinY) {
							newMinY = wMinY;
						}
						if (wMaxX > newMaxX) {
							newMaxX = wMaxX;
						}
						if (wMaxY > newMaxY) {
							newMaxY = wMaxY;
						}
					}
				}
			}
		}
		if ((newMinX > newMaxX) || (newMinY > newMaxY)) {
			// No cell is left: the bounds of an empty region are a point, not inverted.
			complexRegionBounds.set(complexRegionBounds.x, complexRegionBounds.y, 0, 0);
			return;
		}
		complexRegionBounds.set(newMinX, newMinY, newMaxX - newMinX, newMaxY - newMinY);
	}

	public void addComplexRegionCell(final CRegion region, final float x, final float y,
			final Rectangle boundsToUpdate) {
		final int cellX = cellX(x);
		final int cellY = cellY(y);
		addOnce(cellRegionsForAdd(cellY, cellX), region);
		final float worldX = this.pathingGrid.getWorldX(cellX);
		final float worldY = this.pathingGrid.getWorldY(cellY);
		final float wMinX = worldX - 16f;
		final float wMinY = worldY - 16f;
		boundsToUpdate.merge(tempRect.set(wMinX, wMinY, 31f, 31f));
	}

	public void clearComplexRegionCell(final CRegion region, final float x, final float y,
			final Rectangle boundsToUpdate) {
		final int cellX = cellX(x);
		final int cellY = cellY(y);
		final List<CRegion> list = cellRegionsAt(cellY, cellX);
		if (list != null) {
			list.remove(region);
		}
		// A cell strictly inside the bounds leaves them as they are: other cells still reach every edge.
		final float worldX = this.pathingGrid.getWorldX(cellX);
		final float worldY = this.pathingGrid.getWorldY(cellY);
		if ((worldX - 16f > boundsToUpdate.x) && (worldX + 15f < boundsToUpdate.x + boundsToUpdate.width)
				&& (worldY - 16f > boundsToUpdate.y) && (worldY + 15f < boundsToUpdate.y + boundsToUpdate.height)) {
			return;
		}
		computeNewMinimumComplexRegionBounds(region, boundsToUpdate);
	}

	public boolean isPointInComplexRegion(final CRegion region, final float x, final float y) {
		final int cellX = cellX(x);
		final int cellY = cellY(y);
		final List<CRegion> list = cellRegionsAt(cellY, cellX);
		if (list != null) {
			return list.contains(region);
		}
		return false;
	}

	public void onUnitEnterRegion(final CUnit unit, final CRegion region) {
		onUnitEnterRegion(unit, region, null);
	}

	/** @param queued the triggers the event was queued for, or null for those the region has now */
	public void onUnitEnterRegion(final CUnit unit, final CRegion region, final List<CRegionTriggerEnter> queued) {
		this.enterTriggerDepth++;
		try {
			// Measured on 1.29: events registered by a running trigger wait for the next unit, destroyed ones stop firing.
			final List<CRegionTriggerEnter> triggers = region.getEnterTriggers();
			if (!triggers.isEmpty()) {
				for (final CRegionTriggerEnter enterTrigger : new ArrayList<>(queued != null ? queued : triggers)) {
					if (triggers.contains(enterTrigger)) {
						// A unit made by a running enter trigger does not start that same trigger again; the others see it enter.
						if ((unit == this.silentEnterUnit) && this.firingEnterTriggers.contains(enterTrigger.getTrigger())) {
							continue;
						}
						this.firingEnterTriggers.add(enterTrigger.getTrigger());
						try {
							enterTrigger.fire(unit, region);
						}
						finally {
							this.firingEnterTriggers.remove(this.firingEnterTriggers.size() - 1);
						}
					}
				}
			}
		}
		finally {
			this.enterTriggerDepth--;
		}
	}

	private final transient List<CUnit> lateUnits = new ArrayList<>();

	/** A unit that has enter events waiting for the end of the script that made it. */
	public void queueLateUnit(final CUnit unit) {
		if (!this.lateUnits.contains(unit)) {
			this.lateUnits.add(unit);
		}
	}

	public List<CUnit> takeLateUnits() {
		if (this.lateUnits.isEmpty()) {
			return java.util.Collections.emptyList();
		}
		final List<CUnit> units = new ArrayList<>(this.lateUnits);
		this.lateUnits.clear();
		return units;
	}

	public boolean isRunningEnterTriggers() {
		return this.enterTriggerDepth > 0;
	}

	/**
	 * Measured on 1.29: a unit created while enter-region triggers run counts as inside its regions without firing
	 * them (Reforged Human06 replaces each unit entering a rect by a new one in the same rect).
	 */
	public void setSilentEnterUnit(final CUnit unit) {
		this.silentEnterUnit = unit;
	}

	public void onUnitLeaveRegion(final CUnit unit, final CRegion region) {
		final List<CRegionTriggerLeave> triggers = region.getLeaveTriggers();
		if (!triggers.isEmpty()) {
			for (final CRegionTriggerLeave leaveTrigger : new ArrayList<>(triggers)) {
				if (triggers.contains(leaveTrigger)) {
					leaveTrigger.fire(unit, region);
				}
			}
		}
	}

}
