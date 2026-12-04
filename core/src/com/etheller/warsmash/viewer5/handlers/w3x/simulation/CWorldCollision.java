package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.Quadtree;
import com.etheller.warsmash.util.QuadtreeIntersector;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

public class CWorldCollision {
	private static final float MINIMUM_COLLISION_SIZE = 0.001f /* THIS IS TO STOP QUADTREE FROM BUSTING */;
	private static final Rectangle tempRect = new Rectangle();
	private static final Rectangle tempFootprintArea = new Rectangle();
	private final Quadtree<CUnit> deadUnitCollision;
	private final Quadtree<CUnit> groundUnitCollision;
	private final Quadtree<CUnit> airUnitCollision;
	private final Quadtree<CUnit> seaUnitCollision;
	private final Quadtree<CUnit> buildingUnitCollision;
	private final Quadtree<CUnit> anyUnitEnumerableCollision;
	private final Quadtree<CDestructable> destructablesForEnum;
	private final Quadtree<CItem> itemsForEnum;
	private final float maxCollisionRadius;
	private final List<Set<CUnit>> enumSets = new ArrayList<>();
	private int enumSetDepth;
	private final List<Set<Object>> otherEnumSets = new ArrayList<>();
	private int otherEnumSetDepth;
	private final AnyUnitExceptTwoIntersector anyUnitExceptTwoIntersector;
	private final EachUnitOnlyOnceIntersector eachUnitOnlyOnceIntersector;
	private final ItemEnumIntersectorBoolean itemEnumIntersectorBoolean;
	private final List<CUnit> groundTrackers = new ArrayList<>();
	private final List<CUnit> seaTrackers = new ArrayList<>();
	private final FootprintCache groundFootprintCache = new FootprintCache();
	private final FootprintCache amphibiousFootprintCache = new FootprintCache();
	private boolean inPathingPhase;

	public CWorldCollision(final Rectangle entireMapBounds, final float maxCollisionRadius) {
		this.deadUnitCollision = new Quadtree<>(entireMapBounds);
		this.groundUnitCollision = new Quadtree<>(entireMapBounds);
		this.airUnitCollision = new Quadtree<>(entireMapBounds);
		this.seaUnitCollision = new Quadtree<>(entireMapBounds);
		this.buildingUnitCollision = new Quadtree<>(entireMapBounds);
		this.anyUnitEnumerableCollision = new Quadtree<>(entireMapBounds);
		this.destructablesForEnum = new Quadtree<>(entireMapBounds);
		this.itemsForEnum = new Quadtree<>(entireMapBounds);
		this.maxCollisionRadius = maxCollisionRadius;
		this.anyUnitExceptTwoIntersector = new AnyUnitExceptTwoIntersector();
		this.eachUnitOnlyOnceIntersector = new EachUnitOnlyOnceIntersector();
		this.itemEnumIntersectorBoolean = new ItemEnumIntersectorBoolean();
	}

	public void addUnit(final CUnit unit) {
		Rectangle bounds = unit.getCollisionRectangle();
		if (bounds == null) {
			final float collisionSize = Math.max(MINIMUM_COLLISION_SIZE,
					Math.min(this.maxCollisionRadius, unit.getUnitType().getCollisionSize()));
			bounds = new Rectangle(unit.getX() - collisionSize, unit.getY() - collisionSize, collisionSize * 2,
					collisionSize * 2);
			unit.setCollisionRectangle(bounds);
		}
		if (unit.isUsableCorpse()) {
			this.deadUnitCollision.add(unit, bounds);
		}
		else {
			this.anyUnitEnumerableCollision.add(unit, bounds);
			if (unit.isBuilding()) {
				// buildings are here so that we can include them when enumerating all units in
				// a rect, but they don't really move dynamically, this is kind of pointless
				this.buildingUnitCollision.add(unit, bounds);
			}
			else {
				final MovementType movementType = unit.getMovementType();
				if (movementType != null) {
					switch (movementType) {
					case AMPHIBIOUS:
						this.seaUnitCollision.add(unit, bounds);
						this.groundUnitCollision.add(unit, bounds);
						addTracker(this.seaTrackers, unit);
						addTracker(this.groundTrackers, unit);
						break;
					case FLOAT:
						this.seaUnitCollision.add(unit, bounds);
						addTracker(this.seaTrackers, unit);
						break;
					case FLY:
						this.airUnitCollision.add(unit, bounds);
						break;
					case DISABLED:
						break;
					default:
					case FOOT:
					case FOOT_NO_COLLISION:
					case HORSE:
					case HOVER:
						this.groundUnitCollision.add(unit, bounds);
						addTracker(this.groundTrackers, unit);
						break;
					}
				}
			}
		}
	}

	public void addDestructable(final CDestructable dest) {
		final Rectangle bounds = dest.getOrCreateRegisteredEnumRectangle();
		this.destructablesForEnum.add(dest, bounds);
	}

	public void removeDestructable(final CDestructable dest) {
		final Rectangle bounds = dest.getOrCreateRegisteredEnumRectangle();
		this.destructablesForEnum.remove(dest, bounds);
	}

	public void addItem(final CItem item) {
		final Rectangle bounds = item.getOrCreateRegisteredEnumRectangle();
		this.itemsForEnum.add(item, bounds);
	}

	public void removeItem(final CItem item) {
		final Rectangle bounds = item.getOrCreateRegisteredEnumRectangle();
		this.itemsForEnum.remove(item, bounds);
	}

	public void removeUnit(final CUnit unit) {
		final Rectangle bounds = unit.getCollisionRectangle();
		if (bounds != null) {
			this.anyUnitEnumerableCollision.remove(unit, bounds);
			if (unit.isUsableCorpse()) {
				this.deadUnitCollision.remove(unit, bounds);
			}
			else {
				if (unit.isBuilding()) {
					this.buildingUnitCollision.remove(unit, bounds);
				}
				else {
					final MovementType movementType = unit.getMovementType();
					if (movementType != null) {
						switch (movementType) {
						case AMPHIBIOUS:
							this.seaUnitCollision.remove(unit, bounds);
							this.groundUnitCollision.remove(unit, bounds);
							removeTracker(this.seaTrackers, unit);
							removeTracker(this.groundTrackers, unit);
							break;
						case FLOAT:
							this.seaUnitCollision.remove(unit, bounds);
							removeTracker(this.seaTrackers, unit);
							break;
						case FLY:
							this.airUnitCollision.remove(unit, bounds);
							break;
						case DISABLED:
							break;
						default:
						case FOOT:
						case FOOT_NO_COLLISION:
						case HORSE:
						case HOVER:
							this.groundUnitCollision.remove(unit, bounds);
							removeTracker(this.groundTrackers, unit);
							break;
						}
					}
				}
			}
		}
		unit.setCollisionRectangle(null);
	}

	public void enumUnitsInRect(final Rectangle rect, final CUnitEnumFunction callback) {
		final Set<CUnit> intersectedUnits = acquireEnumSet();
		try {
			this.anyUnitEnumerableCollision.intersect(rect, (unit) -> {
				if (unit.isHidden() || unit.isUnenumerable() || !intersectedUnits.add(unit)) {
					return false;
				}
				return callback.call(unit);
			});
		}
		finally {
			releaseEnumSet();
		}
	}

	public void enumCorpsesInRect(final Rectangle rect, final CUnitEnumFunction callback) {
		final Set<CUnit> intersectedUnits = acquireEnumSet();
		try {
			this.deadUnitCollision.intersect(rect, (unit) -> {
				if (unit.isHidden() || unit.isUnenumerable() || !intersectedUnits.add(unit)) {
					return false;
				}
				return callback.call(unit);
			});
		}
		finally {
			releaseEnumSet();
		}
	}

	public void enumUnitsOrCorpsesInRect(final Rectangle rect, final CUnitEnumFunction callback) {
		final Set<CUnit> intersectedUnits = acquireEnumSet();
		try {
			final QuadtreeIntersector<CUnit> intersectorFxn = (unit) -> {
				if (unit.isHidden() || unit.isUnenumerable() || !intersectedUnits.add(unit)) {
					return false;
				}
				return callback.call(unit);
			};
			if (!this.anyUnitEnumerableCollision.intersect(rect, intersectorFxn)) {
				this.deadUnitCollision.intersect(rect, intersectorFxn);
			}
		}
		finally {
			releaseEnumSet();
		}
	}

	// A callback can start another enumeration (killing units in an area gives experience to units around them),
	// so each nesting depth gets its own set. Identity sets keep their entries in one array, so adding a unit
	// allocates nothing; a new set for every enumeration was a large share of the garbage made during fights.
	private Set<CUnit> acquireEnumSet() {
		if (this.enumSetDepth == this.enumSets.size()) {
			this.enumSets.add(Collections.newSetFromMap(new IdentityHashMap<>()));
		}
		final Set<CUnit> set = this.enumSets.get(this.enumSetDepth++);
		set.clear();
		return set;
	}

	private void releaseEnumSet() {
		this.enumSetDepth--;
	}

	public void enumCorpsesInRange(final float x, final float y, final float radius, final CUnitEnumFunction callback) {
		enumCorpsesInRect(new Rectangle(x - radius, y - radius, radius * 2, radius * 2), (enumUnit) -> {
			if (enumUnit.canReach(x, y, radius)) {
				return callback.call(enumUnit);
			}
			return false;
		});
	}

	public void enumUnitsInRange(final float x, final float y, final float radius, final CUnitEnumFunction callback) {
		enumUnitsInRect(new Rectangle(x - radius, y - radius, radius * 2, radius * 2), (enumUnit) -> {
			if (enumUnit.canReach(x, y, radius)) {
				return callback.call(enumUnit);
			}
			return false;
		});
	}

	public void enumUnitsOrCorpsesInRange(final float x, final float y, final float radius, final CUnitEnumFunction callback) {
		enumUnitsOrCorpsesInRect(new Rectangle(x - radius, y - radius, radius * 2, radius * 2), (enumUnit) -> {
			if (enumUnit.canReach(x, y, radius)) {
				return callback.call(enumUnit);
			}
			return false;
		});
	}

	public void enumBuildingsInRect(final Rectangle rect, final QuadtreeIntersector<CUnit> callback) {
		this.buildingUnitCollision.intersect(rect, callback);
	}

	public void enumBuildingsAtPoint(final float x, final float y, final QuadtreeIntersector<CUnit> callback) {
		this.buildingUnitCollision.intersect(x, y, callback);
	}

	// The quadtree keeps an object in every leaf its bounds touch, so a rect across leaf edges meets it more than
	// once; the set lets each callback see it once. Lambdas, not the shared intersectors, so that a callback can
	// start another enumeration.
	public void enumItemsInRect(final Rectangle rect, final CItemEnumFunction callback) {
		final Set<Object> seen = acquireOtherEnumSet();
		try {
			this.itemsForEnum.intersect(rect, (item) -> {
				if (item.isHidden() || !seen.add(item)) {
					return false;
				}
				return callback.call(item);
			});
		}
		finally {
			this.otherEnumSetDepth--;
		}
	}

	public void enumDestructablesInRect(final Rectangle rect, final CDestructableEnumFunction callback) {
		final Set<Object> seen = acquireOtherEnumSet();
		try {
			this.destructablesForEnum.intersect(rect, (dest) -> {
				if (!seen.add(dest)) {
					return false;
				}
				return callback.call(dest);
			});
		}
		finally {
			this.otherEnumSetDepth--;
		}
	}

	private Set<Object> acquireOtherEnumSet() {
		if (this.otherEnumSetDepth == this.otherEnumSets.size()) {
			this.otherEnumSets.add(Collections.newSetFromMap(new IdentityHashMap<>()));
		}
		final Set<Object> set = this.otherEnumSets.get(this.otherEnumSetDepth++);
		set.clear();
		return set;
	}

	public void enumDestructablesInRange(final float x, final float y, final float radius,
			final CDestructableEnumFunction callback) {
		enumDestructablesInRect(new Rectangle(x - radius, y - radius, radius * 2, radius * 2), (enumUnit) -> {
			if (enumUnit.distance(x, y) <= radius) {
				return callback.call(enumUnit);
			}
			return false;
		});
	}

	public boolean intersectsAnythingOtherThan(final Rectangle newPossibleRectangle, final CUnit sourceUnitToIgnore,
			final MovementType movementType, final boolean forConstruction) {
		return this.intersectsAnythingOtherThan(newPossibleRectangle, sourceUnitToIgnore, null, movementType,
				forConstruction);
	}

	public boolean intersectsAnythingOtherThan(final Rectangle newPossibleRectangle, final CUnit sourceUnitToIgnore,
			final CUnit sourceSecondUnitToIgnore, final MovementType movementType, final boolean forConstruction) {
		return intersectsAnythingOtherThan(newPossibleRectangle, sourceUnitToIgnore, sourceSecondUnitToIgnore,
				movementType, forConstruction, null, -1);
	}

	/** As intersectsAnythingOtherThan, but units walking at gameTurnTick do not count. */
	public boolean intersectsStandingUnitOtherThan(final Rectangle newPossibleRectangle, final CUnit sourceUnitToIgnore,
			final CUnit sourceSecondUnitToIgnore, final MovementType movementType, final int gameTurnTick) {
		this.anyUnitExceptTwoIntersector.walkingTick = gameTurnTick;
		try {
			return intersectsAnythingOtherThan(newPossibleRectangle, sourceUnitToIgnore, sourceSecondUnitToIgnore,
					movementType, false);
		}
		finally {
			this.anyUnitExceptTwoIntersector.walkingTick = NOT_A_TICK;
		}
	}

	// Units the player ignoredControllerIndex controls (its own and those of players sharing control with it) are
	// skipped: they step aside for a building that player places.
	public boolean intersectsAnythingOtherThan(final Rectangle newPossibleRectangle, final CUnit sourceUnitToIgnore,
			final CUnit sourceSecondUnitToIgnore, final MovementType movementType, final boolean forConstruction,
			final CSimulation simulation, final int ignoredControllerIndex) {
		this.anyUnitExceptTwoIntersector.ignoreControlledBy(simulation, ignoredControllerIndex);
		if (movementType != null) {
			switch (movementType) {
			case AMPHIBIOUS:
				if (this.seaUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction))) {
					return true;
				}
				if (this.groundUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction))) {
					return true;
				}
				return false;
			case FLOAT:
				return this.seaUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction));
			case FLY:
				return this.airUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction));
			case FOOT_NO_COLLISION:
				return this.itemsForEnum.intersect(newPossibleRectangle, this.itemEnumIntersectorBoolean);
			case DISABLED:
				return false;
			default:
			case FOOT:
			case HORSE:
			case HOVER:
				return this.groundUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction));
			}
		}
		return false;
	}

	/**
	 * Whether a ground unit of the given footprint (PathingGrid.getFootprintCells) at x, y shares a pathing cell with the
	 * footprint of another ground unit. Measured: this, not the overlap of collision squares, is what keeps a unit from
	 * being put next to another one, so two Footmen need two cells between their positions and a Knight a Footman
	 * has on its high side one more than on its low side.
	 */
	public boolean intersectsFootprintOtherThan(final PathingGrid pathingGrid, final float x, final float y,
			final int footprintCells, final CUnit sourceUnitToIgnore, final MovementType movementType) {
		return intersectsFootprintOtherThan(pathingGrid, x, y, footprintCells, sourceUnitToIgnore, null, movementType,
				NOT_A_TICK);
	}

	/**
	 * Marks a pathing phase where unit positions, visibility, and walking ticks do not change, so footprint lookups
	 * can share a flat per-cell cache across every unit's path search in the step.
	 */
	public void beginPathingPhase() {
		this.inPathingPhase = true;
		this.groundFootprintCache.invalidate();
		this.amphibiousFootprintCache.invalidate();
	}

	public void endPathingPhase() {
		this.inPathingPhase = false;
		this.groundFootprintCache.invalidate();
		this.amphibiousFootprintCache.invalidate();
	}

	private static void addTracker(final List<CUnit> list, final CUnit unit) {
		if (!list.contains(unit)) {
			list.add(unit);
		}
	}

	private static void removeTracker(final List<CUnit> list, final CUnit unit) {
		for (int i = list.size() - 1; i >= 0; i--) {
			if (list.get(i) == unit) {
				final int last = list.size() - 1;
				if (i != last) {
					list.set(i, list.get(last));
				}
				list.remove(last);
				return;
			}
		}
	}

	/** As above, but units walking at gameTurnTick do not count. */
	public boolean intersectsFootprintOtherThan(final PathingGrid pathingGrid, final float x, final float y,
			final int footprintCells, final CUnit sourceUnitToIgnore, final CUnit sourceSecondUnitToIgnore,
			final MovementType movementType, final int gameTurnTick) {
		final int firstX = pathingGrid.getFootprintCellX(x, footprintCells);
		final int firstY = pathingGrid.getFootprintCellY(y, footprintCells);
		if (this.inPathingPhase) {
			final boolean amphibious = movementType == MovementType.AMPHIBIOUS;
			final FootprintCache cache = amphibious ? this.amphibiousFootprintCache : this.groundFootprintCache;
			final int hit = cache.intersects(pathingGrid, firstX, firstY, footprintCells, sourceUnitToIgnore,
					sourceSecondUnitToIgnore, gameTurnTick, amphibious, this.groundTrackers, this.seaTrackers);
			if (hit >= 0) {
				return hit > 0;
			}
		}
		final float reach = 32f * (footprintCells + PathingGrid.getFootprintCells(this.maxCollisionRadius) + 1);
		final Rectangle area = tempFootprintArea;
		area.set(x - reach, y - reach, reach * 2, reach * 2);
		final AnyUnitExceptTwoIntersector intersector = this.anyUnitExceptTwoIntersector;
		intersector.ignoreControlledBy(null, -1);
		intersector.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, false);
		intersector.footprint(pathingGrid, firstX, firstY, footprintCells);
		intersector.walkingTick = gameTurnTick;
		try {
			if (movementType == MovementType.AMPHIBIOUS) {
				return this.seaUnitCollision.intersect(area, intersector)
						|| this.groundUnitCollision.intersect(area, intersector);
			}
			return this.groundUnitCollision.intersect(area, intersector);
		}
		finally {
			intersector.walkingTick = NOT_A_TICK;
			intersector.footprint(null, 0, 0, 0);
		}
	}

	public void translate(final CUnit unit, final float xShift, final float yShift) {
		final MovementType movementType = unit.getMovementType();
		final Rectangle bounds = unit.getCollisionRectangle();
		if (bounds != null) {
			if (unit.isUsableCorpse()) {
				this.deadUnitCollision.translate(unit, bounds, xShift, yShift);
			}
			else {
				final float oldX = bounds.x;
				final float oldY = bounds.y;
				this.anyUnitEnumerableCollision.translate(unit, bounds, xShift, yShift);
				if (unit.isBuilding()) {
					bounds.x = oldX;
					bounds.y = oldY;
					this.buildingUnitCollision.translate(unit, bounds, xShift, yShift);
				}
				else if (movementType != null) {
					switch (movementType) {
					case AMPHIBIOUS:
						bounds.x = oldX;
						bounds.y = oldY;
						this.seaUnitCollision.translate(unit, bounds, xShift, yShift);
						bounds.x = oldX;
						bounds.y = oldY;
						this.groundUnitCollision.translate(unit, bounds, xShift, yShift);
						break;
					case FLOAT:
						bounds.x = oldX;
						bounds.y = oldY;
						this.seaUnitCollision.translate(unit, bounds, xShift, yShift);
						break;
					case FLY:
						bounds.x = oldX;
						bounds.y = oldY;
						this.airUnitCollision.translate(unit, bounds, xShift, yShift);
						break;
					case DISABLED:
						break;
					default:
					case FOOT:
					case FOOT_NO_COLLISION:
					case HORSE:
					case HOVER:
						bounds.x = oldX;
						bounds.y = oldY;
						this.groundUnitCollision.translate(unit, bounds, xShift, yShift);
						break;
					}
				}
			}
		} // else probably moving a dead unit that isn't corpse yet
	}

	public void translate(final CItem item, final float xShift, final float yShift) {
		final Rectangle bounds = item.getOrCreateRegisteredEnumRectangle();
		if (!item.isDead()) {
			this.itemsForEnum.translate(item, bounds, xShift, yShift);
		}
	}

	private static final int NOT_A_TICK = Integer.MIN_VALUE;

	/**
	 * Flat stamped per-cell grid of standing unit footprints, rebuilt once per pathing phase so A* expands nodes in
	 * O(footprint) instead of walking the quadtree on every step.
	 */
	private static final class FootprintCache {
		private PathingGrid builtGrid;
		private int builtTick = NOT_A_TICK;
		private boolean built;
		private boolean hasOutOfBoundsUnits;
		private int width;
		private int height;
		private int[] cellStamp;
		private int[] cellCount;
		private CUnit[] cellUnit0;
		private CUnit[] cellUnit1;
		private int stamp;

		void invalidate() {
			this.built = false;
		}

		int intersects(final PathingGrid pathingGrid, final int firstX, final int firstY, final int footprintCells,
				final CUnit ignore1, final CUnit ignore2, final int walkingTick, final boolean includeSea,
				final List<CUnit> groundTrackers, final List<CUnit> seaTrackers) {
			if (!this.built || (this.builtGrid != pathingGrid) || (this.builtTick != walkingTick)) {
				rebuild(pathingGrid, walkingTick, includeSea, groundTrackers, seaTrackers);
			}
			final int lastX = (firstX + footprintCells) - 1;
			final int lastY = (firstY + footprintCells) - 1;
			if (this.hasOutOfBoundsUnits
					&& ((firstX < 0) || (firstY < 0) || (lastX >= this.width) || (lastY >= this.height))) {
				return -1;
			}
			final int minX = Math.max(0, firstX);
			final int minY = Math.max(0, firstY);
			final int maxX = Math.min(this.width - 1, lastX);
			final int maxY = Math.min(this.height - 1, lastY);
			for (int cy = minY; cy <= maxY; cy++) {
				final int row = cy * this.width;
				for (int cx = minX; cx <= maxX; cx++) {
					final int idx = row + cx;
					if (this.cellStamp[idx] != this.stamp) {
						continue;
					}
					final int count = this.cellCount[idx];
					if (count >= 3) {
						return 1;
					}
					final CUnit u0 = this.cellUnit0[idx];
					if ((u0 != ignore1) && (u0 != ignore2)) {
						return 1;
					}
					if (count == 2) {
						final CUnit u1 = this.cellUnit1[idx];
						if ((u1 != ignore1) && (u1 != ignore2)) {
							return 1;
						}
					}
				}
			}
			return 0;
		}

		private void rebuild(final PathingGrid pathingGrid, final int walkingTick, final boolean includeSea,
				final List<CUnit> groundTrackers, final List<CUnit> seaTrackers) {
			final int w = pathingGrid.getWidth();
			final int h = pathingGrid.getHeight();
			final int size = w * h;
			if ((this.cellStamp == null) || (this.cellStamp.length < size)) {
				this.cellStamp = new int[size];
				this.cellCount = new int[size];
				this.cellUnit0 = new CUnit[size];
				this.cellUnit1 = new CUnit[size];
				this.stamp = 0;
			}
			else if (this.stamp == Integer.MAX_VALUE) {
				Arrays.fill(this.cellStamp, 0);
				this.stamp = 0;
			}
			this.width = w;
			this.height = h;
			this.builtGrid = pathingGrid;
			this.builtTick = walkingTick;
			this.built = true;
			this.hasOutOfBoundsUnits = false;
			this.stamp++;
			stampList(pathingGrid, walkingTick, groundTrackers, false);
			if (includeSea) {
				stampList(pathingGrid, walkingTick, seaTrackers, true);
			}
		}

		private void stampList(final PathingGrid pathingGrid, final int walkingTick, final List<CUnit> units,
				final boolean skipAmphibious) {
			for (int i = 0, n = units.size(); i < n; i++) {
				final CUnit unit = units.get(i);
				if (skipAmphibious && (unit.getMovementType() == MovementType.AMPHIBIOUS)) {
					continue;
				}
				if (unit.isHidden() || unit.isUnenumerable()
						|| (MovementType.FOOT_NO_COLLISION.equals(unit.getMovementType()) && !unit.isPathingDisabled())
						|| unit.isNoUnitCollision()) {
					continue;
				}
				if ((walkingTick != NOT_A_TICK) && unit.isWalking(walkingTick)) {
					continue;
				}
				final float collisionSize = unit.getUnitType().getCollisionSize();
				if (collisionSize <= 0f) {
					continue;
				}
				final int cells = PathingGrid.getFootprintCells(collisionSize);
				final int otherX = pathingGrid.getFootprintCellX(unit.getX(), cells);
				final int otherY = pathingGrid.getFootprintCellY(unit.getY(), cells);
				final int endX = (otherX + cells) - 1;
				final int endY = (otherY + cells) - 1;
				if ((otherX < 0) || (otherY < 0) || (endX >= this.width) || (endY >= this.height)) {
					this.hasOutOfBoundsUnits = true;
				}
				final int minX = Math.max(0, otherX);
				final int minY = Math.max(0, otherY);
				final int maxX = Math.min(this.width - 1, endX);
				final int maxY = Math.min(this.height - 1, endY);
				for (int cy = minY; cy <= maxY; cy++) {
					final int row = cy * this.width;
					for (int cx = minX; cx <= maxX; cx++) {
						final int idx = row + cx;
						if (this.cellStamp[idx] != this.stamp) {
							this.cellStamp[idx] = this.stamp;
							this.cellCount[idx] = 1;
							this.cellUnit0[idx] = unit;
						}
						else {
							final int count = this.cellCount[idx];
							if (count == 1) {
								this.cellUnit1[idx] = unit;
							}
							this.cellCount[idx] = count + 1;
						}
					}
				}
			}
		}
	}

	private static final class AnyUnitExceptTwoIntersector implements QuadtreeIntersector<CUnit> {
		private CUnit firstUnit;
		private CUnit secondUnit;
		private boolean forConstruction;

		private CSimulation simulation;
		private int ignoredControllerIndex = -1;
		private int walkingTick = NOT_A_TICK;
		private PathingGrid footprintGrid;
		private int footprintX;
		private int footprintY;
		private int footprintCells;

		public void footprint(final PathingGrid pathingGrid, final int firstX, final int firstY, final int cells) {
			this.footprintGrid = pathingGrid;
			this.footprintX = firstX;
			this.footprintY = firstY;
			this.footprintCells = cells;
		}

		public AnyUnitExceptTwoIntersector reset(final CUnit firstUnit, final CUnit secondUnit,
				final boolean forConstruction) {
			this.firstUnit = firstUnit;
			this.secondUnit = secondUnit;
			this.forConstruction = forConstruction;
			return this;
		}

		public void ignoreControlledBy(final CSimulation simulation, final int ignoredControllerIndex) {
			this.simulation = simulation;
			this.ignoredControllerIndex = simulation == null ? -1 : ignoredControllerIndex;
		}

		@Override
		public boolean onIntersect(final CUnit intersectingObject) {
			// A unit with its pathing turned off walks through others, but they still go round it (1.29).
			if (intersectingObject.isHidden() || intersectingObject.isUnenumerable()
					|| (MovementType.FOOT_NO_COLLISION.equals(intersectingObject.getMovementType())
							&& !intersectingObject.isPathingDisabled())
					|| (this.forConstruction && intersectingObject.isNoBuildingCollision())
					|| (!this.forConstruction && intersectingObject.isNoUnitCollision())) {
				return false;
			}
			if ((this.walkingTick != NOT_A_TICK) && intersectingObject.isWalking(this.walkingTick)) {
				return false;
			}
			if (this.ignoredControllerIndex >= 0) {
				final int ownerIndex = intersectingObject.getPlayerIndex();
				if ((ownerIndex == this.ignoredControllerIndex) || this.simulation.getPlayer(ownerIndex)
						.hasAlliance(this.ignoredControllerIndex, CAllianceType.SHARED_CONTROL)) {
					return false;
				}
			}
			if ((intersectingObject == this.firstUnit) || (intersectingObject == this.secondUnit)) {
				return false;
			}
			if (this.footprintGrid == null) {
				return true;
			}
			final float collisionSize = intersectingObject.getUnitType().getCollisionSize();
			if (collisionSize <= 0f) {
				return false;
			}
			final int cells = PathingGrid.getFootprintCells(collisionSize);
			final int otherX = this.footprintGrid.getFootprintCellX(intersectingObject.getX(), cells);
			final int otherY = this.footprintGrid.getFootprintCellY(intersectingObject.getY(), cells);
			return (otherX < (this.footprintX + this.footprintCells)) && (this.footprintX < (otherX + cells))
					&& (otherY < (this.footprintY + this.footprintCells)) && (this.footprintY < (otherY + cells));
		}
	}

	private static final class EachUnitOnlyOnceIntersector implements QuadtreeIntersector<CUnit> {
		private CUnitEnumFunction consumerDelegate;
		private final Set<CUnit> intersectedUnits = new HashSet<>();
		private boolean done;

		public EachUnitOnlyOnceIntersector reset(final CUnitEnumFunction consumerDelegate) {
			this.consumerDelegate = consumerDelegate;
			this.intersectedUnits.clear();
			this.done = false;
			return this;
		}

		@Override
		public boolean onIntersect(final CUnit intersectingObject) {
			if (intersectingObject.isHidden() || intersectingObject.isUnenumerable()) {
				return false;
			}
			if (this.done) {
				// This check is because we may use the intersector for multiple intersect
				// calls, see "enumUnitsInRect" and how it uses this intersector first on the
				// ground unit layer, then the flying unit layer, without recycling
				return true;
			}
			if (this.intersectedUnits.add(intersectingObject)) {
				this.done = this.consumerDelegate.call(intersectingObject);
				return this.done;
			}
			return false;
		}
	}

	private static final class ItemEnumIntersectorBoolean implements QuadtreeIntersector<CItem> {

		@Override
		public boolean onIntersect(final CItem intersectingObject) {
			if (intersectingObject.isHidden()) {
				return false;
			}
			return true;
		}
	}
}
