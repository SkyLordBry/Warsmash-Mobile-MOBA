package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;

/**
 * Guards against the infinite loop in CBehaviorMove.update when a unit walking while a path search is already queued
 * reaches a blocked waypoint within a single simulation step.
 */
public class CBehaviorMoveLoopTest {
	@Test
	public void blockedWhilePathfindingActiveDoesNotHang() throws IOException {
		final int size = 8;
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = size;
		wpm.getSize()[1] = size;
		final short[] pathing = new short[size * size];
		for (int y = 0; y < size; y++) {
			pathing[(y * size) + 4] = PathingFlags.UNWALKABLE;
		}
		wpm.setPathing(pathing);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0f, 0f });
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0f, 0f, size * 32f, size * 32f), 64f);

		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "pathingGrid", grid);
		TestObjects.set(simulation, "worldCollision", collision);
		TestObjects.set(simulation, "regionManager",
				new CRegionManager(new Rectangle(0f, 0f, size * 32f, size * 32f), grid));
		TestObjects.set(simulation, "gameTurnTick", 10);

		final CUnitType unitType = TestObjects.allocate(CUnitType.class);
		TestObjects.set(unitType, "collisionSize", 16f);
		TestObjects.set(unitType, "movementType", MovementType.FOOT);
		TestObjects.set(unitType, "turnRate", 0.6f);

		final CUnit unit = makeUnit(unitType, 110f, 3.5f * 32f);
		final CUnit followTarget = makeUnit(unitType, 160f, 3.5f * 32f);

		final CBehaviorMove move = new CBehaviorMove(unit);
		final List<CPathPoint> path = new ArrayList<>();
		path.add(new CPathPoint(116f, 3.5f * 32f));
		path.add(new CPathPoint(160f, 3.5f * 32f));
		TestObjects.set(move, "path", path);
		TestObjects.set(move, "target", new CPathPoint(160f, 3.5f * 32f));
		TestObjects.set(move, "firstUpdate", false);
		TestObjects.set(move, "pathfindingActive", true);
		TestObjects.set(move, "followSearch", true);
		TestObjects.set(move, "followUnit", followTarget);
		TestObjects.set(move, "waitForWalkersTicks", 100);
		TestObjects.set(move, "blockedNearTargetTicks", 100);

		assertSame(move, move.update(simulation));
	}

	private static CUnit makeUnit(final CUnitType unitType, final float x, final float y) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", unitType);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		TestObjects.set(unit, "facing", 0f);
		TestObjects.set(unit, "finalSpeed", 300);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "movement", TestObjects.allocate(classNamed(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitMovementState")));
		final Object placement = TestObjects.allocate(classNamed(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitPlacementState"));
		TestObjects.set(placement, "propWindow", 60f);
		TestObjects.set(unit, "placement", placement);
		TestObjects.set(unit, "visibility", TestObjects.allocate(classNamed(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitVisibilityState")));
		TestObjects.set(unit, "death", TestObjects.allocate(classNamed(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitDeathState")));
		TestObjects.set(unit, "containingRegions", new HashSet<>());
		TestObjects.set(unit, "priorContainingRegions", new HashSet<>());
		TestObjects.set(unit, "unitAnimationListener", Proxy.newProxyInstance(
				CBehaviorMoveLoopTest.class.getClassLoader(),
				new Class<?>[] { CUnitAnimationListener.class }, (p, m, a) -> null));
		return unit;
	}

	private static Class<?> classNamed(final String name) {
		try {
			return Class.forName(name);
		}
		catch (final ClassNotFoundException exc) {
			throw new IllegalStateException(exc);
		}
	}
}
